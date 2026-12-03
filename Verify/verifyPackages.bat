@echo off
rem verifyPackages - compare a package-name list produced by one of the tools
rem against the device's own list of packages.
rem
rem Usage:  verifyPackages.bat <ourListFile>
rem
rem The file passed in must hold one package name per line. The device list is
rem written to PMList.txt in the current directory. The two sets must be exactly
rem the same: a package on one side and not the other is a failure.
rem
rem The report states how many packages each side has, how many match, and then
rem names every package that is missing from the tool's list and every name the
rem tool reported that the device does not have.
rem
rem Both lists are removed when everything matches. On a failure both lists are
rem kept in the current directory, the missing and extra names are written to
rem MissingFromTool.txt and ExtraInTool.txt, and the exit status is 1.
rem
rem Only lines whose whole text is a legal package name (letters, digits,
rem underscore, dot) are accepted into either list, so the empty and
rem carriage-return only lines that pm output produces on Windows cannot be
rem compared as nameless entries.

setlocal EnableDelayedExpansion

if "%~1"=="" (
    echo Error: usage: verifyPackages.bat ^<ourListFile^>
    exit /b 1
)

set "OUR_FILE=%~1"
if not exist "!OUR_FILE!" (
    echo Error: no such list: !OUR_FILE!
    exit /b 1
)

set "PM_FILE=PMList.txt"
set "OUR_CLEAN=!OUR_FILE!.clean"
set "MISSING_FILE=MissingFromTool.txt"
set "EXTRA_FILE=ExtraInTool.txt"
set "MISSING=0"
set "EXTRA=0"
set "OUR_COUNT=0"
set "PM_COUNT=0"

where adb >nul 2>&1
if errorlevel 1 (
    echo Error: adb is not on PATH
    exit /b 1
)

set "DEVICE_STATE="
for /f "usebackq delims=" %%S in (`adb get-state 2^>nul`) do set "DEVICE_STATE=%%S"
if not "!DEVICE_STATE!"=="device" (
    echo Error: no usable device ^(adb get-state said "!DEVICE_STATE!"^)
    exit /b 1
)

rem Every kind of package the device knows about: normal packages including the
rem uninstalled ones, APEX modules, and packages that own a static shared
rem library. pm list packages -u alone returns neither of the last two.
rem
rem The last two are asked for rather than assumed: there are no APEX modules
rem before Android 10 and no static shared libraries before Android 7, and pm
rem rejects an option it does not know. A source is used only when the device
rem answers it with packages, and the report says which sources were used.
set "PM_RAW=!PM_FILE!.raw"
set "APEX_RAW=!PM_FILE!.apex"
set "SL_RAW=!PM_FILE!.sl"
del "!PM_FILE!" >nul 2>&1
del "!PM_RAW!" >nul 2>&1

rem pm list packages -u: every package the device knows about, uninstalled ones
rem included. This one is on every release: if it answers nothing, pm was not
rem accepted and nothing at all can be compared.
adb shell "pm list packages -u" > "!PM_RAW!" 2>nul
for %%F in ("!PM_RAW!") do if %%~zF==0 (
    echo Error: pm list packages -u returned nothing - pm was not accepted
    exit /b 1
)
set "BASE_COUNT=0"
for /f %%C in ('type "!PM_RAW!" ^| findstr /B /L /C:"package:" ^| find /c /v ""') do set "BASE_COUNT=%%C"

rem APEX modules: --apex-only is used only if the device answers it with packages.
set "APEX_COUNT=0"
set "APEX_STATE=not supported by this device - skipped"
adb shell "pm list packages --apex-only" > "!APEX_RAW!" 2>nul
for /f %%C in ('type "!APEX_RAW!" ^| findstr /B /L /C:"package:" ^| find /c /v ""') do set "APEX_COUNT=%%C"
if not "!APEX_COUNT!"=="0" (
    set "APEX_STATE=!APEX_COUNT! package(s) - used"
    type "!APEX_RAW!" >> "!PM_RAW!"
)
del "!APEX_RAW!" >nul 2>&1

rem Packages that own a static shared library: identified by PM as
rem <package>_<version>, while apps and the tool see the parent package, so the
rem trailing _<digits> is removed here only.
set "SL_COUNT=0"
set "SL_STATE=none on this device - skipped"
adb shell "dumpsys package | grep -B 25 'STATIC_SHARED_LIBRARY' | grep 'Package \[' | sed -E 's/.*\[([^]]+)\].*/\1/' | sed -E 's/_[0-9]+$//'" > "!SL_RAW!" 2>nul
for /f %%C in ('type "!SL_RAW!" ^| find /c /v ""') do set "SL_COUNT=%%C"
if not "!SL_COUNT!"=="0" (
    set "SL_STATE=!SL_COUNT! package(s) - used"
    type "!SL_RAW!" >> "!PM_RAW!"
)
del "!SL_RAW!" >nul 2>&1

for /f "usebackq delims=" %%P in ("!PM_RAW!") do call :addPM "%%P"
del "!PM_RAW!" >nul 2>&1

if "!PM_COUNT!"=="0" (
    echo Error: the device returned no packages, so nothing was compared
    exit /b 1
)

del "!OUR_CLEAN!" >nul 2>&1
for /f "usebackq delims=" %%P in ("!OUR_FILE!") do call :addOUR "%%P"

del "!MISSING_FILE!" >nul 2>&1
del "!EXTRA_FILE!" >nul 2>&1

rem Whole-line, literal match: x.y and x.y.z are different packages and neither
rem can stand in for the other.
for /f "usebackq delims=" %%P in ("!PM_FILE!") do (
    findstr /X /L /C:"%%P" "!OUR_CLEAN!" >nul
    if errorlevel 1 (
        >> "!MISSING_FILE!" echo %%P
        set /a MISSING+=1
    )
)

for /f "usebackq delims=" %%P in ("!OUR_CLEAN!") do (
    findstr /X /L /C:"%%P" "!PM_FILE!" >nul
    if errorlevel 1 (
        >> "!EXTRA_FILE!" echo %%P
        set /a EXTRA+=1
    )
)

set /a MATCHED=PM_COUNT-MISSING

echo Folder      : !CD!
echo Device list : !PM_FILE! ^(!PM_COUNT! packages^)
echo   pm list packages -u         : !BASE_COUNT! package(s) - used
echo   pm list packages --apex-only: !APEX_STATE!
echo   static shared libraries     : !SL_STATE!
echo Tool list   : !OUR_FILE! ^(!OUR_COUNT! packages^)
echo Matched     : !MATCHED! of !PM_COUNT! device packages
echo.

if "!MISSING!"=="0" if "!EXTRA!"=="0" (
    echo PASSED - the tool reported every package on the device.
    del "!OUR_CLEAN!" >nul 2>&1
    del "!MISSING_FILE!" >nul 2>&1
    del "!EXTRA_FILE!" >nul 2>&1
    echo.
    echo Both lists are kept: !PM_FILE! ^(!PM_COUNT!^) and !OUR_FILE! ^(!OUR_COUNT!^).
    exit /b 0
)

echo FAILED - the tool and the device do not list the same packages.
echo.
echo Packages on the device that !OUR_FILE! does not have ^(!MISSING!^):
if "!MISSING!"=="0" (
    echo   none
) else (
    for /f "usebackq delims=" %%P in ("!MISSING_FILE!") do echo   %%P
)
echo.
echo Packages in !OUR_FILE! that the device does not have ^(!EXTRA!^):
if "!EXTRA!"=="0" (
    echo   none
) else (
    for /f "usebackq delims=" %%P in ("!EXTRA_FILE!") do echo   %%P
)
echo.
echo Device packages absent from the tool list: !MISSING! of !PM_COUNT!.
echo Missing names are in !PM_FILE! and absent from !OUR_FILE!.
echo Extra names are in !OUR_FILE! and absent from !PM_FILE!.
echo Both lists are kept in the folder above.
del "!OUR_CLEAN!" >nul 2>&1
exit /b 1

:addPM
set "NAME=%~1"
set "NAME=!NAME:package:=!"
if "!NAME!"=="" exit /b 0
echo !NAME!| findstr /R /C:"^[0-9A-Za-z_][0-9A-Za-z_.]*$" >nul
if errorlevel 1 exit /b 0
>> "!PM_FILE!" echo !NAME!
set /a PM_COUNT+=1
exit /b 0

:addOUR
set "NAME=%~1"
if "!NAME!"=="" exit /b 0
echo !NAME!| findstr /R /C:"^[0-9A-Za-z_][0-9A-Za-z_.]*$" >nul
if errorlevel 1 exit /b 0
>> "!OUR_CLEAN!" echo !NAME!
set /a OUR_COUNT+=1
exit /b 0

@echo off
rem pullAPK.bat - copy an installed APK off the device into the apks directory.
rem
rem   pullAPK.bat [-d] <package>
rem
rem Writes apks/<package>.apk here and prints that relative path, so it can be
rem handed straight to getNameFromAPK.bat. If apks/<package>.apk is already
rem here it does nothing.
rem
rem With -d the phone-side path is printed first, on a "Path :" line, and the
rem saved relative path second:
rem
rem   Path : /system/priv-app/TeleService/TeleService.apk
rem   apks/com.android.phone.apk
rem
rem The lookup is three stages, run one at a time and stopped at the first hit:
rem   1. pm list packages   the name as given, or the <package>_<digits> name PM
rem                         uses for a static shared library's owner, then
rem                         pm path on whichever name was listed
rem   2. pm list packages --apex-only   an APEX module
rem   3. dumpsys package    anything left, via its codePath, asked for the name
rem                         stage 1 found
rem
rem Every query goes through adb shell, not exec-out: pm and dumpsys answer a
rem shell and answer nothing through exec-out here, as in verifyPackages.bat.

setlocal enableextensions enabledelayedexpansion

rem Requirement first, as in the .sh: without adb nothing below can succeed.
where adb >nul 2>&1
if errorlevel 1 (
    echo Error : adb is not on PATH - install the Android platform-tools and put adb on PATH 1>&2
    exit /b 1
)

set "DEBUG="
if /i "%~1"=="-d" (
    set "DEBUG=1"
    shift
)

if "%~1"=="" (
    echo usage: pullAPK.bat [-d] ^<package^> 1>&2
    exit /b 2
)

if not "%~2"=="" (
    echo usage: pullAPK.bat [-d] ^<package^> 1>&2
    exit /b 2
)

set "PKG=%~1"
rem One relative path, with forward slashes like the .sh prints, for what is
rem printed and handed on. cmd's own file commands - if exist, del, move - get
rem the backslash form of the same path, because they fail on forward slashes:
rem move says "cannot move" and the part file is left behind.
set "OUT=apks/%PKG%.apk"
set "FSOUT=%OUT:/=\%"

rem Already pulled: nothing to do, and no device is touched - only its path.
if exist "%FSOUT%" (
    echo %OUT%
    exit /b 0
)

rem A device that is actually answering; otherwise every query below returns
rem nothing and a disconnected, unauthorised or offline device looks like three
rem failed lookups.
set "STATE="
for /f "delims=" %%a in ('adb get-state 2^>^&1') do if not defined STATE set "STATE=%%a"
if /i not "!STATE!"=="device" (
    echo Error : no device ready - adb get-state said: !STATE! 1>&2
    exit /b 1
)

set "REMOTE="

rem 1. pm list: which name does the device use for this package? Both the name
rem as given and its <package>_<digits> form, and only those. A plain prefix also
rem matches overlay packages - com.android.phone.overlay.motcommon,
rem com.android.systemui.auto_generated_rro_product__ - and the overlay's APK
rem would be the one pulled, with no name in it.
set "NAME="
for /f "tokens=1,* delims=:" %%a in ('adb shell pm list packages ^| findstr /r /c:"^package:%PKG%$" /c:"^package:%PKG%_[0-9][0-9]*$"') do if not defined NAME set "NAME=%%b"

rem ...then pm path on that name, because that exact name is what it knows.
if defined NAME (
    for /f "tokens=1,* delims=:" %%a in ('adb shell pm path "!NAME!"') do if not defined REMOTE if /i "%%a"=="package" set "REMOTE=%%b"
)
if defined REMOTE goto done_lookup

rem 2. APEX, only reached when 1 found nothing.
set "ISAPEX="
for /f "delims=" %%a in ('adb shell pm list packages --apex-only') do if /i "%%a"=="package:%PKG%" set "ISAPEX=1"
if defined ISAPEX (
    for /f "delims=" %%a in ('adb shell "find /apex/%PKG%* -name *.apk 2>/dev/null | head -n 1"') do if not defined REMOTE set "REMOTE=%%a"
)
if defined REMOTE goto done_lookup

rem 3. dumpsys: it names the package in its block header, with the _<digits> form
rem a static shared library's owner carries. Every name it gives is used to ask
rem for the path - pm path, then its codePath - until one answers.
if not defined REMOTE (
    for /f "tokens=2 delims=[]" %%a in ('adb shell dumpsys package ^| findstr /c:"Package [%PKG%"') do (
        if not defined REMOTE (
            for /f "tokens=1,* delims=:" %%b in ('adb shell pm path "%%a"') do if not defined REMOTE if /i "%%b"=="package" set "REMOTE=%%c"
        )
        if not defined REMOTE (
            for /f "tokens=1,* delims==" %%b in ('adb shell dumpsys package "%%a" ^| findstr /c:"codePath="') do if not defined REMOTE set "CODE=%%c"
            if defined CODE (
                if /i "!CODE:~-4!"==".apk" (
                    set "REMOTE=!CODE!"
                ) else (
                    for /f "delims=" %%b in ('adb shell "find !CODE! -name *.apk 2>/dev/null | head -n 1"') do if not defined REMOTE set "REMOTE=%%b"
                )
            )
        )
    )
)

:done_lookup
if not defined REMOTE (
    echo Error : no APK found for %PKG% - pm list, APEX and dumpsys all returned nothing 1>&2
    exit /b 1
)

rem The pull's own directory exists before it is written to.
if not exist "apks" (
    mkdir "apks" >nul 2>&1
    if errorlevel 1 (
        echo Error : cannot create the apks directory 1>&2
        exit /b 1
    )
)

rem Pull quietly, into a temporary name. A pull that dies partway - unplugged,
rem killed, out of space - still leaves its half file behind, and a half file at
rem the real name would be taken as already pulled from then on, with no way to
rem try again. Only a pull adb reports as successful is moved into place.
set "PART=%FSOUT%.part"
if exist "!PART!" del /f /q "!PART!" >nul 2>&1
adb pull "!REMOTE!" "!PART!" >nul 2>nul
if errorlevel 1 (
    if exist "!PART!" del /f /q "!PART!" >nul 2>&1
    echo Error : adb pull !REMOTE! failed 1>&2
    exit /b 1
)

move /y "!PART!" "%FSOUT%" >nul 2>&1
if errorlevel 1 (
    if exist "!PART!" del /f /q "!PART!" >nul 2>&1
    echo Error : cannot move %OUT%.part to %OUT% 1>&2
    exit /b 1
)

if defined DEBUG echo Path : !REMOTE!
echo %OUT%
exit /b 0

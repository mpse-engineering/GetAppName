@echo off
rem verifyGetAppName - prove that GetAppName lists every package on the device.
rem
rem Usage:  verifyGetAppName.bat
rem
rem GetAppName is run with --include-uninstalled, its package column is kept as
rem GetAppNameList.txt here, and verifyPackages compares that with the device's
rem own list. Nothing is printed when the two agree.
rem
rem The tool writes the device header block first, then a "Package" title row, then
rem TAB separated rows (package, label, install status, version name, type, path).
rem Only the rows after the title are taken, and only their first column, so the
rem device needs no cut(1), which some builds do not have.

setlocal EnableDelayedExpansion

if "%~1"=="" (
    echo No argument passed
    exit /b 1
)
set "RUN=%~1"

set "VERSION="
for /f "usebackq delims=" %%v in ("%~dp0..\Version.txt") do set "VERSION=%%v"
if not defined VERSION (
    echo Version.txt not found or empty: %~dp0..\Version.txt
    exit /b 1
)

rem The report and the lists are kept under testdata\Verifiy\<Version>\<argument>\GetAppName.
set "OUT_DIR=%~dp0..\testdata\Verifiy\!VERSION!\!RUN!\GetAppName"
if not exist "!OUT_DIR!" mkdir "!OUT_DIR!"
if not exist "!OUT_DIR!" (
    echo Error: cannot create !OUT_DIR!
    exit /b 1
)
cd /d "!OUT_DIR!"
if errorlevel 1 (
    echo Error: cannot enter !OUT_DIR!
    exit /b 1
)

set "JAR=/data/local/tmp/get_app_name_dex.jar"
set "LIST=GetAppNameList.txt"
set "RAW=GetAppNameList.raw"
set "ERR_FILE=!LIST!.stderr"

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

rem Nothing is verified unless the tool is really on the device: the jar is not
rem a package, so it can only be looked for as a file.
adb shell ls !JAR! 2>nul | findstr /X /L /C:"!JAR!" >nul
if errorlevel 1 (
    echo Error: GetAppName is not installed: !JAR! is not on the device
    echo   push it first with the GetAppName installer, install.bat
    exit /b 1
)

rem The tool's real failure goes to stderr, so it is kept instead of discarded
rem and shown if the capture comes back empty.
adb exec-out "CLASSPATH=!JAR! app_process /data/local/tmp GetAppName --include-uninstalled" > "!RAW!" 2> "!ERR_FILE!"

set "SIZE=0"
for %%F in ("!RAW!") do set "SIZE=%%~zF"
if "!SIZE!"=="0" (
    set "ESIZE=0"
    for %%E in ("!ERR_FILE!") do set "ESIZE=%%~zE"
    if not "!ESIZE!"=="0" (
        echo GetAppName wrote this to stderr:
        type "!ERR_FILE!"
    )
    echo Error: GetAppName returned no packages, see !RAW!
    exit /b 1
)

set "STARTED="
> "!LIST!" (
    for /f "usebackq tokens=1" %%P in ("!RAW!") do (
        if defined STARTED (
            if not "%%P"=="" echo %%P
        ) else (
            if /i "%%P"=="Package" set "STARTED=1"
        )
    )
)
del "!RAW!" >nul 2>&1
del "!ERR_FILE!" >nul 2>&1

set "SIZE=0"
for %%F in ("!LIST!") do set "SIZE=%%~zF"
if "!SIZE!"=="0" (
    echo Error: GetAppName returned no usable rows, see !LIST!
    exit /b 1
)

call "%~dp0verifyPackages.bat" "!LIST!" > "VerifyReport.txt" 2>&1
set "RC=!ERRORLEVEL!"
type "VerifyReport.txt"
exit /b !RC!

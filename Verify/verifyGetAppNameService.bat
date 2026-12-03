@echo off
rem verifyGetAppNameService - prove that GetAppNameService lists every package on
rem the device.
rem
rem Usage:  verifyGetAppNameService.bat
rem
rem GetAppNameService is run with --include-uninstalled, its package column is
rem kept as GetAppNameServiceList.txt here, and verifyPackages compares that with
rem the device's own list. Nothing is printed when the two agree.
rem
rem The service writes the device header block first, then a "Package" title row,
rem then TAB separated rows (package, label, install status, version name, type,
rem path). Only the rows after the title are taken, and only their first column,
rem so the device needs no cut(1), which some builds do not have.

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

rem The report and the lists are kept under testdata\Verifiy\<Version>\<argument>\GetAppNameService.
set "OUT_DIR=%~dp0..\testdata\Verifiy\!VERSION!\!RUN!\GetAppNameService"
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

set "APP=com.github.mpseengineering.getappnameservice"
set "SCRIPT=/data/local/tmp/getappnameservice.sh"
set "LIST=GetAppNameServiceList.txt"
set "RAW=GetAppNameServiceList.raw"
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

rem Nothing is verified unless the service is really installed and its wrapper
rem is on the device.
adb shell pm list packages 2>nul | findstr /X /L /C:"package:!APP!" >nul
if errorlevel 1 (
    echo Error: GetAppNameService is not installed: package !APP! is not on the device
    echo   install it first with the GetAppNameService installer, install.bat
    exit /b 1
)

adb shell ls !SCRIPT! 2>nul | findstr /X /L /C:"!SCRIPT!" >nul
if errorlevel 1 (
    echo Error: the wrapper is not on the device: !SCRIPT!
    echo   push it first with the GetAppNameService installer, install.bat
    exit /b 1
)

rem The wrapper's real failure (app not running, timeout waiting for the file,
rem receiver not installed) goes to stderr, so it is kept instead of discarded
rem and shown if the capture comes back empty.
adb shell "!SCRIPT! --include-uninstalled" > "!RAW!" 2> "!ERR_FILE!"

set "SIZE=0"
for %%F in ("!RAW!") do set "SIZE=%%~zF"
if "!SIZE!"=="0" (
    set "ESIZE=0"
    for %%E in ("!ERR_FILE!") do set "ESIZE=%%~zE"
    if not "!ESIZE!"=="0" (
        echo GetAppNameService wrote this to stderr:
        type "!ERR_FILE!"
    )
    echo Error: GetAppNameService returned no packages, see !RAW!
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
    echo Error: GetAppNameService returned no usable rows, see !LIST!
    exit /b 1
)

call "%~dp0verifyPackages.bat" "!LIST!" > "VerifyReport.txt" 2>&1
set "RC=!ERRORLEVEL!"
type "VerifyReport.txt"
exit /b !RC!

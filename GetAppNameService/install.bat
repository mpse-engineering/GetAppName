@echo off
rem install.bat - install the APK and push the wrapper script to the device.
rem
rem Developer script: it runs straight from this folder and does not check any
rem checksum. The published archive's install.bat does that; this one does not.
rem
rem Run it from anywhere - it changes into its own folder first, so a double-
rem click works too.

setlocal

pushd "%~dp0" || (echo install: cannot enter the folder holding this script & exit /b 1)

set "APK=app\build\outputs\apk\release\GetAppNameService-release.apk"
set "SCRIPT=getappnameservice.sh"
set "DEST=/data/local/tmp/getappnameservice.sh"

for %%F in ("%APK%" "%SCRIPT%") do (
    if not exist "%%~F" (
        echo install: missing %%~F - build it first
        popd
        exit /b 1
    )
)

where adb >nul 2>&1 || (echo install: adb is not on PATH & popd & exit /b 1)

echo.
echo installing %APK%
adb install -r "%APK%"
if errorlevel 1 goto :adb_failed
adb push "%SCRIPT%" "%DEST%"
if errorlevel 1 goto :adb_failed
adb shell chmod 755 "%DEST%"
if errorlevel 1 goto :adb_failed
echo done - run:  adb exec-out %DEST%
popd
exit /b 0

:adb_failed
echo install: adb failed - is a device attached and authorised?  Run:  adb devices
popd
exit /b 1

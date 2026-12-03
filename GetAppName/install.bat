@echo off
rem install.bat - push the DEX tool to the device. Nothing is installed:
rem app_process runs the jar from /data/local/tmp.
rem
rem Developer script: it runs straight from this folder and does not check any
rem checksum. The published archive's install.bat does that; this one does not.
rem
rem Run it from anywhere - it changes into its own folder first, so a double-
rem click works too.

setlocal

pushd "%~dp0" || (echo install: cannot enter the folder holding this script & exit /b 1)

set "JAR=get_app_name_dex.jar"
set "DEST=/data/local/tmp/get_app_name_dex.jar"

if not exist "%JAR%" (
    echo install: missing %JAR% - build it first
    popd
    exit /b 1
)

where adb >nul 2>&1 || (echo install: adb is not on PATH & popd & exit /b 1)

echo.
echo pushing %JAR%
adb push "%JAR%" "%DEST%"
if errorlevel 1 goto :adb_failed
adb shell chmod 644 "%DEST%"
if errorlevel 1 goto :adb_failed
echo done - run:  adb exec-out CLASSPATH=%DEST% app_process / GetAppName
doskey getappname=adb exec-out CLASSPATH=%DEST% app_process /data/local/tmp GetAppName $*
if errorlevel 1 (
    echo install: could not set the getappname shortcut in this console
) else (
    echo shortcut set for this console window: getappname
)
popd
exit /b 0

:adb_failed
echo install: adb failed - is a device attached and authorised?  Run:  adb devices
popd
exit /b 1

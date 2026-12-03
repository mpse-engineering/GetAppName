@echo off
rem uninstall.bat - remove the DEX tool from the device.
rem
rem   uninstall.bat
rem
rem Nothing was installed, so this is only the pushed jar. Running it when the jar
rem is not there is harmless.

setlocal

set "DEST=/data/local/tmp/get_app_name_dex.jar"

where adb >nul 2>&1 || (echo uninstall: adb is not on PATH & exit /b 1)

adb shell rm -f "%DEST%" >nul 2>&1
if errorlevel 1 (
    echo uninstall: could not remove %DEST%
    exit /b 1
)
echo removed %DEST%
exit /b 0

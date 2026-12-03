@echo off
rem uninstall.bat - remove the installed app and the pushed wrapper script.
rem
rem   uninstall.bat
rem
rem The package goes with adb uninstall. The wrapper pushed to /data/local/tmp
rem survives an uninstall, so it is deleted here too. Running this when nothing is
rem installed is harmless.

setlocal enabledelayedexpansion

set "PKG=com.github.mpseengineering.getappnameservice"
set "DEST=/data/local/tmp/getappnameservice.sh"

where adb >nul 2>&1 || (echo uninstall: adb is not on PATH & exit /b 1)

set "OUT="
for /f "delims=" %%L in ('adb uninstall "%PKG%" 2^>^&1') do (
    set "LINE=%%L"
    echo !LINE!
    set "OUT=!LINE!"
)

echo !OUT! | findstr /i /c:"Success" >nul
if errorlevel 1 (
    echo !OUT! | findstr /i /c:"not installed" >nul
    if errorlevel 1 (
        echo uninstall: adb uninstall failed
        exit /b 1
    )
    echo not installed: %PKG% - nothing to remove
) else (
    echo uninstalled %PKG%
)

adb shell rm -f "%DEST%" >nul 2>&1
if errorlevel 1 (
    echo uninstall: could not remove %DEST%
    exit /b 1
)
echo removed %DEST%
exit /b 0

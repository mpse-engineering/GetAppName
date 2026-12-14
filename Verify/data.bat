@echo off
setlocal EnableDelayedExpansion

if "%~1"=="" (
    echo No argument passed
    exit /b 1
)

set "DATA_DIR=%~1"
echo Argument passed: !DATA_DIR!

if not exist "!DATA_DIR!" mkdir "!DATA_DIR!"

call :run "!DATA_DIR!\allPath.json" --include-path --include-uninstalled --include-permissions --format-json
call :run "!DATA_DIR!\all.json"     --include-uninstalled --include-permissions --format-json
call :run "!DATA_DIR!\allPath.txt"  --include-path --include-uninstalled --include-permissions
call :run "!DATA_DIR!\all.txt"      --include-uninstalled --include-permissions

exit /b 0

:run
rem %1 = output file, rest = GetAppName arguments. Same four captures as data.sh.
set "OUT=%~1"
shift
set "ARGS="
:run_args
if "%~1"=="" goto run_go
set "ARGS=!ARGS! %1"
shift
goto run_args
:run_go
call :ticks
set /a T0=CS
adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName !ARGS! > "!OUT!"
call :ticks
set /a MS=CS-T0
if !MS! LSS 0 set /a MS+=8640000
set /a SEC=MS/100
set /a HUN=MS%%100
if !HUN! LSS 10 set "HUN=0!HUN!"
echo elapsed !SEC!.!HUN! s
exit /b 0

:ticks
rem CS = centiseconds since midnight, from the HH:MM:SS.cc in %TIME%
rem 1%%b %% 100 keeps "02" from being read as octal.
for /f "tokens=1-4 delims=:., " %%a in ("%TIME%") do set /a CS=((((%%a*60)+1%%b %% 100)*60)+1%%c %% 100)*100+1%%d %% 100
exit /b 0

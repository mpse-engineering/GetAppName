@echo off
rem getpackagename.bat - pull each package off the device and print its name.
rem
rem   getpackagename.bat <package> [<package> ...]
rem
rem One TAB-separated line per package, and nothing else:
rem
rem   <package>	<name>
rem   <package>	Error : <why>
rem
rem The pull is pullAPK.bat beside this script (it prints the saved APK's path,
rem or exits non-zero), and the name is getNameFromAPK.bat reading that APK
rem here, so no device is involved in the second step.
rem
rem The "why" is the line the failed step printed on stderr - "no device ready",
rem "no APK found", "aapt2 could not read" and so on. It used to be thrown
rem away, which left every failure as a bare "Error". A batch for /f cannot see
rem a child's exit code, so each step is recognised by the prefix its error line
rem carries: "Error : " from pullAPK.bat, "getNameFromAPK.bat: " from the name.

setlocal enableextensions enabledelayedexpansion

if "%~1"=="" (
    echo usage: getpackagename.bat ^<package^> [^<package^> ...] 1>&2
    exit /b 2
)

for %%p in (%*) do (
    rem 1. the pull, and the path it prints. stderr comes with it: when the pull
    rem    fails, that line is the only thing that says why.
    set "OUT="
    for /f "delims=" %%a in ('call "%~dp0pullAPK.bat" %%p 2^>^&1') do set "OUT=%%a"
    if not defined OUT (
        echo %%p	Error : pullAPK.bat printed nothing
    ) else if /i "!OUT:~0,7!"=="Error :" (
        echo %%p	Error : !OUT:~8!
    ) else (
        rem 2. the name of the APK that was kept.
        set "NAME="
        for /f "delims=" %%b in ('call "%~dp0getNameFromAPK.bat" "!OUT!" 2^>^&1') do set "NAME=%%b"
        if not defined NAME (
            echo %%p	Error : getNameFromAPK.bat printed nothing
        ) else if /i "!NAME:~0,19!"=="getNameFromAPK.bat:" (
            echo %%p	Error : !NAME:~20!
        ) else (
            echo %%p	!NAME!
        )
    )
)

exit /b 0

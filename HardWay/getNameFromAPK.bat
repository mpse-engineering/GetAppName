@echo off
rem getNameFromAPK.bat - print the application label of an APK file on this computer.
rem
rem   getNameFromAPK.bat [<file.apk>]
rem
rem Same job as getNameFromAPK.sh: aapt2 reads the APK here, so no device, no adb
rem and no install are involved. With no argument the lines are read from stdin,
rem as in "pullAPK.bat -d app | getNameFromAPK.bat". Lines starting with "Path"
rem or "Error" are ignored, and what is kept is the last line ending in .apk, or
rem failing that the last line. Only the label is written, so this works:
rem
rem   for /f %%n in ('getNameFromAPK.bat apks\app.apk') do set NAME=%%n

setlocal enableextensions enabledelayedexpansion

rem Requirement first, as in the .sh: without aapt2 nothing below can succeed.
where aapt2 >nul 2>&1
if errorlevel 1 (
    echo getNameFromAPK.bat: aapt2 is not on PATH - install the Android SDK build-tools and put aapt2 on PATH 1>&2
    exit /b 1
)

set "APK="

if not "%~1"=="" (
    if not "%~2"=="" (
        echo usage: getNameFromAPK.bat [^<file.apk^>] 1>&2
        exit /b 2
    )
    set "APK=%~1"
) else (
    rem No argument: the pull's own output, line by line, from stdin. The last
    rem .apk line wins; "Path :" and "Error :" lines are not paths here, and
    rem neither is an empty line.
    set "LAST="
    for /f "delims=" %%a in ('more') do (
        set "LINE=%%a"
        if not "!LINE!"=="" (
            if /i not "!LINE:~0,4!"=="Path" (
                if /i not "!LINE:~0,5!"=="Error" (
                    set "LAST=!LINE!"
                    if /i "!LINE:~-4!"==".apk" set "APK=!LINE!"
                )
            )
        )
    )
    if not defined APK set "APK=!LAST!"
)

if not defined APK (
    echo getNameFromAPK.bat: no APK given - pass an .apk, or pullAPK -d output on stdin 1>&2
    exit /b 1
)

if not exist "%APK%" (
    echo getNameFromAPK.bat: no such file: %APK% 1>&2
    exit /b 1
)

if exist "%APK%\" (
    echo getNameFromAPK.bat: not a regular file: %APK% 1>&2
    exit /b 1
)

rem badging writes the label as application-label:'X' (newer aapt2) or as
rem application: label='X' icon='...' (aapt2 2.20). In both, token 2 between
rem apostrophes is the label; the first match wins.
rem An empty label - label='' - is dropped before the token is taken: for /f
rem skips the empty field between the quotes and the next token would be
rem " icon=", which is not a name. With no label left, the error below is what
rem is printed, as in the .sh.
set "LABEL="
for /f "tokens=2 delims='" %%a in ('aapt2 dump badging "%APK%" 2^>nul ^| findstr /v /c:"label=''" ^| findstr /b /c:"application-label:" /c:"application: label="') do if not defined LABEL set "LABEL=%%a"

if not defined LABEL (
    echo getNameFromAPK.bat: no application-label in %APK% - aapt2 found no default label 1>&2
    exit /b 1
)

echo(%LABEL%
exit /b 0

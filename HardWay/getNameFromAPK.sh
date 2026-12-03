#!/bin/sh
# getNameFromAPK.sh - print the application label of an APK file on this computer.
#
#   sh getNameFromAPK.sh [<file.apk>]
#
# The "hard way": aapt2 reads the APK's compiled AndroidManifest and resources
# here, so no device, no adb and no install are involved. It costs one aapt2
# process per APK, which is why the DEX and installed tools exist.
#
# With no argument the lines are read from stdin, so pullAPK.sh -d can be piped
# straight in. Lines starting with "Path" (the phone-side path) or "Error" are
# ignored, and what is kept is the last line ending in .apk, or failing that the
# last line, so both of these work:
#
#   NAME=$(sh getNameFromAPK.sh apks/app.apk)
#   NAME=$(sh pullAPK.sh -d app | sh getNameFromAPK.sh)
#
# Only the label is printed.

set -u

PROG=getNameFromAPK.sh

die() {
    echo "$PROG: $*" >&2
    exit 1
}

# Requirement first: without aapt2 nothing below can succeed, so that is what
# gets reported, whatever the argument is.
if ! command -v aapt2 >/dev/null 2>&1; then
    die "aapt2 is not on PATH - install the Android SDK build-tools and put aapt2 on PATH"
fi

if [ $# -gt 1 ]; then
    echo "usage: sh $PROG [<file.apk>]" >&2
    exit 2
fi

if [ $# -eq 1 ]; then
    LINES=$1
else
    LINES=$(cat)
fi

# The last .apk line wins; the "Path :" and "Error :" lines of a pull are not
# paths here, and neither is an empty line.
APK=$(printf '%s\n' "$LINES" | tr -d '\r' |
    grep -v -e '^Path' -e '^Error' -e '^$' |
    sed -n '/\.apk$/p' | sed -n '$p')
if [ -z "$APK" ]; then
    APK=$(printf '%s\n' "$LINES" | tr -d '\r' |
        grep -v -e '^Path' -e '^Error' -e '^$' | sed -n '$p')
fi

[ -n "$APK" ] || die "no APK given - pass an .apk, or pullAPK -d output on stdin"

[ -e "$APK" ] || die "no such file: $APK"
[ -f "$APK" ] || die "not a regular file: $APK"
[ -r "$APK" ] || die "cannot read: $APK"

# aapt2 may be a Windows build, which opens C:\... and not /c/..., or a native
# build, which wants the path as given. Neither is assumed: the path is tried
# as given first, and converted with cygpath only when that read fails.
BADGING=$(aapt2 dump badging "$APK" 2>/dev/null) || BADGING=
if [ -z "${BADGING:-}" ] && command -v cygpath >/dev/null 2>&1; then
    BADGING=$(aapt2 dump badging "$(cygpath -w "$APK")" 2>/dev/null) || BADGING=
fi
[ -n "${BADGING:-}" ] || die "aapt2 could not read $APK - is it an APK?"

# badging writes the default label in one of two shapes, depending on the
# build-tools version:
#
#   application-label:'GetAppNameService'                 (newer aapt2)
#   application: label='GetAppNameService' icon='...'     (aapt2 2.20)
#
# The locale variants (application-label-fr:'...') are deliberately ignored:
# the default label is the name the device shows. CRs are dropped, as a Windows
# build of aapt2 may be the one that answered.
LABEL=$(printf '%s\n' "$BADGING" |
    tr -d '\r' |
    sed -n -e "s/^application-label:'\(.*\)'\$/\1/p" \
           -e "s/^application: label='\([^']*\)'.*/\1/p" |
    sed -n '1p')

[ -n "$LABEL" ] ||
    die "no application-label in $APK - aapt2 reported no default label"

printf '%s\n' "$LABEL"

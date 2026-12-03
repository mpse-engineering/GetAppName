#!/bin/sh
# pullAPK.sh - copy an installed APK off the device into the apks directory.
#
#   sh pullAPK.sh [-d] <package>
#
# Writes apks/<package>.apk here and prints that relative path, so it can be
# handed straight to getNameFromAPK.sh:
#
#   sh pullAPK.sh com.example.app
#   sh getNameFromAPK.sh apks/com.example.app.apk
#
# With -d the phone-side path is printed first, on a "Path :" line, and the
# saved relative path second:
#
#   Path : /system/priv-app/TeleService/TeleService.apk
#   apks/com.android.phone.apk
#
# If apks/<package>.apk is already here it does nothing.
#
# The lookup is three stages, run one at a time and stopped at the first hit:
#   1. pm list packages   the name as given, or the <package>_<digits> name PM
#                         uses for a static shared library's owner, then
#                         pm path on whichever name was listed
#   2. pm list packages --apex-only   an APEX module
#   3. dumpsys package    anything left, grepped for the package block
#
# Every query goes through adb shell, not exec-out: pm and dumpsys answer a
# shell and answer nothing through exec-out here, which is how
# Verify/verifyPackages.sh asks too.

set -u

PROG=pullAPK.sh
DEBUG=

die() {
    echo "Error : $*" >&2
    exit 1
}

# Requirement first: without adb nothing below can succeed, so that is what gets
# reported, whatever the argument is.
if ! command -v adb >/dev/null 2>&1; then
    die "adb is not on PATH - install the Android platform-tools and put adb on PATH"
fi

if [ "${1:-}" = "-d" ]; then
    DEBUG=1
    shift
fi

if [ $# -ne 1 ]; then
    echo "usage: sh $PROG [-d] <package>" >&2
    exit 2
fi

PKG=$1
OUT=apks/$PKG.apk

# Already pulled: nothing to do, and no device is touched - only its path.
if [ -e "$OUT" ]; then
    printf '%s\n' "$OUT"
    exit 0
fi

# A device that is actually answering. Without this the queries below return
# nothing and a disconnected, unauthorised or offline device looks like three
# failed lookups.
state=$(adb get-state 2>&1 | tr -d '\r' | sed -n '1p')
[ "$state" = "device" ] || die "no device ready - adb get-state said: $state"

# 1. pm list: which name does the device use? com.google.android.trichromelibrary
#    is listed as com.google.android.trichromelibrary_653310331, so the name is
#    matched with an optional _<digits> tail, and pm path is asked for the name
#    that was listed - dumpsys and pm path both need that exact name.
NAMES=$(adb shell pm list packages | tr -d '\r' |
    grep -E "^package:${PKG}(_[0-9]+)?\$" | sed -n 's/^package://p')

# Both forms can be listed, and pm path answers only for the one the device
# uses, so every listed name is tried before stage 1 gives up.
REMOTE=
NAME=
for n in $NAMES; do
    REMOTE=$(adb shell pm path "$n" | tr -d '\r' |
        sed -n 's/^package://p' | sed -n '1p')
    if [ -n "$REMOTE" ]; then
        NAME=$n
        break
    fi
done
if [ -z "$NAME" ]; then
    NAME=$(printf '%s\n' "$NAMES" | sed -n '1p')
fi

# 2. APEX: an APEX module, whose mounted files live under /apex/<module> and
#    whose folder holds the APK, in app or priv-app.
if [ -z "$REMOTE" ]; then
    if adb shell pm list packages --apex-only | tr -d '\r' | grep -qx "package:$PKG"; then
        REMOTE=$(adb shell "find /apex/$PKG* -name '*.apk' 2>/dev/null | head -n 1" |
            tr -d '\r' | sed -n '1p')
    fi
fi

# 3. dumpsys: it names the package in its block header, with the _<digits> form
#    a static shared library's owner carries. Every name it gives is used to ask
#    for the path - pm path first, then its own codePath - until one answers, so
#    a stale copy listed beside the installed one cannot stop the lookup.
if [ -z "$REMOTE" ]; then
    NS=$(adb shell dumpsys package | tr -d '\r' |
        grep -E "^ *Package \[${PKG}(_[0-9]+)?\]" |
        sed -n 's/^ *Package \[\([^]]*\)\].*/\1/p')
    for n in $NS; do
        REMOTE=$(adb shell pm path "$n" | tr -d '\r' |
            sed -n 's/^package://p' | sed -n '1p')
        if [ -z "$REMOTE" ]; then
            p=$(adb shell dumpsys package "$n" | tr -d '\r' |
                sed -n 's/^ *codePath=//p' | sed -n '1p')
            case $p in
                *.apk) REMOTE=$p ;;
                ?*)    REMOTE=$(adb shell "find $p -name '*.apk' 2>/dev/null | head -n 1" |
                           tr -d '\r' | sed -n '1p') ;;
            esac
        fi
        if [ -n "$REMOTE" ]; then
            NAME=$n
            break
        fi
    done
fi

[ -n "$REMOTE" ] || die "no APK found for $PKG - pm list, APEX and dumpsys all returned nothing"

# The pull's own directory exists before it is written to.
mkdir -p apks || die "cannot create the apks directory"

# Pull quietly, into a temporary name. A pull that dies partway - unplugged,
# killed, out of space - still leaves its half file behind, and a half file at
# the real name would be taken as already pulled from then on, with no way to
# try again. Only a pull adb reports as successful is moved into place.
PART=$OUT.part
rm -f "$PART"
adb pull "$REMOTE" "$PART" >/dev/null 2>&1 || {
    rm -f "$PART"
    die "adb pull $REMOTE failed"
}
mv -f "$PART" "$OUT" || {
    rm -f "$PART"
    die "cannot move $PART to $OUT"
}

if [ -n "$DEBUG" ]; then
    printf 'Path : %s\n' "$REMOTE"
fi
printf '%s\n' "$OUT"

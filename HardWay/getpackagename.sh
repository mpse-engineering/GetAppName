#!/bin/sh
# getpackagename.sh - pull each package off the device and print its name.
#
#   sh getpackagename.sh <package> [<package> ...]
#
# One TAB-separated line per package, and nothing else:
#
#   <package>	<name>
#   <package>	Error : <why>
#
# The pull is pullAPK.sh beside this script (it prints the saved APK's path, or
# exits non-zero), and the name is getNameFromAPK.sh reading that APK here, so
# no device is involved in the second step.
#
# The "why" is the line the failed step printed on stderr - "no device ready",
# "no APK found", "aapt2 could not read" and so on. It used to be thrown away,
# which left every failure as a bare "Error".

set -u

PROG=getpackagename.sh
DIR=$(dirname "$0")

if [ $# -eq 0 ]; then
    echo "usage: sh $PROG <package> [<package> ...]" >&2
    exit 2
fi

# The first line a failed step printed, without its own "Error : " or
# "getNameFromAPK.sh: " prefix, so the table's "Error : " is the only label.
why() {
    printf '%s\n' "$1" | tr -d '\r' |
        sed -n '/[^[:space:]]/p' | sed -n '1p' |
        sed -e 's/^Error : //' -e 's/^getNameFromAPK\.sh: //'
}

for PKG in "$@"; do
    # 1. the pull, and the path it prints. stderr is kept: when the pull fails,
    #    that line is the only thing that says why.
    APK=$("$DIR/pullAPK.sh" "$PKG" 2>&1)
    if [ $? -ne 0 ]; then
        W=$(why "$APK")
        [ -n "$W" ] || W="pullAPK.sh failed with no message"
        printf '%s\tError : %s\n' "$PKG" "$W"
        continue
    fi
    if [ -z "$APK" ]; then
        printf '%s\tError : %s\n' "$PKG" "pullAPK.sh printed no path"
        continue
    fi

    # 2. the name of the APK that was kept.
    NAME=$("$DIR/getNameFromAPK.sh" "$APK" 2>&1)
    if [ $? -ne 0 ] || [ -z "$NAME" ]; then
        W=$(why "$NAME")
        [ -n "$W" ] || W="getNameFromAPK.sh failed with no message"
        printf '%s\tError : %s\n' "$PKG" "$W"
        continue
    fi

    printf '%s\t%s\n' "$PKG" "$NAME"
done

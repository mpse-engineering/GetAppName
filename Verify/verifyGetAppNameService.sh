#!/bin/sh
# verifyGetAppNameService - prove that GetAppNameService lists every package on
# the device.
#
# Usage:  verifyGetAppNameService.sh [name]
#
# With no name, the device serial number from "adb devices" names the folder:
# the capture carries the device details, so the serial is what tells which
# device it came from.
#
# GetAppNameService is run with --include-uninstalled, its package column is
# kept as GetAppNameServiceList.txt here, and verifyPackages compares that with
# the device's own list. Nothing is printed when the two agree.

set -u

NAME=${1:-}
if [ -z "$NAME" ]; then
    if ! command -v adb >/dev/null 2>&1; then
        echo "Error: adb is not on PATH, and it is needed to read the device serial"
        exit 1
    fi
    NAME=$(adb devices 2>/dev/null | tr -d '\r' | sed -n 's/^\([^[:blank:]]*\)[[:blank:]]*device$/\1/p')
    DEVICES=$(printf '%s\n' "$NAME" | grep -c .)
    if [ "$DEVICES" -eq 0 ]; then
        echo "Error: no device in state 'device' - adb devices lists none"
        exit 1
    fi
    if [ "$DEVICES" -gt 1 ]; then
        echo "Error: more than one device is attached, so the serial is not one:"
        printf '%s\n' "$NAME" | sed 's/^/    /'
        exit 1
    fi
fi

HERE=$(cd "$(dirname "$0")" && pwd)

# The report and the lists are kept under testdata/Verifiy/<Version>/<argument>/GetAppNameService.
VERSION=$(sed -n '1p' "$HERE/../Version.txt" 2>/dev/null)
if [ -z "$VERSION" ]; then
    echo "Version.txt not found or empty: $HERE/../Version.txt"
    exit 1
fi

OUT_DIR=$HERE/../testdata/Verifiy/$VERSION/$NAME/GetAppNameService
mkdir -p "$OUT_DIR" || { echo "Error: cannot create $OUT_DIR"; exit 1; }
cd "$OUT_DIR" || { echo "Error: cannot enter $OUT_DIR"; exit 1; }

APP=com.github.mpseengineering.getappnameservice
SCRIPT=/data/local/tmp/getappnameservice.sh
LIST=GetAppNameServiceList.txt
ERR_FILE="$LIST.stderr"

err() {
    echo "Error: $*" >&2
}

command -v adb >/dev/null 2>&1 || { err "adb is not on PATH"; exit 1; }

DEVICE_STATE=$(adb get-state 2>/dev/null | tr -d '\r\n')
[ "$DEVICE_STATE" = "device" ] || { err "no usable device (adb get-state said '$DEVICE_STATE')"; exit 1; }

# Nothing is verified unless the service is really installed and its wrapper is
# on the device.
adb shell pm list packages 2>/dev/null | tr -d '\r' | grep -qx -- "package:$APP" || {
    err "GetAppNameService is not installed: package $APP is not on the device"
    err "install it first with the GetAppNameService installer (install.sh)"
    exit 1
}

adb exec-out "ls $SCRIPT" 2>/dev/null | tr -d '\r' | grep -qx -- "$SCRIPT" || {
    err "the wrapper is not on the device: $SCRIPT"
    err "push it first with the GetAppNameService installer (install.sh)"
    exit 1
}

# The wrapper's real failure (app not running, timeout waiting for the file,
# receiver not installed) goes to stderr, so it is kept instead of discarded and
# shown if the capture comes back empty.
#
# The first TAB field of each line, minus the empty ones (the indented device
# header) and minus the column title row, whose first field is the word
# "Package": that is the title of the columns, not a package.
adb exec-out "$SCRIPT --include-uninstalled" 2> "$ERR_FILE" \
    | tr -d '\r' | cut -f1 | grep -v '^$' | grep -vx 'Package' > "$LIST"

if [ ! -s "$LIST" ]; then
    if [ -s "$ERR_FILE" ]; then
        echo "GetAppNameService wrote this to stderr:" >&2
        cat "$ERR_FILE" >&2
    fi
    err "GetAppNameService returned no packages, see $LIST"
    exit 1
fi

rm -f "$ERR_FILE"

sh "$HERE/verifyPackages.sh" "$LIST" > VerifyReport.txt 2>&1
RC=$?
cat VerifyReport.txt
exit "$RC"

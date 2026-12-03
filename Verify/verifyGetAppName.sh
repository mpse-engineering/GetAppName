#!/bin/sh
# verifyGetAppName - prove that GetAppName lists every package on the device.
#
# Usage:  verifyGetAppName.sh [name]
#
# With no name, the device serial number from "adb devices" names the folder:
# the capture carries the device details, so the serial is what tells which
# device it came from.
#
# GetAppName is run with --include-uninstalled, its package column is kept as
# GetAppNameList.txt here, and verifyPackages compares that with the device's
# own list. Nothing is printed when the two agree.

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

# The report and the lists are kept under testdata/Verifiy/<Version>/<argument>/GetAppName.
VERSION=$(sed -n '1p' "$HERE/../Version.txt" 2>/dev/null)
if [ -z "$VERSION" ]; then
    echo "Version.txt not found or empty: $HERE/../Version.txt"
    exit 1
fi

OUT_DIR=$HERE/../testdata/Verifiy/$VERSION/$NAME/GetAppName
mkdir -p "$OUT_DIR" || { echo "Error: cannot create $OUT_DIR"; exit 1; }
cd "$OUT_DIR" || { echo "Error: cannot enter $OUT_DIR"; exit 1; }

JAR=/data/local/tmp/get_app_name_dex.jar
LIST=GetAppNameList.txt
ERR_FILE="$LIST.stderr"

err() {
    echo "Error: $*" >&2
}

command -v adb >/dev/null 2>&1 || { err "adb is not on PATH"; exit 1; }

DEVICE_STATE=$(adb get-state 2>/dev/null | tr -d '\r\n')
[ "$DEVICE_STATE" = "device" ] || { err "no usable device (adb get-state said '$DEVICE_STATE')"; exit 1; }

# Nothing is verified unless the tool is really on the device: the jar is not a
# package, so it can only be looked for as a file.
adb shell "ls $JAR" 2>/dev/null | tr -d '\r' | grep -qx -- "$JAR" || {
    err "GetAppName is not installed: $JAR is not on the device"
    err "push it first with the GetAppName installer (install.sh)"
    exit 1
}

# The tool's real failure goes to stderr, so it is kept instead of discarded and
# shown if the capture comes back empty.
#
# The first TAB field of each line, minus the empty ones (the indented device
# header) and minus the column title row, whose first field is the word
# "Package": that is the title of the columns, not a package.
adb exec-out "CLASSPATH=$JAR app_process /data/local/tmp GetAppName --include-uninstalled" 2> "$ERR_FILE" \
    | tr -d '\r' | cut -f1 | grep -v '^$' | grep -vx 'Package' > "$LIST"

if [ ! -s "$LIST" ]; then
    if [ -s "$ERR_FILE" ]; then
        echo "GetAppName wrote this to stderr:" >&2
        cat "$ERR_FILE" >&2
    fi
    err "GetAppName returned no packages, see $LIST"
    exit 1
fi

rm -f "$ERR_FILE"

sh "$HERE/verifyPackages.sh" "$LIST" > VerifyReport.txt 2>&1
RC=$?
cat VerifyReport.txt
exit "$RC"

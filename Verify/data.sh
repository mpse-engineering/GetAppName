#!/bin/sh

HERE=$(cd "$(dirname "$0")" && pwd) || exit 1

ALIAS_GETAPPNAME='adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName'

# The folder the captures are written to. With no argument the device's serial
# number names it and the captures go into a data folder under it: the captures
# carry the device details, so the serial is what tells which device a folder
# came from.
DATA_DIR=${1:-}
if [ -z "$DATA_DIR" ]; then
    if ! command -v adb >/dev/null 2>&1; then
        echo "Error: adb is not on PATH, and it is needed to read the device serial"
        exit 1
    fi
    DATA_DIR=$(adb devices 2>/dev/null | tr -d '\r' | sed -n 's/^\([^[:blank:]]*\)[[:blank:]]*device$/\1/p')
    DEVICES=$(printf '%s\n' "$DATA_DIR" | grep -c .)
    if [ "$DEVICES" -eq 0 ]; then
        echo "Error: no device in state 'device' - adb devices lists none"
        exit 1
    fi
    if [ "$DEVICES" -gt 1 ]; then
        echo "Error: more than one device is attached, so the serial is not one:"
        printf '%s\n' "$DATA_DIR" | sed 's/^/    /'
        exit 1
    fi
    VERSION=$(sed -n '1p' "$HERE/../Version.txt" 2>/dev/null)
    if [ -z "$VERSION" ]; then
        echo "Version.txt not found or empty: $HERE/../Version.txt"
        exit 1
    fi
    DATA_DIR=$HERE/../testdata/$VERSION/$DATA_DIR/data
fi

echo "Data Dir       : $DATA_DIR"

mkdir -p "$DATA_DIR"

time $ALIAS_GETAPPNAME   --include-path --include-uninstalled --include-permissions --format-json > $DATA_DIR/allPath.json
time $ALIAS_GETAPPNAME    --include-uninstalled --include-permissions --format-json > $DATA_DIR/all.json

time $ALIAS_GETAPPNAME   --include-path --include-uninstalled --include-permissions  > $DATA_DIR/allPath.txt
time $ALIAS_GETAPPNAME    --include-uninstalled --include-permissions > $DATA_DIR/all.txt



#time adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName    --include-path --include-uninstalled   --format-json > $DATA_DIR/allPath.json
#time adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName     --include-uninstalled   --format-json > $DATA_DIR/all.json

#time adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName    --include-path --include-uninstalled  > $DATA_DIR/allPath.txt
#time adb exec-out CLASSPATH=/data/local/tmp/get_app_name_dex.jar app_process /data/local/tmp GetAppName     --include-uninstalled > $DATA_DIR/all.txt


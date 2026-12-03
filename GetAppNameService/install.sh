#!/bin/sh
# install.sh - install the APK and push the wrapper script to the device.
#
# Developer script: it runs straight from this folder and does not check any
# checksum. The published archive's install.sh does that; this one does not.
#
# Run it from anywhere - it changes into its own folder first, so the path to
# the installer is what matters, not where you are standing:
#   sh install.sh

set -u

APK=app/build/outputs/apk/release/GetAppNameService-release.apk
SCRIPT=getappnameservice.sh
DEST=/data/local/tmp/getappnameservice.sh

die() { echo "install: $*" >&2; exit 1; }

# Every file this script needs sits next to it, so it works from its own folder,
# from the folder above it, or by a path given from somewhere else entirely.
cd "$(dirname "$0")" || die "cannot enter the folder holding this script"

[ -f "$APK" ]    || die "missing $APK"
[ -f "$SCRIPT" ] || die "missing $SCRIPT"

# Say adb is missing instead of letting the install fail and reporting that as
# "adb install failed", which sends the reader looking at the device.
command -v adb >/dev/null 2>&1 || die "adb is not on PATH"

echo
echo "installing $APK"
adb install -r "$APK" || die "adb install failed"
adb push "$SCRIPT" "$DEST" || die "adb push failed"
adb shell chmod 755 "$DEST" || die "chmod failed"
echo "done - run:  adb exec-out $DEST"

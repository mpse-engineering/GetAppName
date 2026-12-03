#!/bin/sh
# uninstall.sh - remove the DEX tool from the device.
#
#   sh uninstall.sh
#
# Nothing was installed, so this is only the pushed jar. Running it when the jar
# is not there is harmless.

set -u

DEST=/data/local/tmp/get_app_name_dex.jar

die() { echo "uninstall: $*" >&2; exit 1; }

command -v adb >/dev/null 2>&1 || die "adb is not on PATH"

adb shell rm -f "$DEST" >/dev/null 2>&1 || die "could not remove $DEST"
echo "removed $DEST"

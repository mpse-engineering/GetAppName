#!/bin/sh
# uninstall.sh - remove the installed app and the pushed wrapper script.
#
#   sh uninstall.sh
#
# The package goes with adb uninstall. The wrapper pushed to /data/local/tmp
# survives an uninstall, so it is deleted here too. Running this when nothing is
# installed is harmless.

set -u

PKG=com.github.mpseengineering.getappnameservice
DEST=/data/local/tmp/getappnameservice.sh

die() { echo "uninstall: $*" >&2; exit 1; }

command -v adb >/dev/null 2>&1 || die "adb is not on PATH"

out=$(adb uninstall "$PKG" 2>&1)
case "$out" in
    *Success*)
        echo "uninstalled $PKG"
        ;;
    *"not installed"*|*"Unknown package"*)
        echo "not installed: $PKG - nothing to remove"
        ;;
    *)
        die "adb uninstall said: $out"
        ;;
esac

adb shell rm -f "$DEST" >/dev/null 2>&1 || die "could not remove $DEST"
echo "removed $DEST"

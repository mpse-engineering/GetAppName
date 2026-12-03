#!/bin/sh
# install.sh - push the DEX tool to the device. Nothing is installed:
# app_process runs the jar from /data/local/tmp.
#
# Developer script: it runs straight from this folder and does not check any
# checksum. The published archive's install.sh does that; this one does not.
#
# Run it from anywhere - it changes into its own folder first, so the path to
# the installer is what matters, not where you are standing:
#   sh install.sh

set -u

JAR=get_app_name_dex.jar
DEST=/data/local/tmp/get_app_name_dex.jar

die() { echo "install: $*" >&2; exit 1; }

# Every file this script needs sits next to it, so it works from its own folder,
# from the folder above it, or by a path given from somewhere else entirely.
cd "$(dirname "$0")" || die "cannot enter the folder holding this script"

md5_of() {
    if command -v md5sum >/dev/null 2>&1; then
        md5sum "$1" | cut -d' ' -f1
    elif command -v md5 >/dev/null 2>&1; then
        md5 -q "$1"
    elif command -v openssl >/dev/null 2>&1; then
        openssl md5 "$1" | sed 's/^.*= //'
    else
        echo ""
    fi
}

verify() {
    want=$(awk -v n="$1" '$2 == n {print $1; exit}' "$SUMS")
    [ -n "$want" ] || die "no entry for $1 in $SUMS"
    got=$(md5_of "$1")
    [ -n "$got" ] || die "no md5 tool found - need md5sum, md5 or openssl on PATH"
    [ "$want" = "$got" ] || die "checksum mismatch for $1: $SUMS says $want, file is $got"
    echo "ok   $1   $got"
}

[ -f "$JAR" ]  || die "missing $JAR"

# Say adb is missing instead of letting the push fail and reporting that as
# "adb push failed", which sends the reader looking at the device.
command -v adb >/dev/null 2>&1 || die "adb is not on PATH"

echo
echo "pushing $JAR"
adb push "$JAR" "$DEST" || die "adb push failed"
adb shell chmod 644 "$DEST" || die "chmod failed"
echo "done - run:  adb exec-out CLASSPATH=$DEST app_process / GetAppName"
# Set the shortcut up rather than asking the reader to paste it.
[ -n "${HOME:-}" ] || die "HOME is not set - cannot add the shortcut"
ALIAS="alias getappname='adb exec-out CLASSPATH=$DEST app_process /data/local/tmp GetAppName'"
PROFILE="$HOME/.profile"
if [ -n "${BASH_VERSION:-}" ] && [ -f "$HOME/.bashrc" ]; then
    PROFILE="$HOME/.bashrc"
fi
if grep -qF "alias getappname=" "$PROFILE" 2>/dev/null; then
    echo "shortcut already in $PROFILE"
else
    printf '\n# added by GetAppName install.sh\n%s\n' "$ALIAS" >> "$PROFILE" || die "could not write $PROFILE"
    echo "shortcut added to $PROFILE - open a new shell, or run: . $PROFILE"
fi

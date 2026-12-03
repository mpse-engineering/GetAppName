#!/bin/sh
# verifyPackages - compare a package-name list produced by one of the tools
# against the device's own list of packages.
#
# Usage:  ./verifyPackages.sh <ourListFile>
#
# The file passed in must hold one package name per line. The device list is
# written to PMList.txt in the current directory. The two sets must be exactly
# the same: a package on one side and not the other is a failure.
#
# The report states how many packages each side has, how many match, and then
# names every package that is missing from the tool's list and every name the
# tool reported that the device does not have.
#
# Both lists are removed when everything matches. On a failure both lists are
# kept in the current directory, the missing and extra names are written to
# MissingFromTool.txt and ExtraInTool.txt, and the exit status is 1.
#
# Only lines whose whole text is a legal package name (letters, digits,
# underscore, dot) are accepted into either list, so empty or stray device lines
# cannot be compared as nameless entries.

set -u

if [ $# -lt 1 ]; then
    echo "Error: usage: verifyPackages.sh <ourListFile>"
    exit 1
fi

OUR_FILE=$1
if [ ! -f "$OUR_FILE" ]; then
    echo "Error: no such list: $OUR_FILE"
    exit 1
fi

PM_FILE=PMList.txt
OUR_CLEAN="$OUR_FILE.clean"
MISSING_FILE=MissingFromTool.txt
EXTRA_FILE=ExtraInTool.txt
NAME_SHAPE='^[0-9A-Za-z_][0-9A-Za-z_.]*$'

if ! command -v adb >/dev/null 2>&1; then
    echo "Error: adb is not on PATH"
    exit 1
fi

STATE=$(adb get-state 2>/dev/null)
if [ "$STATE" != "device" ]; then
    echo "Error: no usable device (adb get-state said \"$STATE\")"
    exit 1
fi

# Every kind of package the device knows about: normal packages including the
# uninstalled ones, APEX modules, and packages that own a static shared library.
# pm list packages -u alone returns neither of the last two, which is how about
# 45 packages went missing on the Android 15 captures.
#
# The last two are asked for rather than assumed: there are no APEX modules
# before Android 10 and no static shared libraries before Android 7, and pm
# rejects an option it does not know. A source is used only when the device
# answers it with packages, and the report says which sources were used.
PART_FILE="$PM_FILE.parts"
APEX_FILE="$PM_FILE.apex"
SL_FILE="$PM_FILE.sl"

# pm list packages -u: every package the device knows about, uninstalled ones
# included. This one is on every release: if it answers nothing, pm was not
# accepted and nothing at all can be compared.
adb shell "pm list packages -u" 2>/dev/null \
    | tr -d '\r' \
    | sed 's/^package://' > "$PART_FILE"
if [ ! -s "$PART_FILE" ]; then
    rm -f "$PART_FILE"
    echo "Error: pm list packages -u returned nothing - pm was not accepted"
    exit 1
fi
BASE_COUNT=$(grep -c -E "$NAME_SHAPE" "$PART_FILE" | tr -d ' ')

# APEX modules: --apex-only is used only if the device answers it with packages.
APEX_COUNT=0
APEX_STATE="not supported by this device - skipped"
adb shell "pm list packages --apex-only" 2>/dev/null | tr -d '\r' > "$APEX_FILE"
if grep -q '^package:' "$APEX_FILE" 2>/dev/null; then
    APEX_COUNT=$(grep -c '^package:' "$APEX_FILE" | tr -d ' ')
    APEX_STATE="$APEX_COUNT package(s) - used"
    sed 's/^package://' "$APEX_FILE" >> "$PART_FILE"
fi
rm -f "$APEX_FILE"

# Packages that own a static shared library: identified by PM as
# <package>_<version>, while apps and the tool see the parent package, so the
# trailing _<digits> is removed here only. In pm list packages output an
# underscore followed by digits belongs to the real package name.
SL_COUNT=0
SL_STATE="none on this device - skipped"
adb shell "dumpsys package | grep -B 25 'STATIC_SHARED_LIBRARY' | grep 'Package \[' | sed -E 's/.*\[([^]]+)\].*/\1/' | sed -E 's/_[0-9]+$//'" 2>/dev/null \
    | tr -d '\r' > "$SL_FILE"
if [ -s "$SL_FILE" ]; then
    SL_COUNT=$(grep -c -E "$NAME_SHAPE" "$SL_FILE" | tr -d ' ')
    SL_STATE="$SL_COUNT package(s) - used"
    cat "$SL_FILE" >> "$PART_FILE"
fi
rm -f "$SL_FILE"

grep -E "$NAME_SHAPE" "$PART_FILE" | LC_ALL=C sort -u > "$PM_FILE"
rm -f "$PART_FILE"

PM_COUNT=$(wc -l < "$PM_FILE" | tr -d ' ')
if [ "$PM_COUNT" -eq 0 ]; then
    echo "Error: the device returned no packages, so nothing was compared"
    exit 1
fi

tr -d '\r' < "$OUR_FILE" | grep -E "$NAME_SHAPE" > "$OUR_CLEAN"
OUR_COUNT=$(wc -l < "$OUR_CLEAN" | tr -d ' ')

# Whole-line, literal match: x.y and x.y.z are different packages and neither
# can stand in for the other.
: > "$MISSING_FILE"
while IFS= read -r PKG; do
    grep -Fxq -- "$PKG" "$OUR_CLEAN" || printf '%s\n' "$PKG" >> "$MISSING_FILE"
done < "$PM_FILE"

: > "$EXTRA_FILE"
while IFS= read -r PKG; do
    grep -Fxq -- "$PKG" "$PM_FILE" || printf '%s\n' "$PKG" >> "$EXTRA_FILE"
done < "$OUR_CLEAN"

MISSING=$(wc -l < "$MISSING_FILE" | tr -d ' ')
EXTRA=$(wc -l < "$EXTRA_FILE" | tr -d ' ')
MATCHED=$((PM_COUNT - MISSING))

echo "Folder      : $(pwd)"
echo "Device list : $PM_FILE ($PM_COUNT packages)"
echo "  pm list packages -u         : $BASE_COUNT package(s) - used"
echo "  pm list packages --apex-only: $APEX_STATE"
echo "  static shared libraries     : $SL_STATE"
echo "Tool list   : $OUR_FILE ($OUR_COUNT packages)"
echo "Matched     : $MATCHED of $PM_COUNT device packages"
echo

if [ "$MISSING" -eq 0 ] && [ "$EXTRA" -eq 0 ]; then
    echo "PASSED - the tool reported every package on the device."
    rm -f "$OUR_CLEAN" "$MISSING_FILE" "$EXTRA_FILE"
    echo
    echo "Both lists are kept: $PM_FILE ($PM_COUNT) and $OUR_FILE ($OUR_COUNT)."
    exit 0
fi

echo "FAILED - the tool and the device do not list the same packages."
echo
echo "Packages on the device that $OUR_FILE does not have ($MISSING):"
if [ "$MISSING" -eq 0 ]; then
    echo "  none"
else
    sed 's/^/  /' "$MISSING_FILE"
fi
echo
echo "Packages in $OUR_FILE that the device does not have ($EXTRA):"
if [ "$EXTRA" -eq 0 ]; then
    echo "  none"
else
    # The line number says where in the tool's list the name sits, so a name that
    # is not a package at all - the columns' title row, say - is found in the
    # capture instead of having to be guessed at.
    while IFS= read -r PKG; do
        LINE=$(grep -nxF -- "$PKG" "$OUR_FILE" | sed -n '1s/:.*//p')
        printf '  %s  (line %s of %s)\n' "$PKG" "${LINE:-?}" "$OUR_FILE"
    done < "$EXTRA_FILE"
fi
echo
echo "Device packages absent from the tool list: $MISSING of $PM_COUNT."
echo "Missing names are in $PM_FILE and absent from $OUR_FILE."
echo "Extra names are in $OUR_FILE and absent from $PM_FILE."
echo "Both lists are kept in the folder above."

rm -f "$OUR_CLEAN"
exit 1

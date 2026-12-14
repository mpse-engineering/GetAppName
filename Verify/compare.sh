#!/bin/sh
# t.sh - the shell side of the harness t.bat runs for Windows.
#
# Usage:  sh Verify/compare.sh [name]
#
# With no name, the device serial number from "adb devices" names the run: the
# captures carry the device details now, so the folder is named for the device
# they came from and the user does not have to name it.
#
# It does what t.bat does: pushes both packages to the phone, captures the same
# four outputs from both tools into <version>/<dataName>/data and
# <version>/<dataName>/datas, then compares them.
#
# Each capture is compared in two parts, in the order the captures hold them:
# first the header block, field by field, then the package rows, in the order
# the tool emitted them - nothing is sorted, so the order is part of what is
# compared.
#
# Every header field is compared, including the ones a capture may write twice:
# a field with two values on one side and one on the other is a difference and is
# reported. Only three fields are left out, because they are the run and not the
# device: the auditor's name, the auditor's version, and the audit date, which is
# the clock time of that run and can never match between two runs.
#
# The build date is the one device field that is a clock reading, and the two
# tools print it in different zones - one the device's, one the build's own. A
# zone name such as CST is ambiguous, so the instant cannot be recovered from the
# text: the build date is compared as the day it names, and the exact build
# second is carried by fingerPrint, which is compared as it is printed.
#
# Rows are copied out of the captures onto scratch copies, never rewritten in
# place, so the captures themselves stay exactly as the tools wrote them.
#
# One pair is not a difference and does not fail the run: a static shared library
# whose two rows are identical except for the uid, with -1 on one side and a real
# uid on the other. That -1 is an API bug, not a fault in either tool and not a
# fault in the data; the rule is kept as narrow as that: same package, both rows
# STATIC_SHARED_LIBRARY, the uid the only field that differs, and -1 on exactly
# one side.
#
# Nothing is printed for a capture that matches. A mismatch names the tool and
# the capture folder each side came from, lists the packages that differ, and
# shows both rows of a package that is on both sides but differs in a field.

set -u
LC_ALL=C
export LC_ALL

# The name the run is kept under. With no argument the device's serial number
# names it: the captures carry the device details, so the serial is what tells
# which device a folder came from.
NAME_SOURCE=argument
DATA_NAME=${1:-}
if [ -z "$DATA_NAME" ]; then
    NAME_SOURCE="device serial"
    if ! command -v adb >/dev/null 2>&1; then
        echo "Error: adb is not on PATH, and it is needed to read the device serial"
        exit 1
    fi
    DATA_NAME=$(adb devices 2>/dev/null | tr -d '\r' | sed -n 's/^\([^[:blank:]]*\)[[:blank:]]*device$/\1/p')
    DEVICES=$(printf '%s\n' "$DATA_NAME" | grep -c .)
    if [ "$DEVICES" -eq 0 ]; then
        echo "Error: no device in state 'device' - adb devices lists none"
        exit 1
    fi
    if [ "$DEVICES" -gt 1 ]; then
        echo "Error: more than one device is attached, so the serial is not one:"
        printf '%s\n' "$DATA_NAME" | sed 's/^/    /'
        exit 1
    fi
fi

HERE=$(cd "$(dirname "$0")" && pwd) || exit 1
ROOT=$(cd "$HERE/.." && pwd) || exit 1

VERSION=$(sed -n '1p' "$ROOT/Version.txt" 2>/dev/null)
if [ -z "$VERSION" ]; then
    echo "Version.txt not found or empty: $ROOT/Version.txt"
    exit 1
fi
echo "Root Path      : $ROOT"
BASE_DIR=$HERE/../testdata/$VERSION
mkdir -p "$BASE_DIR" || { echo "Cannot create the version directory: $BASE_DIR"; exit 1; }
DATA_DIR=$BASE_DIR/$DATA_NAME/data
DATA_DIR_S=$BASE_DIR/$DATA_NAME/datas

# The record of the run: the report of the comparison, together with what the
# data files it compared are, kept under testdata/compare/<Version>/<argument>.
RECORD_DIR=$HERE/../testdata/compare/$VERSION/$DATA_NAME
REPORT=$RECORD_DIR/CompareReport.txt
rm -rf "$RECORD_DIR"
mkdir -p "$RECORD_DIR" || { echo "Cannot create the record folder: $RECORD_DIR"; exit 1; }

echo "Name           : $DATA_NAME ($NAME_SOURCE)"
echo "Version        : $VERSION"
echo "Base Dir       : $BASE_DIR"
echo "Data Dir       : $DATA_DIR"

rm -rf "$DATA_DIR" "$DATA_DIR_S"
mkdir -p "$DATA_DIR" "$DATA_DIR_S"

# The two packages this test compares. Nothing is built here: build.sh makes
# them and this only pushes them.
DEX_DIR=$ROOT/GetAppName
SVC_DIR=$ROOT/GetAppNameService
DEX_JAR=$DEX_DIR/get_app_name_dex.jar
SVC_APK=$SVC_DIR/app/build/outputs/apk/release/GetAppNameService-release.apk
DEX_DEST=/data/local/tmp/get_app_name_dex.jar
SVC_SH=/data/local/tmp/getappnameservice.sh

for FILE in "$DEX_JAR" "$SVC_APK"; do
    if [ ! -f "$FILE" ]; then
        echo "Cannot find $FILE - build it first"
        exit 1
    fi
done

# Both packages go to the phone before either capture: the two tools must be
# the same code on the phone at the time the data is taken, or the comparison is
# between two different versions.
#
# adb is handed a bare file name from the folder that holds it: an absolute
# MSYS path is rewritten before adb sees it and the push fails.
echo "pushing $DEX_JAR"
( cd "$DEX_DIR" && adb push get_app_name_dex.jar "$DEX_DEST" ) || { echo "adb push failed - the tests were not run"; exit 1; }
adb shell chmod 644 "$DEX_DEST" || { echo "chmod failed - the tests were not run"; exit 1; }

echo "pushing $SVC_APK"
( cd "$SVC_DIR" && adb install -r app/build/outputs/apk/release/GetAppNameService-release.apk ) || { echo "adb install failed - the tests were not run"; exit 1; }
( cd "$SVC_DIR" && adb push getappnameservice.sh "$SVC_SH" ) || { echo "adb push failed - the tests were not run"; exit 1; }
adb shell chmod 755 "$SVC_SH" || { echo "chmod failed - the tests were not run"; exit 1; }

sh "$HERE/data.sh" "$DATA_DIR" || { echo "data.sh failed - the captures were not compared"; exit 1; }
sh "$HERE/datas.sh" "$DATA_DIR_S" || { echo "datas.sh failed - the captures were not compared"; exit 1; }

# The comparison runs in the version folder and uses bare file names. diff here
# is a native Windows program: it cannot resolve an MSYS path such as /c/dev/...
# and reports a file bash has just written as missing.
cd "$BASE_DIR" || { echo "cannot enter $BASE_DIR - the captures were not compared"; exit 1; }

TOOL_A=GetAppName
TOOL_B=GetAppNameService
LABEL_A="$TOOL_A ($DATA_NAME/data)"
LABEL_B="$TOOL_B ($DATA_NAME/datas)"

day_of() {
    # $1 = a build date as the tool printed it, "Fri Aug 19 04:18:59 EDT 2022".
    # The zone name is dropped: date reads CST as US Central, which puts the same
    # build 14 hours away from what the other tool prints, so the instant cannot
    # be recovered from the text. The day the text names is compared instead.
    printf '%s' "$1" | awk '{ if (NF >= 4) print $2, $3, $NF; else print $0 }'
}

header_of() {
    # $1 = capture file, $2 = json or txt. Every field of the header block, one
    # per line as KEY<TAB>VALUE, in capture order, so a field the capture writes
    # twice appears twice. Only the three fields that are the run and not the
    # device are dropped: the auditor's name, the auditor's version, and the
    # audit date, which is nothing but the time of that run.
    if [ "$2" = json ]; then
        # A header field is an indented "key":value where the value is quoted or
        # a number - androidAPI is a bare number. That keeps out the "device":{
        # and "packages" : [ framing lines, and the rows, which start with {.
        tr -d '\r' < "$1" \
            | grep -E '^[[:blank:]]*"[A-Za-z][A-Za-z0-9]*"[[:blank:]]*:[[:blank:]]*("|[0-9])' \
            | while IFS= read -r LINE; do
                KEY=$(printf '%s' "$LINE" | sed -e 's/^[[:blank:]]*"//' -e 's/".*$//')
                VAL=$(printf '%s' "$LINE" | sed -e 's/^[^:]*:[[:blank:]]*//' -e 's/[[:blank:]]*$//' -e 's/^"//' -e 's/"$//')
                case $KEY in
                    auditor|auditorVersion|auditDate) continue ;;
                esac
                case $KEY in
                    *[Bb]uild*[Dd]ate*) VAL="@$(day_of "$VAL")" ;;
                esac
                printf '%s\t%s\n' "$KEY" "$VAL"
            done
    else
        # A header field is an indented line of the block: field 1 is empty, 2 is
        # the field's name and 3 and on are its value. The rows are not indented
        # and the column title starts with Package, so neither is a field.
        tr -d '\r' < "$1" \
            | grep -E '^[[:blank:]]+[^[:blank:]]' \
            | while IFS= read -r LINE; do
                KEY=$(printf '%s' "$LINE" | cut -f2)
                VAL=$(printf '%s' "$LINE" | cut -f3-)
                case $KEY in
                    [Aa]uditor|[Aa]uditor*[Vv]ersion|[Aa]udit[[:blank:]]*[Dd]ate) continue ;;
                esac
                case $KEY in
                    *[Bb]uild*[Dd]ate*) VAL="@$(day_of "$VAL")" ;;
                esac
                printf '%s\t%s\n' "$KEY" "$VAL"
            done
    fi
}

field_values() {
    # $1 = the values a capture holds for one field, one per line (empty when it
    # does not hold the field at all), $2 = the label of that side. Prints one
    # line per distinct value, with how many times the capture wrote it, so a
    # field written twice reads as such instead of as a doubled line.
    if [ -z "$1" ]; then
        echo "        $2: (not in this capture)"
        return
    fi
    printf '%s\n' "$1" | awk -v LABEL="$2" '
        { n[$0]++; if (!($0 in order)) { order[$0] = 1; keys[++k] = $0 } }
        END {
            for (i = 1; i <= k; i++) {
                v = keys[i]
                if (n[v] > 1) printf "        %s, %d times: %s\n", LABEL, n[v], v
                else          printf "        %s: %s\n", LABEL, v
            }
        }'
}

header_report() {
    # Reads the two header files written by header_of and prints one block for
    # each field whose values are not the same on both sides: the field, then the
    # value each capture holds. A field with two values on one side and one on
    # the other differs, so a field written twice is reported too. Nothing is
    # printed for a field that matches.
    cat "$HDR_A" "$HDR_B" \
        | cut -f1 \
        | awk '!seen[$0]++' \
        | while IFS= read -r KEY; do
            [ -n "$KEY" ] || continue
            VALS_A=$(awk -F '\t' -v K="$KEY" '$1 == K { print $2 }' "$HDR_A")
            VALS_B=$(awk -F '\t' -v K="$KEY" '$1 == K { print $2 }' "$HDR_B")
            [ "$VALS_A" = "$VALS_B" ] && continue
            echo "    $KEY"
            field_values "$VALS_A" "$LABEL_A"
            field_values "$VALS_B" "$LABEL_B"
        done
}

rows_of() {
    # $1 = capture file, $2 = json or txt. One row per line, in capture order.
    if [ "$2" = json ]; then
        # One object per line under the "packages" array; the leading indent and
        # the trailing comma are the only framing, and the last row has no comma.
        tr -d '\r' < "$1" \
            | sed -n -e 's/^[[:blank:]]*{/{/' -e 's/,$//' -e '/^{"package"/p'
    else
        # The device block is the TAB indented lines and the column title starts
        # with "Package"; neither of those is a row.
        tr -d '\r' < "$1" \
            | grep -v '^[[:blank:]]' \
            | grep -v '^Package[[:blank:]]' \
            | grep -v '^$'
    fi
}

names_of() {
    # $1 = json or txt. Reads rows on stdin, prints the package column.
    if [ "$1" = json ]; then
        sed -n 's/.*"package":"\([^"]*\)".*/\1/p'
    else
        cut -f1
    fi
}

row_of() {
    # $1 = package name, $2 = json or txt, $3 = a file of rows. Prints the rows
    # that name that package, exactly as the capture wrote them, so the field
    # that differs is on the screen instead of having to be found.
    if [ "$2" = json ]; then
        grep -F -- "\"package\":\"$1\"" "$3"
    else
        awk -F '\t' -v NAME="$1" '$1 == NAME' "$3"
    fi
}

is_known_uid_limitation() {
    # $1 = package name, $2 = json or txt. Returns 0 when the two rows of that
    # package differ in nothing but the uid, both rows are a
    # STATIC_SHARED_LIBRARY, and one uid is -1 while the other is a real uid.
    # That pair is an API bug and not a difference. Either capture is read as it
    # was written; nothing here changes what the tools produced.
    ROW_A=$(row_of "$1" "$2" "$ONLY_A")
    ROW_B=$(row_of "$1" "$2" "$ONLY_B")
    if [ -z "$ROW_A" ] || [ -z "$ROW_B" ]; then
        return 1
    fi
    if [ "$2" = json ]; then
        case $ROW_A in
            *'"type":"STATIC_SHARED_LIBRARY"'*) ;;
            *) return 1 ;;
        esac
        case $ROW_B in
            *'"type":"STATIC_SHARED_LIBRARY"'*) ;;
            *) return 1 ;;
        esac
        UID_A=$(printf '%s' "$ROW_A" | sed -n 's/.*"uid":\(-\{0,1\}[0-9][0-9]*\).*/\1/p')
        UID_B=$(printf '%s' "$ROW_B" | sed -n 's/.*"uid":\(-\{0,1\}[0-9][0-9]*\).*/\1/p')
        # The json row writes the keys as ", "key":value", so the blanks
        # around the uid are part of the row and are taken out with it. Without
        # that, removing the comma and the key left the blanks behind, the two
        # rows still differed and the one pair this rule exists for never passed.
        REST_A=$(printf '%s' "$ROW_A" | sed 's/,[[:blank:]]*"uid":[[:blank:]]*-\{0,1\}[0-9][0-9]*//')
        REST_B=$(printf '%s' "$ROW_B" | sed 's/,[[:blank:]]*"uid":[[:blank:]]*-\{0,1\}[0-9][0-9]*//')
    else
        if [ "$(printf '%s' "$ROW_A" | cut -f6)" != STATIC_SHARED_LIBRARY ] || [ "$(printf '%s' "$ROW_B" | cut -f6)" != STATIC_SHARED_LIBRARY ]; then
            return 1
        fi
        UID_A=$(printf '%s' "$ROW_A" | cut -f2)
        UID_B=$(printf '%s' "$ROW_B" | cut -f2)
        REST_A=$(printf '%s' "$ROW_A" | cut -f1,3-)
        REST_B=$(printf '%s' "$ROW_B" | cut -f1,3-)
    fi
    if [ "$REST_A" != "$REST_B" ]; then
        return 1
    fi
    if [ "$UID_A" = -1 ] && [ "$UID_B" != -1 ]; then
        return 0
    fi
    if [ "$UID_B" = -1 ] && [ "$UID_A" != -1 ]; then
        return 0
    fi
    return 1
}

# The comparison is a function so that its own output can be shown on the
# screen and also kept, word for word, in the record.
run_comparison() {
TESTED=0
PASSED=0

for SPEC in allPath.json all.json allPath.txt all.txt; do
    TESTED=$((TESTED + 1))
    case $SPEC in
        *.json) KIND=json ;;
        *)      KIND=txt ;;
    esac

    HDR_A=hdr_a_$SPEC
    HDR_B=hdr_b_$SPEC
    header_of "$DATA_DIR/$SPEC"   "$KIND" > "$HDR_A"
    header_of "$DATA_DIR_S/$SPEC" "$KIND" > "$HDR_B"

    # The header is the description of what was captured: if it is not the same
    # device on both sides, the rows below are not about the same thing and
    # matching them proves nothing.
    if [ ! -s "$HDR_A" ] || [ ! -s "$HDR_B" ]; then
        echo "Error: $SPEC has no device header - cannot tell what was captured"
        echo "    $HDR_A"
        echo "    $HDR_B"
        rm -f "$HDR_A" "$HDR_B"
        return 1
    fi

    HDR_OUT=hdr_diff_$SPEC
    header_report > "$HDR_OUT"
    HEADER_OK=1
    if [ -s "$HDR_OUT" ]; then
        HEADER_OK=0
        echo "Error: the header of $DATA_DIR/$SPEC and $DATA_DIR_S/$SPEC is different"
        echo "    (only the auditor name, the auditor version and the audit date are left out - they are the run, not the device)"
        echo "    (the build date is compared as the day it names - the tools print the same instant in different zones)"
        sed 's/^/    /' "$HDR_OUT"
    fi

    # The row copies sit in the version folder, which already exists: there is
    # no scratch directory to create and so nothing that can fail to be created.
    ROWS_A=rows_a_$SPEC
    ROWS_B=rows_b_$SPEC
    rows_of "$DATA_DIR/$SPEC"    "$KIND" > "$ROWS_A"
    rows_of "$DATA_DIR_S/$SPEC"  "$KIND" > "$ROWS_B"

    # An empty side means the capture is empty or the split produced nothing.
    # Nothing was compared, so nothing may be reported as passing.
    if [ ! -s "$ROWS_A" ] || [ ! -s "$ROWS_B" ]; then
        echo "Error: $SPEC could not be compared - a row copy is empty"
        echo "    $ROWS_A"
        echo "    $ROWS_B"
        rm -f "$ROWS_A" "$ROWS_B"
        return 1
    fi

    # One command decides pass or fail and reports what differs, so a failure
    # can never be printed with nothing to show for it.
    DIFF_OUT=rows_diff_$SPEC
    diff "$ROWS_A" "$ROWS_B" > "$DIFF_OUT"
    DIFF_RC=$?
    if [ "$DIFF_RC" -gt 1 ]; then
        echo "Error: the comparison of $SPEC failed with status $DIFF_RC"
        echo "    $DIFF_OUT"
        rm -f "$ROWS_A" "$ROWS_B"
        return 1
    fi
    if [ "$DIFF_RC" -eq 0 ]; then
        # The rows agree; the capture passes only if its header agreed too.
        if [ "$HEADER_OK" -eq 1 ]; then
            PASSED=$((PASSED + 1))
        fi
        rm -f "$HDR_A" "$HDR_B" "$HDR_OUT"
        continue
    fi

    ONLY_A=only_a_$SPEC
    ONLY_B=only_b_$SPEC
    sed -n 's/^< //p' "$DIFF_OUT" > "$ONLY_A"
    sed -n 's/^> //p' "$DIFF_OUT" > "$ONLY_B"
    # A name can turn up in the difference on both sides: the package is in both
    # captures and differs in a field, not missing from either. Those names are
    # separated out first, so each "only in" list holds names that really are on
    # that side alone and the same name is never printed as absent from both.
    #
    # uniq -d looks at adjacent lines only, so the names are sorted first: with
    # the input unsorted this section found nothing, and every package that is in
    # both captures went into the failure unnamed.
    NAMES_A=names_a_$SPEC
    NAMES_B=names_b_$SPEC
    COMMON=names_both_$SPEC
    names_of "$KIND" < "$ONLY_A" | sort -u > "$NAMES_A"
    names_of "$KIND" < "$ONLY_B" | sort -u > "$NAMES_B"
    cat "$NAMES_A" "$NAMES_B" | sort | uniq -d > "$COMMON"
    SOLO_A=only_names_a_$SPEC
    SOLO_B=only_names_b_$SPEC
    grep -vxF -f "$COMMON" "$NAMES_A" > "$SOLO_A"
    grep -vxF -f "$COMMON" "$NAMES_B" > "$SOLO_B"
    COUNT_A=$(wc -l < "$SOLO_A" | tr -d ' ')
    COUNT_B=$(wc -l < "$SOLO_B" | tr -d ' ')
    # The names in $COMMON are split in two: those whose only difference is the
    # uid of a static shared library (the API limit, see is_known_uid_limitation)
    # and the rest, which are what a failure is about.
    COMMON_REAL=names_both_real_$SPEC
    KNOWN_UID=known_uid_$SPEC
    : > "$COMMON_REAL"
    : > "$KNOWN_UID"
    while IFS= read -r PKG; do
        [ -n "$PKG" ] || continue
        if is_known_uid_limitation "$PKG" "$KIND"; then
            printf '%s\n' "$PKG" >> "$KNOWN_UID"
        else
            printf '%s\n' "$PKG" >> "$COMMON_REAL"
        fi
    done < "$COMMON"
    COUNT_COMMON=$(wc -l < "$COMMON_REAL" | tr -d ' ')
    COUNT_KNOWN=$(wc -l < "$KNOWN_UID" | tr -d ' ')

    # Nothing but the documented limitation: the capture passes, and the ignored
    # package is named so it is on the record instead of silently dropped.
    if [ "$COUNT_A" -eq 0 ] && [ "$COUNT_B" -eq 0 ] && [ "$COUNT_COMMON" -eq 0 ] && [ "$COUNT_KNOWN" -gt 0 ]; then
        echo "Known API limitation only, not counted as a difference: $COUNT_KNOWN package(s)"
        sed 's/^/        /' "$KNOWN_UID"
        echo "    (identical except the uid of a STATIC_SHARED_LIBRARY, -1 on the side that reads the APK)"
        if [ "$HEADER_OK" -eq 1 ]; then
            PASSED=$((PASSED + 1))
        fi
        rm -f "$HDR_A" "$HDR_B" "$HDR_OUT" "$COMMON_REAL" "$KNOWN_UID"
        continue
    fi

    echo "Error: $DATA_DIR/$SPEC and $DATA_DIR_S/$SPEC are different"
    echo "    $COUNT_A package(s) only in $LABEL_A, $COUNT_B only in $LABEL_B, $COUNT_COMMON in both with a field that differs"

    if [ "$COUNT_A" -gt 0 ]; then
        echo "    only in $LABEL_A:"
        sed 's/^/        /' "$SOLO_A"
    fi
    if [ "$COUNT_B" -gt 0 ]; then
        echo "    only in $LABEL_B:"
        sed 's/^/        /' "$SOLO_B"
    fi

    # Both rows are printed for a package that is in both captures, one under the
    # other, so the field that differs is visible instead of a name that says
    # nothing about what is wrong with it.
    if [ "$COUNT_COMMON" -gt 0 ]; then
        echo "    same package, other fields (GetAppName row, then GetAppNameService row):"
        while IFS= read -r PKG; do
            row_of "$PKG" "$KIND" "$ONLY_A" | sed 's/^/        < /'
            row_of "$PKG" "$KIND" "$ONLY_B" | sed 's/^/        > /'
        done < "$COMMON_REAL"
    fi

    # Named, but not a failure: the static shared library whose uid the service
    # cannot see.
    if [ "$COUNT_KNOWN" -gt 0 ]; then
        echo "    known API limitation, not a difference (uid of a STATIC_SHARED_LIBRARY):"
        sed 's/^/        /' "$KNOWN_UID"
    fi

    # Nothing nameable came out of the difference: show it verbatim rather than
    # report a failure with no content.
    if [ "$COUNT_A" -eq 0 ] && [ "$COUNT_B" -eq 0 ] && [ "$COUNT_COMMON" -eq 0 ]; then
        echo "    the row copies differ, and not by a package name:"
        sed 's/^/        /' "$DIFF_OUT"
    fi

    rm -f "$HDR_A" "$HDR_B" "$HDR_OUT"
done

# the row copies and the difference files were for this comparison only
rm -f rows_a_* rows_b_* rows_diff_* only_a_* only_b_* only_names_a_* only_names_b_* names_a_* names_b_* names_both_* names_both_real_* known_uid_* hdr_a_* hdr_b_* hdr_diff_*

if [ "$TESTED" -ne "$PASSED" ]; then
    echo "Error tests did not pass"
    return 1
fi

echo
echo
echo "======================================"
echo "Run $TESTED tests and all PASSED"
echo "======================================"
return 0
}

LOG=$BASE_DIR/compare_output.txt
run_comparison > "$LOG" 2>&1
RC=$?
cat "$LOG"

{
    echo "Compare report"
    echo "Version        : $VERSION"
    echo "Name           : $DATA_NAME ($NAME_SOURCE)"
    echo "Base Dir       : $BASE_DIR"
    echo
    echo "Data files"
    echo "  GetAppName        : $DATA_DIR"
    echo "  GetAppNameService : $DATA_DIR_S"
    for SPEC in allPath.json all.json allPath.txt all.txt; do
        case $SPEC in
            allPath.json) WHAT="json, device header, package, uid, label, install status, version name, type, path, permissions" ;;
            all.json)     WHAT="json, device header, package, uid, label, install status, version name, type, permissions" ;;
            allPath.txt)  WHAT="txt, device header, package, uid, label, install status, version name, type, path, permissions (tab separated)" ;;
            *)            WHAT="txt, device header, package, uid, label, install status, version name, type, permissions (tab separated)" ;;
        esac
        SIZE_A=$(wc -c < "$DATA_DIR/$SPEC" | tr -d ' ')
        SIZE_B=$(wc -c < "$DATA_DIR_S/$SPEC" | tr -d ' ')
        echo "    $SPEC - $WHAT"
        echo "        GetAppName        $SIZE_A bytes"
        echo "        GetAppNameService $SIZE_B bytes"
    done
    echo
    echo "Compare"
    cat "$LOG"
} > "$REPORT"

rm -f "$LOG"
echo "Report         : $REPORT"
exit "$RC"

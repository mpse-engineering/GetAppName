#!/system/bin/sh
# Usage:
#   getappnameservice.sh [--include-uninstalled] [--include-path] [--format-json]
#                        [--set pkgA pkgB ...]
#
# Same flags as GetAppName. Output format matches (TAB rows, or JSON-style
# single-quoted objects when --format-json is given).

PREFIX=$(date '+%Y%m%d%H%M%S')_$$
OUT="/sdcard/Android/data/com.github.mpseengineering.getappnameservice/files/${PREFIX}_package_service.txt"
ACTION=com.github.mpseengineering.getappnameservice.PACKAGE_SERVICE
COMP=com.github.mpseengineering.getappnameservice/.PackageServiceReceiver

SET_PKGS=""
EXTRAS=""

while [ $# -gt 0 ]; do
    case "$1" in
        --include-uninstalled)
            EXTRAS="$EXTRAS --ez include_uninstalled true"
            shift
            ;;
        --include-path)
            EXTRAS="$EXTRAS --ez include_path true"
            shift
            ;;
        --include-permissions)
            EXTRAS="$EXTRAS --ez include_permissions true"
            shift
            ;;
        --format-json)
            EXTRAS="$EXTRAS --ez format_json true"
            shift
            ;;
        --set)
            shift
            while [ $# -gt 0 ]; do
                case "$1" in
                    --*) break ;;
                    *)
                        if [ -z "$SET_PKGS" ]; then
                            SET_PKGS="$1"
                        else
                            SET_PKGS="$SET_PKGS,$1"
                        fi
                        shift
                        ;;
                esac
            done
            ;;
        *)
            echo "Unknown argument: $1" >&2
            echo "Usage: $0 [--include-uninstalled] [--include-path] [--format-json] [--set pkgA pkgB ...]" >&2
            exit 2
            ;;
    esac
done

if [ -n "$SET_PKGS" ]; then
    EXTRAS="$EXTRAS --esa set $SET_PKGS"
fi

am broadcast -a "$ACTION" -n "$COMP" --es file_prefix "$PREFIX" $EXTRAS >/dev/null 2>&1

i=0
while [ ! -f "$OUT" ]; do
    sleep 0.05
    i=$((i+1))
    if [ $i -gt 2400 ]; then
        echo "TIMEOUT waiting for $OUT" >&2
        echo "Is com.github.mpseengineering.getappnameservice installed? Did the receiver start?" >&2
        exit 1
    fi
done
cat "$OUT"
rm -f "$OUT"
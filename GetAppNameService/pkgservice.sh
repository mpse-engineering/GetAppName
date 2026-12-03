#!/system/bin/sh
# Usage: pkgservice.sh [am broadcast extras...]

PREFIX=$(date '+%Y%m%d%H%M%S')_$$
OUT="/sdcard/Android/data/com.github.mpseengineering.getappnameservice/files/${PREFIX}_package_service.txt"
ACTION=com.github.mpseengineering.getappnameservice.PACKAGE_SERVICE
COMP=com.github.mpseengineering.getappnameservice/.PackageServiceReceiver



am broadcast -a "$ACTION" -n "$COMP" --es file_prefix ${PREFIX} "$@" >/dev/null 2>&1

echo "Wait for $OUT"
# Wait for file to appear. Atomic rename means existence == complete.
i=0
while [ ! -f "$OUT" ]; do
    sleep 0.05
    i=$((i+1))
    if [ $i -gt 200 ]; then
        echo "TIMEOUT waiting for receiver" >&2
        exit 1
    fi
done
cat "$OUT"

#echo "Remove  $OUT"
rm -f "$OUT"
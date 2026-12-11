#!/system/bin/sh
MODDIR=${0%/*}
if [ -x /data/adb/ksu/bin/busybox ]; then BB=/data/adb/ksu/bin/busybox
else BB=/data/adb/magisk/busybox; fi
exec "$BB" sh "$MODDIR/worker.sh" "$MODDIR"

#!/system/bin/sh
set -eu
MODDIR=$1
STATE=/data/adb/screentime-enhanced-backup
if [ -x /data/adb/ksu/bin/busybox ]; then BB=/data/adb/ksu/bin/busybox
else BB=/data/adb/magisk/busybox; fi
"$BB" mkdir -p "$STATE"
"$BB" chmod 0700 "$STATE"
exec 8>"$STATE/worker.lock"
"$BB" flock -n 8 || exit 0
echo $$ >"$STATE/worker.pid"
enabled() {
  [ ! -f "$MODDIR/disable" ] && [ ! -f "$MODDIR/remove" ] && [ -f "$MODDIR/backup.sh" ] &&
  [ ! -f /data/adb/modules/screentime_enhanced_backup/disable ] &&
  [ ! -f /data/adb/modules/screentime_enhanced_backup/remove ]
}
while :; do
  enabled || exit 0
  if [ "$(getprop sys.boot_completed)" = 1 ] && [ "$(am get-started-user-state 0 2>/dev/null)" = RUNNING_UNLOCKED ]; then
    /system/bin/sh "$MODDIR/backup.sh" --once >/dev/null 2>&1 || true
    # Check module disable/remove once per minute between hourly snapshots.
    count=0
    while [ "$count" -lt 60 ]; do
      enabled || exit 0
      sleep 60
      count=$((count + 1))
    done
  else
    sleep 30
  fi
done

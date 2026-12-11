#!/system/bin/sh
# Read-only system sources. All bulk output stays on user 0's shared data volume.
set -eu
umask 0077
BASE=/data/media/0/Documents/ScreenTime/EnhancedBackup
STATE=/data/adb/screentime-enhanced-backup
if [ -x /data/adb/ksu/bin/busybox ]; then BB=/data/adb/ksu/bin/busybox
elif [ -x /data/adb/magisk/busybox ]; then BB=/data/adb/magisk/busybox
else echo "Root manager BusyBox unavailable" >&2; exit 1; fi
if [ "${1:-}" != --busybox-shell ]; then
  exec "$BB" sh "$0" --busybox-shell "$@"
fi
shift
exec 8>&-
DEST=${2:-$BASE}
[ "${1:---once}" = --once ] || { echo "Usage: backup.sh --once [destination]" >&2; exit 1; }
case "$DEST" in "$BASE"|"$BASE"/*) ;; *) echo "Unsafe backup destination" >&2; exit 1;; esac
case "$DEST/" in */../*|*/./*|*//*|*\\*) echo "Unsafe backup destination" >&2; exit 1;; esac
# Do not follow a pre-existing symlink out of the selected user-data directory.
ancestor=$DEST
while [ "$ancestor" != / ]; do
  [ ! -L "$ancestor" ] || { echo "Symlink in backup destination" >&2; exit 1; }
  ancestor=${ancestor%/*}; [ -n "$ancestor" ] || ancestor=/
done
[ "$(id -u)" = 0 ] || { echo "Root required for enhanced backup" >&2; exit 1; }
[ -d /data/media/0 ] || { echo "Primary user storage unavailable" >&2; exit 2; }
MIN_FREE=${SCREENTIME_MIN_FREE_KB:-1048576}
MAX_BACKUP=${SCREENTIME_MAX_BACKUP_KB:-1048576}
for number in "$MIN_FREE" "$MAX_BACKUP"; do
  case "$number" in ''|*[!0-9]*) echo "Limits must be positive integer KiB" >&2; exit 1;; esac
  [ "$number" -gt 0 ] && [ "$number" -le 2147483647 ] || exit 1
done
"$BB" mkdir -p "$STATE"
"$BB" chmod 0700 "$STATE"
exec 9>"$STATE/capture.lock"
"$BB" flock -n 9 || { echo "Enhanced backup already running" >&2; exit 75; }
[ ! -L "$DEST/.objects" ] || { echo "Symlink in backup destination object store" >&2; exit 1; }
"$BB" mkdir -p "$DEST/.objects"
"$BB" chown 1023:1023 "$DEST" "$DEST/.objects"
"$BB" chmod 0770 "$DEST" "$DEST/.objects"
timestamp=$("$BB" date -u +%Y-%m-%dT%H:%M:%SZ)
status_file() {
  temp="$DEST/.status-$$"
  printf '{"status":"%s","reason":"%s","updated_at":"%s"}\n' "$1" "$2" "$timestamp" >"$temp"
  "$BB" chown 1023:1023 "$temp"; "$BB" chmod 0640 "$temp"
  "$BB" mv -f "$temp" "$DEST/latest-status.json"
}
free=$("$BB" df -Pk "$DEST" | "$BB" awk 'NR==2 {print $4}')
used=$("$BB" du -sk "$DEST" | "$BB" awk '{print $1}')
for value in "$free" "$used"; do
  case "$value" in ''|*[!0-9]*) echo "Cannot determine destination space" >&2; exit 1;; esac
done
if [ "$free" -le "$MIN_FREE" ]; then status_file paused low_space; echo "Paused: low space"; exit 2; fi
if [ "$used" -ge "$MAX_BACKUP" ]; then status_file paused backup_budget; echo "Paused: backup budget"; exit 2; fi
room=$((MAX_BACKUP - used))
free_room=$((free - MIN_FREE))
[ "$room" -le "$free_room" ] || room=$free_room
# Reserve room for both payloads, errors and metadata. ulimit units vary by shell;
# this conservative fraction bounds even shells using 1024-byte file blocks.
cap=$((room / 4))
[ "$cap" -le 65536 ] || cap=65536
if [ "$cap" -lt 16 ]; then status_file paused backup_budget; echo "Paused: backup budget"; exit 2; fi
id=$(cat /proc/sys/kernel/random/uuid)
case "$id" in ''|*[!0-9a-f-]*) exit 1;; esac
pending="$DEST/.pending-$id"
"$BB" mkdir "$pending"
errors=''
result=0
(
  exec 9>&-
  ulimit -f "$cap"
  "$BB" timeout -k 5 60 "$BB" tar -cf "$pending/root-usagestats.tar" -C / data/system/usagestats data/system_ce/0/usagestats
) 2>"$pending/backup-errors.txt" || result=$?
if [ "$result" != 0 ]; then errors='"root-usagestats.tar":"snapshot command failed (exit '"$result"')"'; fi
result=0
(
  exec 9>&-
  ulimit -f "$cap"
  "$BB" timeout -k 5 60 /system/bin/dumpsys usagestats >"$pending/dumpsys-usagestats.txt"
) 2>>"$pending/backup-errors.txt" || result=$?
if [ "$result" != 0 ]; then
  [ -z "$errors" ] || errors="$errors,"
  errors="$errors\"dumpsys-usagestats.txt\":\"dumpsys command failed (exit $result)\""
fi
status=complete
[ -z "$errors" ] || status=incomplete
entries=''
for name in root-usagestats.tar dumpsys-usagestats.txt backup-errors.txt; do
  file="$pending/$name"
  [ -f "$file" ] || continue
  if [ "$name" = backup-errors.txt ] && [ ! -s "$file" ]; then "$BB" rm -f "$file"; continue; fi
  size=$("$BB" stat -c %s "$file")
  digest=$("$BB" sha256sum "$file" | "$BB" cut -d ' ' -f 1)
  object="$DEST/.objects/$digest"
  if [ -e "$object" ] || [ -L "$object" ]; then
    [ -f "$object" ] && [ ! -L "$object" ] || { echo "Invalid backup object" >&2; exit 1; }
    actual=$("$BB" sha256sum "$object" | "$BB" cut -d ' ' -f 1)
    [ "$actual" = "$digest" ] || { echo "Backup object checksum mismatch" >&2; exit 1; }
    "$BB" rm -f "$file"
  else
    "$BB" mv "$file" "$object"
    "$BB" chown 1023:1023 "$object"; "$BB" chmod 0640 "$object"
  fi
  "$BB" ln "$object" "$file"
  [ -z "$entries" ] || entries="$entries,"
  entries="$entries{\"path\":\"$name\",\"bytes\":$size,\"sha256\":\"$digest\"}"
done
printf '{"schema_version":1,"platform":"android","kind":"enhanced_backup","batch_id":"%s","captured_at":"%s","android_user":0,"status":"%s","source_errors":{%s},"files":[%s],"limitations":"Live best-effort snapshot, not transactional. Retained raw history only."}\n' "$id" "$timestamp" "$status" "$errors" "$entries" >"$pending/manifest.json"
"$BB" chown 1023:1023 "$pending" "$pending/manifest.json"
"$BB" chmod 0770 "$pending"; "$BB" chmod 0640 "$pending/manifest.json"
restorecon -R "$pending" 2>/dev/null || true
"$BB" sync
"$BB" mv "$pending" "$DEST/$id"
status_file "$status" snapshot_finished
echo "Enhanced backup $status: $id"
[ "$status" = complete ]

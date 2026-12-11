SKIPMOUNT=true
PROPFILE=false
POSTFSDATA=false
LATESTARTSERVICE=true
ui_print "- Backups: Documents/ScreenTime/EnhancedBackup (user data partition)"
ui_print "- Limits: 1 GiB backup budget, 1 GiB minimum free space, hourly"
ui_print "- Existing backups are never deleted automatically"
set_perm_recursive "$MODPATH" 0 0 0755 0644
for script in backup.sh service.sh worker.sh action.sh; do
  set_perm "$MODPATH/$script" 0 0 0755
done

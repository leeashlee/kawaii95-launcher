SKIPUNZIP=0
ui_print "- Kawaii95 outer screen v2: window, clock, pet + pack icons (Cozy Camp / Retro Girly)"
[ -f "$MODPATH/theme" ] || echo camp > "$MODPATH/theme"
# keep the user's choice across module updates
[ -f /data/adb/modules/kawaii95_subdisplay/theme ] && cp /data/adb/modules/kawaii95_subdisplay/theme "$MODPATH/theme"
ui_print "- Theme: $(cat $MODPATH/theme). Reboot, then use the Action button to switch."
set_perm_recursive "$MODPATH" 0 0 0755 0644

SKIPUNZIP=0
ui_print "- Kawaii95 status bar v1: Win95 strip, pixel tray, VT323 clock"
ui_print "- Needs LSPosed: enable 'Kawaii95 status bar' for System UI, then reboot."
ui_print "- Magisk > Modules > Action switches Cozy Camp / Retro Girly / off."
set_perm_recursive "$MODPATH" 0 0 0755 0644

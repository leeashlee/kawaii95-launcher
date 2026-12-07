#!/system/bin/sh
MODDIR=${0%/*}
CUR=$(cat "$MODDIR/theme" 2>/dev/null); [ "$CUR" = girly ] && NEW=camp || NEW=girly
sh "$MODDIR/apply.sh" "$NEW"
[ "$NEW" = camp ] && echo "Outer screen -> Cozy Camp" || echo "Outer screen -> Retro Girly"
cmd overlay list com.hnlens.app.subdisplay

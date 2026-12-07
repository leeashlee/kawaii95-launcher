#!/system/bin/sh
# apply.sh [camp|girly]  - enables one overlay, disables the other, redraws the outer screen
MODDIR=${0%/*}
T=${1:-$(cat "$MODDIR/theme" 2>/dev/null)}; [ "$T" = girly ] || T=camp
O=camp; [ "$T" = camp ] && O=girly
cmd overlay disable --user 0 com.kawaii95.subdisplay.$O >/dev/null 2>&1
cmd overlay enable  --user 0 com.kawaii95.subdisplay.$T >/dev/null 2>&1 || exit 1
echo "$T" > "$MODDIR/theme"
# the outer-screen app is persistent: stopping it makes the system restart it with the new layout
am force-stop com.hnlens.app.subdisplay >/dev/null 2>&1
exit 0

#!/system/bin/sh
# Re-applies the chosen theme after boot. cmd's output must not go to a file under /data/adb:
# system_server can't write there and the call fails ("Failed transaction").
MODDIR=${0%/*}
until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 2; done
sleep 5
for i in 1 2 3 4 5; do
  sh "$MODDIR/apply.sh" >/dev/null 2>&1 && cmd overlay list com.hnlens.app.subdisplay 2>/dev/null | grep -q '\[x\] com.kawaii95' && break
  sleep 5
done

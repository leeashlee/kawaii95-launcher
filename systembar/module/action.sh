#!/system/bin/sh
# Cycles camp -> girly -> off -> camp. Colours switch live; turning it on or off restarts SystemUI.
CUR=$(settings get global kawaii95_systembar)
case "$CUR" in
  girly) NEW=off ;;
  off)   NEW=camp ;;
  *)     NEW=girly ;;
esac
settings put global kawaii95_systembar "$NEW"
case "$NEW" in
  camp)  echo "Status bar -> Cozy Camp" ;;
  girly) echo "Status bar -> Retro Girly" ;;
  off)   echo "Status bar -> stock" ;;
esac
# on <-> off changes which hooks run: restart SystemUI (it comes straight back)
if [ "$NEW" = off ] || [ "$CUR" = off ]; then
  echo "Restarting System UI..."
  pkill -f com.android.systemui
fi

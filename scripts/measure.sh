#!/bin/bash
# On-phone performance check (phone unlocked, launcher in front, nobody touching it):
# cold start, then each page idle for a while: frames drawn, CPU time, memory.
# Measure the release build (`./gradlew :app:assembleFullRelease`): debug builds are several times slower.
#   scripts/measure.sh          Home only (20 s)
#   scripts/measure.sh pages    Home, Widgets, Tools, Photos, Programs (15 s each)
P=app.kawaii95.launcher
adb logcat -c
adb shell am force-stop $P; sleep 1.5
adb shell am start -n $P/.MainActivity >/dev/null 2>&1; sleep 5
adb logcat -d | grep -m1 "Displayed $P" | sed 's/.*Displayed/cold start:/'
PID=$(adb shell pidof $P)
cpu() { adb shell "cat /proc/$PID/task/*/schedstat" | awk '{s+=$1} END{printf "%d", s/1e6}'; }
measure() { # name, seconds
    adb shell dumpsys gfxinfo $P reset >/dev/null
    local a=$(cpu); sleep $2; local b=$(cpu)
    local frames=$(adb shell dumpsys gfxinfo $P | grep -m1 "Total frames" | awk '{print $NF}')
    echo "$1: $frames frames, cpu $((b - a)) ms in $2 s = $(( (b - a) / ($2 * 10) ))% of one core"
}
# One swipe per page (a single event, so phone lag can't leave us on the wrong page).
next() { adb shell input swipe 400 400 80 400 150; sleep 4; }
if [ "$1" = pages ]; then
    measure Home 15
    next; measure Widgets 15
    next; measure Tools 15
    next; measure Photos 15
    next; measure Programs 15
    adb shell input keyevent HOME
else
    measure Home 20
fi
adb shell dumpsys meminfo $P | grep "TOTAL PSS" | awk '{print "memory (PSS): " int($3/1024) " MB"}'

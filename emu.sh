#!/usr/bin/env bash
adb() { timeout 60 /usr/bin/env -S $(command -v -p adb || type -P adb) "$@"; }; P=ru.fpv.kb; O=out; mkdir -p $O; L() { echo "== $*" | tee -a $O/report.txt; }; shot() { adb exec-out screencap -p > $O/$1.png; }
adb wait-for-device; adb shell settings put global hide_error_dialogs 1; sleep 25
for v in old45 old56; do L $v; adb logcat -c; adb uninstall $P >/dev/null 2>&1; adb install -g $v.apk | tail -1 | tee -a $O/report.txt; adb shell am start -W -n $P/.Main | grep Status | tee -a $O/report.txt
 T=""; for i in $(seq 40); do T=$(adb logcat -d | grep -o "CI> tap [0-9]* [0-9]*" | tail -1); [ -n "$T" ] && break; sleep 2; done; echo "$T" | tee -a $O/report.txt; sleep 2; shot ${v}_a; adb shell input tap ${T#CI> tap }; sleep 9; shot ${v}_b
 adb logcat -d | grep -E "START u0.*VIEW|CI> UA|FATAL|Denied" | cut -c1-330 | tee -a $O/report.txt; adb shell dumpsys activity activities | grep -m1 -iE "topResumed|mResumed" | tee -a $O/report.txt
 adb shell am force-stop $P; adb install -r -g UTC.apk 2>&1 | tail -1 | tee -a $O/report.txt; adb shell dumpsys package $P | grep -E "versionName|versionCode" | tee -a $O/report.txt; adb shell am start -W -n $P/.Main | grep Status | tee -a $O/report.txt; sleep 9; shot ${v}_c; done
adb shell input keyevent HOME; sleep 2; adb shell input swipe 500 1700 500 300 200; sleep 4; shot drawer; adb shell monkey -p $P -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 3; adb shell input keyevent APP_SWITCH; sleep 3; shot recents; exit 0

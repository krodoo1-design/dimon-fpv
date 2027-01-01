#!/usr/bin/env bash
adb() { timeout 60 /usr/bin/env -S $(command -v -p adb || type -P adb) "$@"; }; P=ru.fpv.kb; O=out; mkdir -p $O; L() { echo "== $*" | tee -a $O/report.txt; }; shot() { adb exec-out screencap -p > $O/$1.png; }
N() { adb shell dumpsys notification --noredact | grep -A60 "NotificationRecord.*$P" | grep -E "tag=lock|android.title=|android.bigText|vis=|mTimeoutAfter|timeout" | cut -c1-200 | sort -u | tee -a $O/report.txt; }
adb wait-for-device; adb shell settings put global hide_error_dialogs 1; adb shell locksettings set-disabled false; sleep 30; adb logcat -c
adb install test.apk | tail -1 | tee -a $O/report.txt; adb shell am start -W -n $P/.Main | grep Status | tee -a $O/report.txt; sleep 12; adb shell pm grant $P android.permission.POST_NOTIFICATIONS; adb shell input keyevent KEYCODE_BACK
for i in $(seq 40); do adb logcat -d | grep -q "CI> lock ok" && break; sleep 1; done; T=$(date +%s); L показано; N
adb shell input keyevent KEYCODE_POWER; sleep 3; adb shell input keyevent KEYCODE_WAKEUP; sleep 3; shot a_lock; adb shell dumpsys window | grep -E "mDreamingLockscreen|isKeyguardShowing|showing=" | head -3 | tee -a $O/report.txt
L разблокировка; adb shell wm dismiss-keyguard; sleep 3; adb shell dumpsys notification | grep -c "tag=lock" | tee -a $O/report.txt; adb shell input keyevent KEYCODE_HOME; adb shell cmd statusbar expand-notifications; sleep 2; shot b_shade; adb shell cmd statusbar collapse
L "прошло $(( $(date +%s) - T )) с"; while [ $(( $(date +%s) - T )) -lt 68 ]; do sleep 1; done; L через 68 с; adb shell dumpsys activity activities | grep -m1 mResumed; adb shell dumpsys notification | sed -n '/Notification List/,/mArchive\|Archive/p' | grep -c "tag=lock" | tee -a $O/report.txt
L журнал; adb logcat -d | grep -E "CI>|FATAL|VerifyError" | sed 's/.*CONSOLE([0-9]*)\] //' | cut -c1-220 | awk '!a[$0]++' | head -30 | tee -a $O/report.txt; exit 0

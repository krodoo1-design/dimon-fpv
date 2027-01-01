#!/usr/bin/env bash
adb() { timeout 60 /usr/bin/env -S $(command -v -p adb || type -P adb) "$@"; }; P=ru.fpv.kb; O=out; mkdir -p $O; L() { echo "== $*" | tee -a $O/report.txt; }; shot() { adb exec-out screencap -p > $O/$1.png; }
N() { adb shell dumpsys notification --noredact | grep -A60 "NotificationRecord.*$P" | grep -E "tag=lock|android.title=|android.bigText|vis=|mTimeoutAfter|timeout" | cut -c1-200 | sort -u | tee -a $O/report.txt; }
adb wait-for-device; adb shell settings put global hide_error_dialogs 1; adb shell locksettings set-disabled false; sleep 30; adb logcat -c
adb install test.apk | tail -1 | tee -a $O/report.txt; adb shell am start -W -n $P/.Main | grep Status | tee -a $O/report.txt; sleep 12; adb shell pm grant $P android.permission.POST_NOTIFICATIONS; adb shell input keyevent KEYCODE_BACK
for i in $(seq 40); do adb logcat -d | grep -q "CI> lock ok" && break; sleep 1; done; T=$(date +%s); L показано; N
adb shell input keyevent KEYCODE_POWER; sleep 3; adb shell input keyevent KEYCODE_WAKEUP; sleep 3; shot a_lock; adb shell dumpsys window | grep -E "mDreamingLockscreen|isKeyguardShowing|showing=" | head -3 | tee -a $O/report.txt
cnt() { adb shell dumpsys notification | sed -n '/Notification List/,/Archive/p' | grep -c "tag=lock" | tee -a $O/report.txt; }
tapt() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1; XY=$(python3 - "$@" <<'Y'
import re,sys
s=open('/tmp/u.xml',encoding='utf8').read()
for n in re.findall(r'<node [^>]*>',s):
    t=[(re.search(' '+k+'="([^"]*)"',n) or [0,''])[1].lower() for k in('text','content-desc')]
    if sys.argv[1].lower() in t:
        m=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n);print((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2);break
Y
); echo "$1: $XY" | tee -a $O/report.txt; [ -n "$XY" ] && adb shell input tap $XY; }
L до; cnt; tapt Expand; sleep 2; shot b_open; tapt "Закрыть"; sleep 2; L после кнопки; cnt; shot c_closed; adb shell dumpsys window | grep -E "isKeyguardShowing" | head -1 | tee -a $O/report.txt
L второй раз: смахнуть; adb shell locksettings set-pin 1234; adb shell wm dismiss-keyguard; adb shell input keyevent KEYCODE_WAKEUP; adb shell input text 1234; adb shell input keyevent 66; sleep 2; adb logcat -c; adb shell am force-stop $P; adb shell am start -W -n $P/.Main | grep Status; for i in $(seq 30); do adb logcat -d | grep -q "CI> lock ok" && break; sleep 1; done; adb shell input keyevent KEYCODE_POWER; sleep 3; adb shell input keyevent KEYCODE_WAKEUP; sleep 3; cnt; shot d_pin; tapt Expand; sleep 2; tapt "Закрыть"; sleep 2; L с паролем после кнопки; cnt; shot e_pin; adb shell dumpsys window | grep -E "isKeyguardShowing" | head -1 | tee -a $O/report.txt
L журнал; adb logcat -d | grep -E "CI>|FATAL|VerifyError" | sed 's/.*CONSOLE([0-9]*)\] //' | cut -c1-220 | awk '!a[$0]++' | head -30 | tee -a $O/report.txt; exit 0

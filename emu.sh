#!/usr/bin/env bash
adb() { timeout 60 /usr/bin/env -S $(command -v -p adb || type -P adb) "$@"; }; P=ru.fpv.kb; O=out; mkdir -p $O; L() { echo "== $*" | tee -a $O/report.txt; }; shot() { adb exec-out screencap -p > $O/$1.png; }
tapt() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1; XY=$(python3 - "$1" <<'Y'
import re,sys
s=open('/tmp/u.xml',encoding='utf8').read()
for n in re.findall(r'<node [^>]*>',s):
    if (re.search(r' text="([^"]*)"',n) or [0,''])[1].lower()==sys.argv[1].lower():
        m=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n);print((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2);break
Y
); echo "нажатие «$1»: $XY" | tee -a $O/report.txt; [ -n "$XY" ] && adb shell input tap $XY; }
adb wait-for-device; adb shell settings put global hide_error_dialogs 1; sleep 40; adb logcat -c
L старая; adb install old.apk | tail -1 | tee -a $O/report.txt; adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $P/.Main >/dev/null; sleep 45; shot a_old; adb shell am force-stop $P
L новая поверх; adb install -r test.apk | tail -1 | tee -a $O/report.txt; adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $P/.Main | grep -E "Status|Activity" | tee -a $O/report.txt; sleep 22; shot b_new; for i in 1 2 3 4 5 6; do adb shell dumpsys window | grep -q "mCurrentFocus.*permission" && break; sleep 2; done; shot c_perm; tapt "Allow"; sleep 9; adb logcat -d -b all > /tmp/all1.txt; grep -E 'ru.fpv.kb|ANR|ActivityTaskManager|am_|wm_|lmk' /tmp/all1.txt | grep -v 'CI>' | cut -c1-240 | tail -120 > $O/am1.txt; shot d_batt; tapt "Allow"; sleep 5; shot e_done
L служба; adb shell dumpsys activity services $P | grep -E "ServiceRecord.*Push|isForeground" | cut -c1-90 | tee -a $O/report.txt; adb shell dumpsys deviceidle whitelist | grep $P | tee -a $O/report.txt; adb shell dumpsys package $P | grep -E "versionName|POST_NOTIF.*granted" | tee -a $O/report.txt
adb shell input keyevent KEYCODE_HOME; sleep 8; adb shell cmd statusbar expand-notifications; sleep 2; shot f_shade; adb shell cmd statusbar collapse; L сеть; adb shell dumpsys notification --noredact | grep -E "android.title" | sort -u | tee -a $O/report.txt
adb logcat -d -b all | grep -E 'ru.fpv.kb|ActivityTaskManager|ActivityManager|FATAL|DEBUG|lowmemory|lmkd|PermissionController' | grep -v 'CI>' | cut -c1-240 | tail -160 > $O/am.txt
L журнал; adb logcat -d | grep -E "CI>|FATAL|VerifyError|Uncaught" | grep -v JavaBinder | sed 's/.*CONSOLE([0-9]*)\] //' | cut -c1-260 | awk '!a[$0]++' | head -40 | tee -a $O/report.txt; exit 0

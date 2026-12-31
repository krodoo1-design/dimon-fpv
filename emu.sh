#!/usr/bin/env bash
P=ru.fpv.kb; O=out; mkdir -p $O; L() { echo "== $*" | tee -a $O/report.txt; }; shot() { adb exec-out screencap -p > $O/$1.png; }
tapt() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1; XY=$(python3 - "$1" <<'Y'
import re,sys
s=open('/tmp/u.xml',encoding='utf8').read()
for n in re.findall(r'<node [^>]*>',s):
    if sys.argv[1] in (re.search(r'text="([^"]*)"',n) or [0,''])[1] or sys.argv[1] in (re.search(r'content-desc="([^"]*)"',n) or [0,''])[1] or ('hint="%s'%sys.argv[1]) in n:
        m=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n);print((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2);break
Y
); echo "нажатие «$1»: $XY" | tee -a $O/report.txt; [ -n "$XY" ] && adb shell input tap $XY; }
adb wait-for-device; adb logcat -c
L старая; adb install old.apk | tail -1 | tee -a $O/report.txt; adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $P/.Main >/dev/null; sleep 16; tapt "Введите позывной"; sleep 1; adb shell input text Tester77; adb shell input keyevent 111; sleep 1; tapt "Войти"; sleep 7; tapt "Перейти к справочнику"; sleep 4; shot a_old
adb shell am force-stop $P
L новая поверх; adb install -r test.apk | tail -1 | tee -a $O/report.txt; adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $P/.Main | grep -E "Status|Activity" | tee -a $O/report.txt; sleep 18; shot b_new; tapt "Понятно"; sleep 9; shot c_ask; tapt "Включить"; sleep 3; shot d_perm; tapt "Allow"; sleep 4; shot e_batt; tapt "Разрешить"; sleep 3; shot f_battsys; tapt "Allow"; sleep 3; shot g_done
L служба; adb shell dumpsys activity services $P | grep -E "ServiceRecord.*Push|isForeground" | cut -c1-90 | tee -a $O/report.txt; adb shell dumpsys deviceidle whitelist | grep $P | tee -a $O/report.txt; adb shell dumpsys package $P | grep -E "versionName|POST_NOTIF.*granted" | tee -a $O/report.txt
L ошибки; adb logcat -d | grep -E "Uncaught|FATAL|AndroidRuntime: |VerifyError" | cut -c1-300 | head -20 | tee -a $O/report.txt; exit 0

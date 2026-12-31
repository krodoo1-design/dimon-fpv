#!/usr/bin/env bash
# проверка на эмуляторе: запуск, приём, подделки, сон, перезагрузка
export API; P=ru.fpv.kb; O=out; mkdir -p $O; L() { echo "== $*" | tee -a $O/report.txt; }
titles() { adb shell dumpsys notification --noredact | tr -d '\r' | awk '/NotificationRecord\(/{p=($0 ~ /ru.fpv.kb/)} p && /android.title=|android.text=/{print}' | sed 's/^ *//' | sort -u; }
waitfor() { local t0=$(date +%s%N); for i in $(seq 1 ${2:-40}); do if titles | grep -q "$1"; then echo "есть «$1» через $(( ($(date +%s%N)-t0)/1000000 )) мс" | tee -a $O/report.txt; return 0; fi; sleep 0.3; done; echo "НЕТ «$1»" | tee -a $O/report.txt; return 1; }
shot() { adb exec-out screencap -p > $O/$1.png; }
adb wait-for-device; adb logcat -c; adb install -r test.apk | tee -a $O/report.txt
adb shell pm grant $P android.permission.POST_NOTIFICATIONS; adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $P/.Main | tee -a $O/report.txt; sleep 14; shot app
L служба; adb shell dumpsys activity services $P | grep -E "ServiceRecord|isForeground|types=" | tee -a $O/report.txt
adb shell input keyevent KEYCODE_HOME; sleep 6
L сообщение; node send.mjs dm A1 | tee -a $O/report.txt; waitfor "Новое сообщение"; node send.mjs dm A1; node send.mjs dm1 A2; waitfor "Новых сообщений: 2"
L беседа; node send.mjs grp; waitfor "Учебная группа"
L новость; node send.mjs news; waitfor "Проверка новости"
L обновление; node send.mjs upd; waitfor "Вышло обновление 5.1"
L жалоба; node send.mjs fb; waitfor "Новая жалоба"
L лишнее; node send.mjs stranger; node send.mjs service; node send.mjs fake; node send.mjs updfake; sleep 6; titles | tee -a $O/report.txt
adb shell cmd statusbar expand-notifications; sleep 2; shot shade; adb shell cmd statusbar collapse
L "глубокий сон без разрешения"; adb shell dumpsys battery unplug; adb shell input keyevent KEYCODE_SLEEP; sleep 2; adb shell dumpsys deviceidle force-idle | tee -a $O/report.txt; sleep 5; node send.mjs dm S1; waitfor "Новых сообщений: 3" 60
L "глубокий сон с разрешением"; adb shell dumpsys deviceidle unforce; adb shell dumpsys deviceidle whitelist +$P; sleep 3; adb shell dumpsys deviceidle force-idle; sleep 8; node send.mjs dm S2; waitfor "Новых сообщений: 4" 60
adb shell dumpsys deviceidle unforce; adb shell dumpsys battery reset; adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; sleep 2
L "нажатие на уведомление"; adb shell cmd statusbar expand-notifications; sleep 2; adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb pull /sdcard/u.xml $O/u.xml >/dev/null; XY=$(python3 -c "
import re;s=open('$O/u.xml').read();m=re.search(r'text=\"Лис\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',s);print((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2) if m else print('')"); echo "точка $XY" | tee -a $O/report.txt; [ -n "$XY" ] && adb shell input tap $XY; sleep 5; shot tapped; titles | tee -a $O/report.txt; adb shell dumpsys activity activities | grep -E "Hist +#|topResumed" | head -8 | tee -a $O/report.txt
L "закрыто из списка недавних"; adb shell input keyevent KEYCODE_HOME; sleep 2; T=$(adb shell am stack list | tr -d '\r' | grep $P | grep -oE "taskId=[0-9]+" | head -1 | cut -d= -f2); adb shell am stack remove $T; sleep 5; node send.mjs dm R1; waitfor "Новое сообщение"
L перезагрузка; adb logcat -d > $O/log1.txt; adb reboot; sleep 10; adb wait-for-device; for i in $(seq 1 90); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done; sleep 45; adb shell dumpsys activity services $P | grep -E "ServiceRecord|isForeground" | tee -a $O/report.txt; node send.mjs news 2; waitfor "Проверка новости 2" 80
adb logcat -d > $O/log2.txt; L журнал; grep -hE "CI>|FATAL|AndroidRuntime|VerifyError|Rejecting|ForegroundService" $O/log1.txt $O/log2.txt | grep -E "CI>|$P|FATAL|Verify|Rejecting" | cut -c1-260 | head -40 | tee -a $O/report.txt
rm -f $O/log1.txt $O/log2.txt $O/u.xml; exit 0

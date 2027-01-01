#!/usr/bin/env bash
adb() { timeout 60 /usr/bin/env -S $(command -v -p adb || type -P adb) "$@"; }; P=ru.fpv.kb; O=out; mkdir -p $O; L() { echo "== $*" | tee -a $O/report.txt; }; shot() { adb exec-out screencap -p > $O/$1.png; }
w8() { for i in $(seq 60); do adb logcat -d | grep -q "CI> шаг $1" && { sleep 3; return; }; sleep 1; done; L "нет шага $1"; }
adb wait-for-device; adb shell settings put global hide_error_dialogs 1; sleep 30; adb logcat -c; adb install -g test.apk | tail -1 | tee -a $O/report.txt; adb shell am start -W -n $P/.Main | grep Status | tee -a $O/report.txt
w8 вход; shot a; w8 вопросы; shot b; w8 карта; shot c; w8 кабинет; shot d; w8 день; shot e; w8 клавиатура; XY=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); adb shell input tap $(( ${XY%x*} / 2 )) $(( ${XY#*x} * 4 / 10 )); sleep 3; shot f; w8 игра; sleep 2; shot g; w8 "после игры"; shot h
L журнал; adb logcat -d | grep -E "CI>|FATAL|VerifyError|AndroidRuntime" | sed 's/.*CONSOLE([0-9]*)\] //' | cut -c1-220 | awk '!a[$0]++' | head -40 | tee -a $O/report.txt; exit 0

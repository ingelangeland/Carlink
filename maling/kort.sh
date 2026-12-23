#!/usr/bin/env bash
set -u
O=ut-maling; mkdir -p $O; L=no.carlink.launcher/no.carlink.ReceiverActivity
adb shell settings put global window_animation_scale 0; adb shell settings put global transition_animation_scale 0
adb shell svc power stayon true; adb shell wm density 160; adb shell settings put global hide_error_dialogs 1
adb shell settings put secure immersive_mode_confirmations confirmed; adb shell input keyevent 82
adb install -r -g launcher-debug.apk
adb shell cmd role add-role-holder android.app.role.HOME no.carlink.launcher 2>/dev/null
adb shell am start -W -n $L --ez demo true --ez mousedemo true --es show home; sleep 6
adb shell settings put secure enabled_accessibility_services no.carlink.launcher/no.carlink.JoyMouseService
adb shell settings put secure accessibility_enabled 1; sleep 6
t() { adb shell am start -n $L --ez demo true --es tilfelle $1 ${3:-} >/dev/null; sleep $2; adb exec-out screencap -p > $O/$1.png; }
tapp() { read x y w h < <(adb logcat -d -s KortTest:I | grep ' card ' | tail -1 | tr -d '\r' | sed 's/.* card //'); adb shell input tap $((x+w-$1)) $((y+h/2)); }
adb shell am start -W -n $L --ez demo true --es phonedemo none --es show home >/dev/null; sleep 3
t kobler 1; t ny 2; sleep 7; t samme 2; t historikk 2; t ikkelive 1; t eget 1; t to 4; sleep 8
t ringer 2; t rygger 2; t ferdig 1; t popupav 2; t meldav 2; t klokkeav 2; sleep 7
adb shell am start -n $L --ez demo true --es tilfelle gruppe >/dev/null; sleep 1; adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 5
adb exec-out screencap -p > $O/gruppe-over-app.png; tapp 230; sleep 3; adb exec-out screencap -p > $O/gruppe-open.png
adb shell am start -W -n $L --ez demo true --es show messages --es conv sms:41000000 >/dev/null; sleep 2
t aapen 2; t annen 2; tapp 70; sleep 2; adb exec-out screencap -p > $O/annen-dismiss.png
adb logcat -d -v time | grep -E 'KortTest|message card|message received|FATAL|caught' > $O/logg.txt; cat $O/logg.txt
adb logcat -d | grep -cE 'Mamma|Middag|Familien|Kommer straks' > $O/innhold-i-logg.txt
adb logcat -d | grep -E 'Mamma|Middag|Familien|Kommer straks' | head >> $O/innhold-i-logg.txt; cat $O/innhold-i-logg.txt
exit 0

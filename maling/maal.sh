#!/usr/bin/env bash
# Midlertidig: filmer at notifikasjonskortet går bort, og logger hver tegning av det mørke feltet.
set -u
O=ut-maling; mkdir -p $O; L=no.carlink.launcher/no.carlink.ReceiverActivity
adb shell settings put global window_animation_scale 0; adb shell settings put global transition_animation_scale 0
adb shell svc power stayon true; adb shell wm density 160; adb shell settings put global hide_error_dialogs 1
adb shell settings put secure immersive_mode_confirmations confirmed; adb shell input keyevent 82
adb install -r -g launcher-debug.apk
adb shell cmd role add-role-holder android.app.role.HOME no.carlink.launcher 2>/dev/null
adb shell am start -W -n $L --ez demo true --ez mousedemo true --es show home; sleep 8
adb shell settings put secure enabled_accessibility_services no.carlink.launcher/no.carlink.JoyMouseService
adb shell settings put secure accessibility_enabled 1; sleep 8
adb shell am start -W -n $L --ez demo true --ez mousedemo true --es show home; sleep 10
n() { adb logcat -d -s VarselMaling:I | grep -c "$1"; }
round() { # navn, type (auto|dismiss|app), sekunder framme før trykk
  local c0=$(n ' show')
  if [ "$2" = app ]; then
    adb shell am start -n $L --ez demo true --ei notifdemo 3500 >/dev/null; sleep 1; adb shell am start -a android.settings.SETTINGS >/dev/null
  else adb shell am start -n $L --ez demo true --ei notifdemo 1500 >/dev/null; fi
  for i in $(seq 1 60); do [ "$(n ' show')" -gt "$c0" ] && break; sleep 0.2; done
  adb logcat -d -s VarselMaling:I | tail -1 | sed "s/^/$1 sist: /"
  if [ "$2" = dismiss ]; then
    sleep "$3"; adb shell screenrecord --bit-rate 20000000 --time-limit 4 /sdcard/r.mp4 & sleep 1.8
    read x y w h < <(adb logcat -d -s VarselMaling:I | grep ' card ' | tail -1 | tr -d '\r' | sed 's/.* card //')
    adb shell input tap $((x+w-70)) $((y+h/2)); wait $!
  else sleep 4.6; adb shell screenrecord --bit-rate 20000000 --time-limit 4 /sdcard/r.mp4; fi
  sleep 1; adb pull /sdcard/r.mp4 $O/$1.mp4 >/dev/null; sleep 1
}
adb exec-out screencap -p > $O/hjem.png
case "$K" in
  auto) for i in 1 2 3 4 5 6; do round auto$i auto; done ;;
  dismiss) for i in 1 2 3 4 5 6; do round dismiss$i dismiss 0.$((i*3%10)); done ;;
  app) for i in 1 2 3 4; do round app$i app; done ;;
esac
adb logcat -d -s VarselMaling:I > $O/logg.txt
adb logcat -d | grep -A5 'FATAL EXCEPTION' > $O/krasj.txt
exit 0

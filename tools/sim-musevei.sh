#!/usr/bin/env bash
# Musas vei over sidene i menyen, som i bil-økt 4 (26. desember, 17:11): Learning, hjem, Settings, Screen, Look, Tilbake, All apps.
# Egen jobb på Android 9, ved siden av de andre. Veien gås fire ganger: uten rettelsene, med hver av dem, og med begge (sjekk-plasser.sh).
# CarLink og musetjenesten starter på nytt hver gang slik bilen gjør det, og tommelen hviler på stikka hele veien: da har musa tastefokuset.
set -u
ADB_BIN="$(command -v adb)"
adb() { timeout 120 "$ADB_BIN" "$@"; }
OUT=sim; SIM="${SIM:-bil-musevei}"; TAG="${TAG:-}"; mkdir -p "$OUT"
L=no.carlink.launcher/no.carlink.ReceiverActivity; MUS=no.carlink.launcher/no.carlink.JoyMouseService
at() { adb shell am start -W -n "$L" --ez demo true --es phonedemo none "$@" > /dev/null; }
shot() { sleep "$2"; adb exec-out screencap -p > "$OUT/$SIM$TAG-$1.png"; echo "skjermbilde $SIM$TAG-$1"; }
# «look» er det som slår på CarLinks linjer i systemloggen, og må med hver gang: etter en omstart er de av igjen
# 0,9 s + 8 stopp på 0,7 s, mer når noe ikke lyser: vent på linja den skriver, høyst 25 s
linjer() { grep -ac 'mouse: demo walk ' "$OUT/logcat-stream.txt"; }
walk() { local n i; n=$(linjer); at --es look CLASSIC --es walk "$1" --ei stops 8; for i in $(seq 50); do sleep 0.5; [ "$(linjer)" -gt "$n" ] && return; done; echo "FEIL veien over $1 ble aldri ferdig"; }
# Som ved bilstart: Android har stoppet CarLink, appen starter, og musetjenesten settes på igjen (MouseRescue.write, uten root her)
bilstart() {
  adb shell am force-stop no.carlink.launcher; adb shell settings delete secure enabled_accessibility_services > /dev/null; sleep 2
  at --es show home; sleep 2
  adb shell "settings put secure enabled_accessibility_services $MUS; settings put secure accessibility_enabled 1"; sleep 4
}

adb shell settings put global window_animation_scale 0; adb shell settings put global transition_animation_scale 0
adb shell svc power stayon true; adb shell wm density "${DENS:-160}"
adb shell settings put global hide_error_dialogs 1; adb shell settings put secure immersive_mode_confirmations confirmed
adb shell input keyevent 82
"$ADB_BIN" logcat -v time > "$OUT/logcat-stream.txt" 2>&1 &
adb install -r -g ut/CarLink-bilskjerm.apk
at --es show home; sleep 12
at --ez mousedemo true --es show home; at --es look CLASSIC --ei menustyle 1 --ei snap 1 --es show home; at --ef uiscale 1.15 --es show home; sleep 5

for m in ${VEIER:-1:1 0:1 1:0 0:0}; do      # siden fra Android som før : sikringen av
  bilstart
  t() { [ "$1" = 1 ] && echo true || echo false; }
  at --ez pageold $(t ${m%:*}) --ez netoff $(t ${m#*:}) --ez stick true --es show menu --es menupage JOYSTICK --es menusub Learning; sleep 2; walk Learning
  at --es show home; sleep 1; walk Home
  at --es show menu; sleep 2; walk Settings
  adb shell input tap 504 371; sleep 2; walk Screen
  adb shell input tap 740 623; sleep 2; walk Look
  [ "$m" = 1:1 ] && shot 36-plasser-uten-rettelsene 1
  adb shell input keyevent 4; sleep 2; walk Back
  at --es show home; sleep 2; at --es show drawer; walk Apps        # rett etter at All apps er åpnet
done
shot 36-plasser-med-rettelsene 1
[ -f tools/lab-musevei.sh ] && . tools/lab-musevei.sh

{ echo "CarLink – musas vei over sidene ($SIM)"; echo; bash tools/sjekk-plasser.sh "$OUT/logcat-stream.txt" "$OUT/SHOWROOM-FEIL-$SIM$TAG.txt"; } | tee "$OUT/RAPPORT-$SIM$TAG.txt"
tail -400 "$OUT/logcat-stream.txt" > "$OUT/LOGG-SISTE-$SIM$TAG.txt"
if grep -A3 "FATAL EXCEPTION" "$OUT/logcat-stream.txt" | grep -q carlink; then echo "KRASJ FUNNET" > "$OUT/KRASJ-$SIM$TAG.txt"; grep -A30 "FATAL EXCEPTION" "$OUT/logcat-stream.txt" | head -60; fi
exit 0

#!/usr/bin/env bash
# Bare på labgrenen: holder den nye markeringen på valgt rad (G, H, I), og hvilken del av den i 0dcc0d1 stopper 160-dpi-emulatoren (J, K, L)?
set -u
ADB_BIN="$(command -v adb)"; adb() { timeout 90 "$ADB_BIN" "$@"; }
OUT=sim; mkdir -p "$OUT"; R="$OUT/LAB-$SIM.txt"
L=no.carlink.launcher/no.carlink.ReceiverActivity
SONG=light; SCALE=1.0; CALL="1240 336"; NOTIF="900 324"; ROUNDS=10
[ "$LABV" = H ] && SONG=dark
[ "$LABV" = I ] && { SCALE=1.3; CALL="1280 430"; NOTIF="900 410"; }
say() { echo "$(date -u +%H:%M:%S.%3N) $*" | tee -a "$R"; }
alive() { [ "$(timeout 10 "$ADB_BIN" shell echo ja 2>/dev/null | tr -d '\r')" = ja ]; }
at() { adb shell am start -W -n "$L" --ez demo true --es phonedemo none --es lab "$LABV" "$@" > /dev/null; }
finish() { say "SVAR variant $LABV ($SONG, tekst $SCALE): $1"; exit 0; }
check() { # <navn>: bildet er tatt og emulatoren svarer, ellers er svaret gitt
  sleep 2
  if timeout 12 "$ADB_BIN" exec-out screencap -p > "$OUT/$SIM-$1.png" && [ -s "$OUT/$SIM-$1.png" ] && alive; then say "OK   $1"; return; fi
  for i in $(seq 1 24); do pgrep -f qemu-system > /dev/null || finish "STOPPET ved $1 (emulatorprosessen borte)"; sleep 5; done
  alive && finish "UKLART ved $1 (svarte ikke, men lever)"
  finish "STOPPET ved $1 (svarer ikke, prosessen står)"
}

adb shell settings put global window_animation_scale 0; adb shell settings put global transition_animation_scale 0
adb shell svc power stayon true; adb shell wm density "$DENS"
adb shell settings put global hide_error_dialogs 1; adb shell settings put secure immersive_mode_confirmations confirmed
adb shell input keyevent 82
"$ADB_BIN" logcat -v time > "$OUT/logcat.txt" 2>&1 &
adb install -r -g ut/CarLink-bilskjerm.apk
at --es show home; sleep 12
at --es look SHOWROOM --es show home; sleep 5
at --ef uiscale $SCALE --es show home; sleep 5
for r in $(seq 1 $ROUNDS); do
  at --es song $SONG --ez phonefull false --es show home; sleep 1
  at --es show calls; sleep 1
  at --es show messages;                      check "$r-kort"
  at --ez phonefull true --es show messages;  check "$r-hel"
done
at --ez phonefull false --es show home; sleep 1
at --es show calls; sleep 2; adb shell input tap $CALL;    check trykk-samtale
at --es show notifs; sleep 2; adb shell input tap $NOTIF;  check trykk-notifikasjon
! grep -q "FATAL EXCEPTION" "$OUT/logcat.txt" || finish "CARLINK KRASJET"
finish "gikk gjennom alle $ROUNDS rundene og trykkene"

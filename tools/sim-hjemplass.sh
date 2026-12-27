#!/usr/bin/env bash
# Plassen på hjemmeskjermen med stor tekst og stort fartsskilt, vinduene etter at tekststørrelsen er endret, det som vokser i Showroom, og hvor mye som
# tegnes i ro (PLAN 2.28 og 2.50). Egen jobb på Android 9, ved siden av de andre. Bildene: 38 = plass, 39 = vinduer og menysider, 40 = under musa.
# CarLink og musetjenesten starter slik bilen gjør det, og tommelen hviler på stikka: da har musa tastefokuset (som i sim-musevei.sh).
set -u
ADB_BIN="$(command -v adb)"
adb() { timeout 120 "$ADB_BIN" "$@"; }
OUT=sim; SIM="${SIM:-bil-hjemplass}"; TAG="${TAG:-}"; mkdir -p "$OUT"
P=no.carlink.launcher; L=$P/no.carlink.ReceiverActivity; MUS=$P/no.carlink.JoyMouseService
# «look» slår på CarLinks linjer i systemloggen, og er med hver gang: etter en omstart er de av igjen
T=SHOWROOM; X=1.0
at() { adb shell am start -W -n "$L" --ez demo true --es phonedemo none --es look "$T" --ei menustyle "${M:-0}" --ef uiscale "$X" "$@" > /dev/null; }
shot() { sleep "$2"; adb exec-out screencap -p > "$OUT/$SIM$TAG-$1.png"; echo "skjermbilde $SIM$TAG-$1"; }

adb shell settings put global window_animation_scale 0; adb shell settings put global transition_animation_scale 0
adb shell svc power stayon true; adb shell wm density "${DENS:-160}"
adb shell settings put global hide_error_dialogs 1; adb shell settings put secure immersive_mode_confirmations confirmed
adb shell input keyevent 82
"$ADB_BIN" logcat -v time > "$OUT/logcat-stream.txt" 2>&1 &
adb install -r -g ut/CarLink-bilskjerm.apk
at --es show home; sleep 12
at --ez mousedemo true --ei snap 1 --es show home
# Som ved bilstart: Android har stoppet CarLink, appen starter, og musetjenesten settes på igjen
adb shell am force-stop $P; adb shell settings delete secure enabled_accessibility_services > /dev/null; sleep 2
at --es show home; sleep 2
adb shell "settings put secure enabled_accessibility_services $MUS; settings put secure accessibility_enabled 1"; sleep 4
at --ez mousedemo true --ez stick true --es song dark --es show home; sleep 2

# 1. Plassen: største tekst med skiltet på hver plass, og eierens tekst (Large)
for T in SHOWROOM CLASSIC; do
  X=1.3; at --es show home; sleep 5
  for p in 1 2 3; do for z in 2 4 5; do
    s=home; [ "$p" = 2 ] && s=nav                  # der været står: pilboksen skal vike
    at --ei signpos $p --ei signsize $z --es show $s; shot 38-plass-$T-storst-skilt-$p-$z 2
  done; done
  X=1.15; at --ei signpos 3 --ei signsize 2 --es show home; shot 38-plass-$T-large-skilt-3 6
  at --ei signpos 2 --ei signsize 2 --es show nav; shot 38-plass-$T-large-skilt-2 2
done
at --ei signpos 0 --ei signsize 2 --es show home

# 2. Vinduene som musetjenesten har fra før, i den nye tekststørrelsen (tjenesten er ikke startet på nytt)
X=1.3; at --es show home; sleep 5
at --es phonedemo ring --es show home;    shot 39-storst-samtale 3
at --es show home; sleep 1
at --es phonedemo message --es show home; shot 39-storst-melding 3
sleep 7; at --ei doordemo 80 --es show home; shot 39-storst-dorer 3
at --ei doordemo 0 --es show home; sleep 1
at --ez phonewindow true --es show home;  shot 39-storst-telefonkort 4
adb shell input tap 20 700; sleep 1
# Lysstreken under innstillingene i den nye menyen i Classic
M=1; at --es show home; sleep 5
at --es show menu --es menupage SCREEN --es menusub Brightness; shot 39-storst-lysstyrke 3
at --es show menu --es menupage SCREEN --es menusub "'Car screen'"; shot 39-storst-bilskjermen 3
at --es show home; M=0

# 3. Det som vokser under musa i Showroom, og de frittstående ikonene i Classic. Mellom hvert: musa bort
X=1.0; T=SHOWROOM; at --es show home; sleep 5
for p in ikon:918:63 klokka:110:300 favoritt:530:282 play:180:630 sangen:480:630; do
  IFS=: read -r n x y <<< "$p"; at --ei dotx $x --ei doty $y --es show home; shot 40-vokser-$n 4
done
T=CLASSIC; at --ei icontype 1 --es show home; sleep 5
at --ei dotx 918 --ei doty 63 --es show home; shot 40-vokser-classic-ikon 4
at --ei icontype -1 --es show home; sleep 5

# 4. I ro (musikken på pause, tommelen av stikka): ingenting skal tegnes. Pekeren toner ut etter 10 s, og det skal være over før det telles
at --ez stick false --es show home
for T in CLASSIC SHOWROOM; do
  at --es song pause --ei dotx 960 --ei doty 400 --es show home; sleep 14; adb shell dumpsys gfxinfo $P reset > /dev/null
  sleep 10; adb shell dumpsys gfxinfo $P | grep -m1 "Total frames rendered" | grep -oE '[0-9]+' > "$OUT/ro-$T.txt"
done
# 5. Musikken spiller: til rapporten (emulatoren sier ikke noe om bilens fart)
at --es song dark --es show home; sleep 5; adb shell dumpsys gfxinfo $P reset > /dev/null; sleep 10
adb shell dumpsys gfxinfo $P | grep -m1 "Total frames rendered" > "$OUT/spiller-SHOWROOM.txt"
sleep 1

{ echo "CarLink – plassen på hjemmeskjermen ($SIM)"; echo
  bash tools/sjekk-hjemplass.sh "$OUT/logcat-stream.txt" "$OUT/SHOWROOM-FEIL-$SIM$TAG.txt" "$OUT/ro-CLASSIC.txt" "$OUT/ro-SHOWROOM.txt" "$OUT/$SIM$TAG"
  echo "Showroom på 10 s med musikk:$(cat "$OUT/spiller-SHOWROOM.txt")"; } | tee "$OUT/RAPPORT-$SIM$TAG.txt"
tail -400 "$OUT/logcat-stream.txt" > "$OUT/LOGG-SISTE-$SIM$TAG.txt"
if grep -A3 "FATAL EXCEPTION" "$OUT/logcat-stream.txt" | grep -q carlink; then echo "KRASJ FUNNET" > "$OUT/KRASJ-$SIM$TAG.txt"; grep -A30 "FATAL EXCEPTION" "$OUT/logcat-stream.txt" | head -60; fi
exit 0

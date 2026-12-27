#!/usr/bin/env bash
# Kalenderen (trykk på klokka, PLAN 2.52) og app-veksleren i «Classic, new menu» (2.53). Egen jobb på Android 9, ved siden av de andre.
# Avtalene og turnusen er oppdiktet og regnes fra i dag, gjennom de samme meldingene som fra telefonen (DemoFeeder.calendarDemo). Bildene: 41 = kalenderen,
# 42 = app-veksleren. CarLink og musetjenesten starter slik bilen gjør det, og tommelen hviler på stikka (som i sim-hjemplass.sh).
set -u
ADB_BIN="$(command -v adb)"
adb() { timeout 120 "$ADB_BIN" "$@"; }
OUT=sim; SIM="${SIM:-bil-kalender}"; TAG="${TAG:-}"; mkdir -p "$OUT"
P=no.carlink.launcher; L=$P/no.carlink.ReceiverActivity; MUS=$P/no.carlink.JoyMouseService
# «look» slår på CarLinks linjer i systemloggen, og er med hver gang: etter en omstart er de av igjen
T=CLASSIC; M=1; X=1.15
at() { adb shell am start -W -n "$L" --ez demo true --es phonedemo none --es look "$T" --ei menustyle "$M" --ef uiscale "$X" "$@" > /dev/null; }
cal() { at --es calendardemo "$1" --es show calendar; }
shot() { sleep "$2"; adb exec-out screencap -p > "$OUT/$SIM$TAG-$1.png"; echo "skjermbilde $SIM$TAG-$1"; }
back() { adb shell input keyevent 4; sleep 1; }

adb shell settings put global window_animation_scale 0; adb shell settings put global transition_animation_scale 0
adb shell svc power stayon true; adb shell wm density "${DENS:-160}"
adb shell settings put global hide_error_dialogs 1; adb shell settings put secure immersive_mode_confirmations confirmed
adb shell input keyevent 82
"$ADB_BIN" logcat -v time > "$OUT/logcat-stream.txt" 2>&1 &
adb install -r -g ut/CarLink-bilskjerm.apk
at --es show home; sleep 12
at --ez mousedemo true --ei snap 1 --es show home
# Som ved bilstart: Android har stoppet CarLink, appen starter, og musetjenesten settes på igjen
boot() {
  adb shell am force-stop $P; adb shell settings delete secure enabled_accessibility_services > /dev/null; sleep 2
  at --es show home; sleep 2
  adb shell "settings put secure enabled_accessibility_services $MUS; settings put secure accessibility_enabled 1"; sleep 4
  at --ez mousedemo true --ez stick true --es song dark --es show home; sleep 2
}
boot

# 1. Eierens oppsett (Classic, new menu, Large): trykk på klokka, før telefonen har sendt noe
adb shell input tap 110 300;       shot 41a-klokka-ikke-mottatt 3
back;                              shot 41b-tilbake 1
cal home;                          shot 41c-hjemme 3
adb shell input tap 1478 378;      shot 41d-valgt-dag 1
adb shell input tap 1507 62;       shot 41e-neste-maaned 1
adb shell input tap 1800 62;       shot 41f-i-dag 1
# Musa på en dag: den vokser. Så en samtale mens kalenderen er åpen
at --ei dotx 1478 --ei doty 474 --es show calendar; shot 41g-under-musa 4
adb shell am start -W -n "$L" --ez demo true --es look "$T" --ei menustyle "$M" --ef uiscale "$X" --es phonedemo ring > /dev/null; shot 41h-samtale-over 3
adb shell am start -W -n "$L" --ez demo true --es look "$T" --ei menustyle "$M" --ef uiscale "$X" --es phonedemo none > /dev/null; shot 41i-etter-samtale 2
# Hjem lukker
adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.HOME -n "$L" > /dev/null; shot 41j-hjem 2
for w in work out noshift long noaccess offline; do cal $w; shot 41k-$w 2; done
# 2. Bilen startes på nytt uten telefonen: turnusen huskes, avtalene ikke
cal home; sleep 1; boot
cal offline;                       shot 41l-husket-etter-omstart 3
# 3. De andre utseendene og største og minste tekst
X=1.3; cal home; sleep 5; cal home; shot 41m-storst 2
cal long;                          shot 41n-storst-mange 2
cal offline;                       shot 41o-storst-uten-telefon 2
X=0.85; cal home; sleep 5; cal home; shot 41p-minst 2
X=1.0; T=SHOWROOM; M=0; cal home; sleep 5; cal home; shot 41q-showroom 2
T=CLASSIC; cal home; sleep 5; cal home; shot 41r-original-classic 2
# 4. App-veksleren (uten root viser emulatoren ingen apper, bare flaten og målingene)
at --es show recents;              shot 42a-original 3
M=1; at --es show home; sleep 5
at --es show recents;              shot 42b-ny-meny 3
T=SHOWROOM; M=0; at --es show home; sleep 5
at --es show recents;              shot 42c-showroom 3
# 5. I ro med kalenderen åpen (tommelen av stikka, pekeren er borte etter 10 s): ingenting skal tegnes
T=CLASSIC; M=1; at --es show home; sleep 5
at --ez stick false --es show home; cal home
at --ei dotx 640 --ei doty 710 --es song pause --es show calendar; sleep 14; adb shell dumpsys gfxinfo $P reset > /dev/null
sleep 10; adb shell dumpsys gfxinfo $P | grep -m1 "Total frames rendered" | grep -oE '[0-9]+' > "$OUT/ro-kalender.txt"
sleep 1

{ echo "CarLink – kalenderen ($SIM)"; echo
  bash tools/sjekk-kalender.sh "$OUT/logcat-stream.txt" "$OUT/SHOWROOM-FEIL-$SIM$TAG.txt" "$OUT/ro-kalender.txt" "$OUT/$SIM$TAG"; } | tee "$OUT/RAPPORT-$SIM$TAG.txt"
tail -400 "$OUT/logcat-stream.txt" > "$OUT/LOGG-SISTE-$SIM$TAG.txt"
if grep -A3 "FATAL EXCEPTION" "$OUT/logcat-stream.txt" | grep -q carlink; then echo "KRASJ FUNNET" > "$OUT/KRASJ-$SIM$TAG.txt"; grep -A30 "FATAL EXCEPTION" "$OUT/logcat-stream.txt" | head -60; fi
exit 0

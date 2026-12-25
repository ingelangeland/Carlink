#!/usr/bin/env bash
# Bare på labgrenen: hvorfor dør 160-dpi-emulatoren når meldinger vises i full skjerm? Tre runder av de samme fire stegene som i den fulle kjøringen.
set -u
ADB_BIN="$(command -v adb)"; adb() { timeout 90 "$ADB_BIN" "$@"; }
OUT=sim; mkdir -p "$OUT"; R="$OUT/LAB-$SIM.txt"
L=no.carlink.launcher/no.carlink.ReceiverActivity
LOOK=SHOWROOM; SONG=light
[ "$LABV" = A ] && LOOK=CLASSIC
[ "$LABV" = F ] && SONG=dark
say() { echo "$(date -u +%H:%M:%S.%3N) $*" | tee -a "$R"; }
alive() { [ "$(timeout 10 "$ADB_BIN" shell echo ja 2>/dev/null | tr -d '\r')" = ja ]; }
at() { adb shell am start -W -n "$L" --ez demo true --es phonedemo none --es lab "$LABV" "$@" > /dev/null; }
# Emulatoren svarer ikke: hva holder den på med? Trådene først (den kan forsvinne når som helst), så krasjrapporten
look() {
  local p; p=$(pgrep -f qemu-system | head -1)
  say "emulatorprosess: ${p:-borte}"
  if [ -n "$p" ]; then
    top -H -b -n 1 -p "$p" 2>/dev/null | head -25 > "$OUT/traader-$1.txt"
    sudo -n timeout 40 gdb -p "$p" -batch -ex "thread apply all bt 25" > "$OUT/stakk-$1.txt" 2>&1
    say "stakk tatt: $(wc -l < "$OUT/stakk-$1.txt") linjer"
  fi
}
step() { # <navn> <valg til at …>
  local n=$1; shift
  at "$@"; sleep 2
  if timeout 12 "$ADB_BIN" exec-out screencap -p > "$OUT/$SIM-$n.png" && [ -s "$OUT/$SIM-$n.png" ] && alive; then say "OK   $n"; return 0; fi
  say "STOPP $n"; look "$n"
  for i in $(seq 1 12); do pgrep -f qemu-system > /dev/null || { say "prosessen borte"; break; }; alive && { say "svarer igjen"; break; }; sleep 5; done
  return 1
}
finish() {
  mkdir -p "$OUT/krasj"; cp -r /tmp/android-runner/emu-crash* "$OUT/krasj/" 2>/dev/null; sudo -n dmesg 2>/dev/null | tail -30 > "$OUT/dmesg.txt"; free -m >> "$R"
  say "SVAR variant $LABV ($LOOK, $SONG): $1"
}

which gdb > /dev/null || sudo -n apt-get install -y gdb > /dev/null 2>&1
say "gdb: $(command -v gdb || echo mangler)"
adb shell settings put global window_animation_scale 0; adb shell settings put global transition_animation_scale 0
adb shell svc power stayon true; adb shell wm density "$DENS"
adb shell settings put global hide_error_dialogs 1; adb shell settings put secure immersive_mode_confirmations confirmed
adb shell input keyevent 82
"$ADB_BIN" logcat -v time > "$OUT/logcat.txt" 2>&1 &
adb install -r -g ut/CarLink-bilskjerm.apk
at --es show home; sleep 12
at --es look $LOOK --es show home; sleep 5
for r in 1 2 3; do
  at --es song $SONG --ez phonefull false --es show home; sleep 3
  step "$r-telefon" --es show calls                          || { finish "stoppet i runde $r, telefon som kort"; exit 0; }
  step "$r-telefon-hel" --ez phonefull true --es show calls  || { finish "stoppet i runde $r, telefon i full skjerm"; exit 0; }
  step "$r-kontakter-hel" --es show contacts --es t9 527     || { finish "stoppet i runde $r, kontakter i full skjerm"; exit 0; }
  step "$r-meldinger-hel" --es show messages                 || { finish "stoppet i runde $r, MELDINGER i full skjerm"; exit 0; }
done
finish "gikk gjennom alle tre rundene"

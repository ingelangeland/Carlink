#!/usr/bin/env bash
# Avspillingstesten: er reaksjonene på bilens knapper, rattet og dørene som i fasiten? Kan kjøres på PC-en mot en lagret logg:
#   sjekk-avspilling.sh <avspilling.txt> <fasit> <hendelser ut> <avvik ut>
# Svar: 0 = som fasiten · 1 = reaksjonene er feil · 2 = reaksjonene er andre, men starttilstanden før steg 6 ble aldri nådd (feil i testen)
LOG="$1"; FASIT="$2"; EVENTS="$3"; DIFF="$4"
# I rekkefølge og uten tider
grep -E 'CarLinkApp: .*(Menu button:|Home button:|wheel button|hang-up button|doors:|Home closed:|car key:)' "$LOG" | grep -v 'start guard' |
  sed -E 's/^.*CarLinkApp: //; s/ \(held [0-9]+ ms, hold signal (yes|no)\)//; s/ · showing .*$//' |
  # Emulatorens egne apper (klokke, filer …) er tilfeldig fremme – bare om det er CarLink eller en annen app teller
  sed -E 's/ in (com\.[a-z0-9_.]+|android\.[a-z0-9_.]+) \(not the home screen\)/ in another app (not the home screen)/' |
  # Unntaket for to raske Meny-trykk er borte (23. desember 2026): begge er nå alltid «Tilbake» (ButtonRules.backAgain)
  cat > "$EVENTS"
# Linja fra replay.sh (start_state) skal stå mellom steg 6 og det første Meny-trykket etter det
state=$(awk '/CarLinkReplay.*step 6-8/{p=1; next} p && /CarLinkApp.*Menu button:/{exit} p && /CarLinkReplay.*start state/' "$LOG" | tail -1 | tr -d '\r' | sed 's/^.*start state/start state/')
first=$(awk '/CarLinkReplay.*step 6-8/{p=1; next} p && /CarLinkApp.*Menu button:/' "$LOG" | head -1 | tr -d '\r' | sed 's/^.*CarLinkApp: //')
case "$state" in "start state ok"*) good=1;; *) good=0;; esac
[ "$good" = 1 ] && echo "  OK   starttilstanden før steg 6 er nådd ($state)" || echo "  OBS  starttilstanden før steg 6 er ikke nådd før første Meny-trykk (${state:-ingen linje om den i loggen})"
diff -u --strip-trailing-cr "$FASIT" "$EVENTS" > "$DIFF" && exit 0
[ "$good" = 1 ] && exit 1
echo "  ...  starttilstanden var feil: ventet en annen app foran delt skjerm i CarLink. Første Meny-trykk: ${first:-ikke sett}"
exit 2

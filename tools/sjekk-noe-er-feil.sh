#!/usr/bin/env bash
# Simuleringen: «Noe er feil» (PLAN 2.13).
#   sjekk-noe-er-feil.sh avspilling <logg> <feilfil>   to-raske-legg-paa.txt spilt av gjennom rattknappens egen vei
#   sjekk-noe-er-feil.sh valg <systemlogg> <feilfil>   fartsskiltet valgt i vinduet, og så musikk uten valg
# Feilfila lages bare når noe er galt, og gjør da bygget rødt.
MODE="$1"; LOG="$2"; BAD="$3"; ok=1
L=$(grep 'CarLinkApp' "$LOG" 2>/dev/null)
M=$(echo "$L" | grep -E 'mark: ')
count() { echo "$1" | grep -cE "$2"; }
want() { if [ "$1" = "$2" ]; then echo "  OK   $3: $1"; else echo "  FEIL $3: $1 (ventet $2)"; ok=0; fi; }
echo "«Noe er feil» ($MODE):"
if [ "$MODE" = avspilling ]; then
  # Fire par utenom samtale, ett av dem for tregt. Paret under samtalen skal ikke gjøre noe; paret rett etter
  # den åpner og lukker telefonmenyen som før, uten vindu. Et raskt par ellers skal aldri vise telefonmenyen (HangUpMenu):
  # 2 + 2 enkle trykk og 2 rett etter samtalen = 6 (9 før 25. desember, da første trykk i hvert av de tre parene åpnet den)
  want "$(count "$L" 'hang-up pair: [0-9]+ ms')" 4 "par skrevet i loggen"
  want "$(count "$M" 'something is wrong at')" 3 "vinduet åpnet"
  want "$(count "$M" 'not chosen \(closed: Back\)')" 1 "lukket med Meny"
  want "$(count "$M" 'not chosen \(closed: door\)')" 1 "lukket av en dør"
  want "$(count "$M" 'not chosen \(closed by itself\)')" 1 "lukket av seg selv"
  want "$(count "$L" 'hang-up button, no call')" 6 "telefonmenyen åpnet eller lukket, og aldri av et raskt par"
else
  want "$(count "$M" 'something is wrong at')" 2 "vinduet åpnet"
  want "$(count "$M" ' speed → .* \(chosen after .*position [0-9.-]+, [0-9.-]+')" 1 "fartsskiltet valgt, med sted"
  want "$(count "$M" ' music → not chosen \(closed by itself\)')" 1 "musikk uten valg"
  want "$(echo "$M" | grep -v ' speed → ' | grep -cE 'position -?[0-9]+\.[0-9]+, ')" 0 "sted i andre linjer"
fi
# Emulatoren har ikke root, så lesingen av systemloggen etter trykket (MarkReader) får ikke startet su
noroot='root command: IOException: Cannot run program "su"'
want "$(count "$(echo "$L" | grep -vF "$noroot")" 'caught WARN')" 0 "feil fanget"
echo "$L" | grep -E 'mark: |hang-up' | sed -E 's/^.*CarLinkApp(\([ 0-9]*\))?: /    | /; s/position -?[0-9.]+, -?[0-9.]+/position (…)/' | head -40
[ "$ok" = 1 ] || echo "NOE ER FEIL FEILET" > "$BAD"
exit 0

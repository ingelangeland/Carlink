#!/usr/bin/env bash
# Simuleringen: kalenderen (tools/sim-kalender.sh).
#   sjekk-kalender.sh <systemlogg> <feilfil> <bilder tegnet i ro> <begynnelsen på bildenes navn>
# Feilfila lages bare når noe er galt, og gjør da bygget rødt. Hvordan det ser ut, sees på bildene.
LOG="$1"; BAD="$2"; ok=1
L=$(grep -a 'CarLinkApp' "$LOG" 2>/dev/null)
count() { echo "$L" | grep -cE "$1"; }
least() { local n; n=$(count "$1"); if [ "$n" -ge "$2" ]; then echo "  OK   $3: $n"; else echo "  FEIL $3: $n (ventet minst $2)"; ok=0; fi; }
echo "Kalenderen:"
n=0; for f in "$4"-*.png; do [ -s "$f" ] && n=$((n + 1)); done
if [ "$n" -ge 26 ]; then echo "  OK   bilder tatt: $n"; else echo "  FEIL bilder tatt: $n (ventet 26)"; ok=0; fi
# Det første etter bilstart er trykket på klokka
least 'ui: calendar opened' 8 "kalenderen åpnet"
least 'ui: calendar closed' 6 "kalenderen lukket"
# Trykket på klokka og Tilbake kommer før den første meldingen fra telefonen
n=$(echo "$L" | awk '/calendar: .* from the phone/{exit} /ui: calendar opened/{o=1} o&&/ui: calendar closed/{n++;o=0} END{print n+0}')
if [ "$n" -ge 1 ]; then echo "  OK   trykk på klokka åpnet, og Tilbake lukket: $n"; else echo "  FEIL trykk på klokka åpnet ikke, eller Tilbake lukket ikke"; ok=0; fi
least 'calendar: 11 appointments from the phone' 1 "avtalene mottatt"
least 'calendar: the phone may not read its calendar' 1 "uten tilgang"
least 'calendar: rotation received' 1 "turnusen mottatt"
least 'calendar: the rotation is not set on the phone' 1 "turnusen ikke satt"
least 'ui: under the mouse: Spot' 1 "dagen under musa vokste"
least 'ui: call window shown' 1 "samtalen kom over kalenderen"
least 'look: Classic, new menu' 1 "Classic, new menu i bruk"
least 'look: Showroom' 1 "Showroom i bruk"
# Det som står i kalenderen, skal aldri i loggen
n=$(count 'Dentist|Storgata|Main street|Football practice|birthday|Haircut|heat pump'); if [ "$n" = 0 ]; then echo "  OK   avtaletekst i loggen: 0"; else echo "  FEIL avtaletekst i loggen: $n"; ok=0; fi
# Emulatoren har ikke root for appen, slik skjermen i bilen har: den ene linja er ventet (som i replay.sh)
noroot='root command: IOException: Cannot run program "su"'
n=$(echo "$L" | grep -vF "$noroot" | grep -c 'caught WARN'); if [ "$n" = 0 ]; then echo "  OK   feil fanget: 0"; else echo "  FEIL feil fanget: $n"; ok=0; fi
n=$(cat "$3" 2>/dev/null)
if [ -z "$n" ]; then echo "  FEIL bilder tegnet i ro: ikke målt"; ok=0
elif [ "$n" -le 10 ]; then echo "  OK   bilder tegnet i ro på 10 s med kalenderen åpen: $n"; else echo "  FEIL bilder tegnet i ro på 10 s med kalenderen åpen: $n (høyst 10)"; ok=0; fi
echo "  Bygd og åpnet på (ms): $(echo "$L" | grep -oE 'calendar opened \([0-9]+' | grep -oE '[0-9]+' | tr '\n' ' ')"
echo "$L" | grep -E 'look: |ui: calendar|calendar: |ui: under the mouse|caught WARN' | sed -E 's/^.*CarLinkApp(\([ 0-9]*\))?: /    | /' | tail -60
[ "$ok" = 1 ] || echo "KALENDEREN FEILET" > "$BAD"
exit 0

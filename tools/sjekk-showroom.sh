#!/usr/bin/env bash
# Simuleringen: utseendet «Showroom» (tools/sim-showroom.sh).
#   sjekk-showroom.sh <systemlogg> <feilfil> <bilder tegnet i ro, Classic> <det samme, Showroom>
# Feilfila lages bare når noe er galt, og gjør da bygget rødt.
LOG="$1"; BAD="$2"; ok=1
RC=$(cat "$3" 2>/dev/null); RS=$(cat "$4" 2>/dev/null)
# Bare det som er skrevet etter at Showroom ble valgt første gang
L=$(grep -a 'CarLinkApp' "$LOG" 2>/dev/null | sed -n '/look: Showroom/,$p')
count() { echo "$L" | grep -cE "$1"; }
least() { local n; n=$(count "$1"); if [ "$n" -ge "$2" ]; then echo "  OK   $3: $n"; else echo "  FEIL $3: $n (ventet minst $2)"; ok=0; fi; }
echo "Utseendet «Showroom»:"
least 'look: Showroom' 1 "Showroom tatt i bruk"
least 'look: Classic' 1 "byttet tilbake til Classic"
least 'menu glide Settings → Joystick:' 1 "ned til Joystick"
least 'menu glide Joystick → Joystick · Pointer:' 1 "videre til Pointer"
least 'menu glide Joystick · Pointer → Joystick \(back\):' 1 "tilbake til Joystick"
least 'menu glide Joystick → Settings \(back\):' 1 "tilbake til kategoriene"
least 'menu glide Joystick → Joystick · Learning:' 1 "to raske trykk åpnet Learning"
# Valgene i menyen, valgt med ett trykk på raden og ett i vinduet
least 'ui: Light up the button: High' 1 "lyset på knappene valgt på slideren"
least 'ui: back → the choice closed' 1 "Tilbake lukket valgvinduet"
least 'ui: Size of text and buttons: Large' 1 "tekststørrelsen valgt på slideren"
least 'ui: Look: Classic' 1 "utseendet byttet med ett trykk på raden"
n=$(count 'ui: Sound over buttons'); if [ "$n" = 0 ]; then echo "  OK   Tilbake endret ingenting"; else echo "  FEIL Tilbake endret lyden: $n"; ok=0; fi
n=$(count 'caught WARN'); if [ "$n" = 0 ]; then echo "  OK   feil fanget: 0"; else echo "  FEIL feil fanget: $n"; ok=0; fi
# I ro skal Showroom ikke tegne mer enn Classic (noen få bilder av tilfeldige grunner er lov: 1 i sekundet)
if [ -z "$RC" ] || [ -z "$RS" ]; then echo "  FEIL bilder tegnet i ro: ikke målt"; ok=0
elif [ "$RS" -le $((RC + 10)) ]; then echo "  OK   bilder tegnet i ro på 10 s: $RS (Classic $RC)"; else echo "  FEIL bilder tegnet i ro på 10 s: $RS (Classic $RC)"; ok=0; fi
echo "$L" | grep -E 'look: |menu glide|ui: |caught WARN' | sed -E 's/^.*CarLinkApp(\([ 0-9]*\))?: /    | /' | head -60
[ "$ok" = 1 ] || echo "SHOWROOM FEILET" > "$BAD"
exit 0

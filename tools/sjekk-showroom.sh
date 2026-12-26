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
least 'menu glide Joystick · Pointer → Joystick · Learning:' 1 "et annet navn i linjen øverst"
# Valgene i menyen: ett trykk på raden, ett på valget
least 'menu glide Joystick · Pointer → Joystick · Pointer · Snap to buttons:' 1 "ned til valgene"
least 'menu glide Joystick · Pointer · Snap to buttons → Joystick · Pointer \(back\):' 1 "tilbake av seg selv etter et valg"
least 'ui: Snap to buttons: Strong' 1 "valgt på slideren"
least 'ui: back → the choice closed' 1 "Tilbake fra valgene"
least 'ui: Text and button size: Large' 1 "tekststørrelsen valgt på slideren"
least 'ui: Theme: Classic' 1 "utseendet valgt i lista"
least 'ui: under the mouse: Snap to buttons' 1 "raden under musa lyser"
# Musa sto i ro mens siden ble byttet: det som da er under den, skal lyse (bil-økt 3). Glide-linja skrives først når bildene er talt opp, og kan
# komme både før og etter; begge må komme etter Tilbake, og før noe annet åpnes
n=$(echo "$L" | awk '/ui: back → settings Joystick/{s=1;l=g=0;next} /menu glide Joystick · Pointer → Joystick \(back\)/{g=1} /ui: under the mouse: Learning/{l=1} s&&l&&g{n++;s=0} /menu glide/&&!/menu glide Joystick · Pointer → Joystick \(back\)/{s=0} /ui: home/{s=0} END{print n+0}')
if [ "$n" -ge 1 ]; then echo "  OK   lyser under musa etter Tilbake: $n"; else echo "  FEIL lyser under musa etter Tilbake: $n"; ok=0; fi
# Samtalen må ha kommet mens valgene var åpne, og valgene må stå der etterpå, så Tilbake lukker dem
n=$(echo "$L" | awk '/menu glide .* → Joystick · Pointer · Snap to buttons:/{s=1;next} /menu glide|ui: home\r?$/{s=0} s==1&&/ui: call window shown/{s=2;next} s==2&&/ui: call window gone/{s=3;next} /ui: back → the choice closed/{if(s==3)n++;s=0} END{print n+0}')
if [ "$n" -ge 1 ]; then echo "  OK   samtale med valgene åpne: $n"; else echo "  FEIL samtale med valgene åpne: $n (vinduet kom ikke, eller valgene ble borte)"; ok=0; fi
n=$(count 'ui: Button sound'); if [ "$n" = 0 ]; then echo "  OK   Tilbake endret ingenting"; else echo "  FEIL Tilbake endret lyden: $n"; ok=0; fi
n=$(count 'caught WARN'); if [ "$n" = 0 ]; then echo "  OK   feil fanget: 0"; else echo "  FEIL feil fanget: $n"; ok=0; fi
# I ro skal Showroom ikke tegne mer enn Classic (noen få bilder av tilfeldige grunner er lov: 1 i sekundet)
if [ -z "$RC" ] || [ -z "$RS" ]; then echo "  FEIL bilder tegnet i ro: ikke målt"; ok=0
elif [ "$RS" -le $((RC + 10)) ]; then echo "  OK   bilder tegnet i ro på 10 s: $RS (Classic $RC)"; else echo "  FEIL bilder tegnet i ro på 10 s: $RS (Classic $RC)"; ok=0; fi
echo "$L" | grep -E 'look: |menu glide|ui: |caught WARN' | sed -E 's/^.*CarLinkApp(\([ 0-9]*\))?: /    | /' | head -120
[ "$ok" = 1 ] || echo "SHOWROOM FEILET" > "$BAD"
exit 0

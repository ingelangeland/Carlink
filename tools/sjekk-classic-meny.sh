#!/usr/bin/env bash
# Simuleringen: den nye menyen i Classic (tools/sim-showroom.sh, bildene 34).
#   sjekk-classic-meny.sh <systemlogg> <feilfil> <bilder tegnet i ro, original meny> <det samme, ny meny>
# Er noe galt, føres det til i feilfila (den samme som for Showroom), og bygget blir rødt.
LOG="$1"; BAD="$2"; ok=1
RC=$(cat "$3" 2>/dev/null); RN=$(cat "$4" 2>/dev/null)
# Bare det som er skrevet etter at den nye menyen ble valgt
L=$(grep -a 'CarLinkApp' "$LOG" 2>/dev/null | tr -d '\r' | sed -n '/look: Classic, new menu/,$p')
count() { echo "$L" | grep -cE "$1"; }
least() { local n; n=$(count "$1"); if [ "$n" -ge "$2" ]; then echo "  OK   $3: $n"; else echo "  FEIL $3: $n (ventet minst $2)"; ok=0; fi; }
none() { local n; n=$(count "$1"); if [ "$n" = 0 ]; then echo "  OK   $2: 0"; else echo "  FEIL $2: $n"; ok=0; fi; }
echo "Den nye menyen i Classic:"
least 'look: Classic, new menu' 1 "tatt i bruk"
least 'menu glide Settings → Joystick:' 1 "til Joystick"
least 'menu glide Joystick → Joystick · Pointer:' 1 "videre til Pointer"
least 'menu glide Joystick · Pointer → Joystick \(back\):' 1 "tilbake til Joystick"
least 'menu glide Joystick → Settings \(back\):' 1 "tilbake til kategoriene"
least 'menu glide Joystick → Joystick · Learning:' 1 "to raske trykk åpnet Learning"
least 'menu glide Joystick · Pointer → Joystick · Pointer · Button highlight:' 1 "til valgene"
least 'ui: Button highlight: Low' 1 "lyset på knappene valgt på slideren"
least 'menu glide Joystick · Pointer · Button highlight → Joystick · Pointer · Button sound:' 1 "rett til en annen innstilling"
least 'ui: back → the choice closed' 1 "Tilbake fra valgene"
least 'ui: Menu style: Original' 1 "tilbake til den originale med ett trykk"
least 'look: Classic$' 1 "den originale er i bruk igjen"
# Samtalen må ha kommet mens valgene var åpne, og valgene må stå der etterpå, så Tilbake lukker dem
n=$(echo "$L" | awk '/menu glide .* → Joystick · Pointer · Button highlight:/{s=1;next} /menu glide|ui: home\r?$/{s=0} s==1&&/ui: call window shown/{s=2;next} s==2&&/ui: call window gone/{s=3;next} /ui: back → the choice closed/{if(s==3)n++;s=0} END{print n+0}')
if [ "$n" -ge 1 ]; then echo "  OK   samtale med valgene åpne: $n"; else echo "  FEIL samtale med valgene åpne: $n (vinduet kom ikke, eller valgene ble borte)"; ok=0; fi
none 'ui: Button sound' "Tilbake endret ingenting"
none 'caught WARN' "feil fanget"
if [ -z "$RC" ] || [ -z "$RN" ]; then echo "  FEIL bilder tegnet i ro: ikke målt"; ok=0
elif [ "$RN" -le $((RC + 10)) ]; then echo "  OK   bilder tegnet i ro på 10 s: $RN (original meny $RC)"; else echo "  FEIL bilder tegnet i ro på 10 s: $RN (original meny $RC)"; ok=0; fi
echo "$L" | grep -E 'look: |menu glide|ui: |caught WARN' | sed -E 's/^.*CarLinkApp(\([ 0-9]*\))?: /    | /' | head -60
[ "$ok" = 1 ] || echo "CLASSIC-MENYEN FEILET" >> "$BAD"
exit 0

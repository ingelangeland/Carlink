#!/usr/bin/env bash
# Simuleringen: utseendet «Showroom» (tools/sim-showroom.sh).
#   sjekk-showroom.sh <systemlogg> <feilfil>
# Feilfila lages bare når noe er galt, og gjør da bygget rødt.
LOG="$1"; BAD="$2"; ok=1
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
# Hver gang hjemmeskjermen er bygget på nytt (utseende eller tekststørrelse), skal lydbølgen gå igjen
still=$(echo "$L" | awk '/look: (Classic|Showroom)/{if(n&&!w)s++; n++; w=0} /sound wave runs/{w=1} END{if(n&&!w)s++; print n+0, s+0}')
if [ "${still#* }" = 0 ] && [ "${still% *}" -gt 0 ]; then echo "  OK   lydbølgen går etter alle ${still% *} ombyggingene"; else echo "  FEIL lydbølgen sto stille etter ${still#* } av ${still% *} ombygginger"; ok=0; fi
n=$(count 'caught WARN'); if [ "$n" = 0 ]; then echo "  OK   feil fanget: 0"; else echo "  FEIL feil fanget: $n"; ok=0; fi
echo "$L" | grep -E 'look: |menu glide|sound wave|caught WARN' | sed -E 's/^.*CarLinkApp(\([ 0-9]*\))?: /    | /' | head -40
[ "$ok" = 1 ] || echo "SHOWROOM FEILET" > "$BAD"
exit 0

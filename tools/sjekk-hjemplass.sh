#!/usr/bin/env bash
# Simuleringen: plassen på hjemmeskjermen (tools/sim-hjemplass.sh).
#   sjekk-hjemplass.sh <systemlogg> <feilfil> <bilder tegnet i ro, Classic> <det samme, Showroom> <begynnelsen på bildenes navn>
# Feilfila lages bare når noe er galt, og gjør da bygget rødt. Om noe dekker noe annet, sees på bildene.
LOG="$1"; BAD="$2"; ok=1
L=$(grep -a 'CarLinkApp' "$LOG" 2>/dev/null)
least() { local n; n=$(echo "$L" | grep -cE "$1"); if [ "$n" -ge "$2" ]; then echo "  OK   $3: $n"; else echo "  FEIL $3: $n (ventet minst $2)"; ok=0; fi; }
echo "Plassen på hjemmeskjermen:"
n=0; for f in "$5"-*.png; do [ -s "$f" ] && n=$((n + 1)); done
if [ "$n" -ge 34 ]; then echo "  OK   bilder tatt: $n"; else echo "  FEIL bilder tatt: $n (ventet 34)"; ok=0; fi
least 'look: Showroom' 1 "Showroom i bruk"
least 'look: Classic' 1 "Classic i bruk"
least 'ui: call window shown' 1 "samtalevinduet kom"
for v in HomeIcon StillRow HomeFavourite HomeBall StillTap; do least "ui: under the mouse: $v" 1 "vokste under musa ($v)"; done
# Emulatoren har ikke root for appen, slik skjermen i bilen har: den ene linja er ventet (som i replay.sh)
noroot='root command: IOException: Cannot run program "su"'
n=$(echo "$L" | grep -vF "$noroot" | grep -c 'caught WARN'); if [ "$n" = 0 ]; then echo "  OK   feil fanget: 0"; else echo "  FEIL feil fanget: $n"; ok=0; fi
for p in "Classic:$3" "Showroom:$4"; do
  n=$(cat "${p#*:}" 2>/dev/null)
  if [ -z "$n" ]; then echo "  FEIL bilder tegnet i ro, ${p%%:*}: ikke målt"; ok=0
  elif [ "$n" -le 10 ]; then echo "  OK   bilder tegnet i ro på 10 s, ${p%%:*}: $n"; else echo "  FEIL bilder tegnet i ro på 10 s, ${p%%:*}: $n (høyst 10)"; ok=0; fi
done
echo "$L" | grep -E 'look: |ui: under the mouse|caught WARN' | sed -E 's/^.*CarLinkApp(\([ 0-9]*\))?: /    | /' | tail -40
[ "$ok" = 1 ] || echo "HJEMPLASS FEILET" > "$BAD"
exit 0

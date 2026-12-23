#!/usr/bin/env bash
# Simuleringen: kom meldingskortet, nøyaktig ett, med én annen melding telt (den gamle teller ikke), og uten innhold i loggen?
#   sjekk-meldingskort.sh <systemlogg> <feilfil>     Feilfila lages bare når noe er galt, og gjør da bygget rødt.
LOG="$1"; BAD="$2"; ok=1
echo "Meldingskort (skal være ett, med «1 more»):"
L=$(grep 'CarLinkApp' "$LOG" 2>/dev/null)
echo "$L" | grep -E 'message card|message received' | sed 's/^.*phone: /  /'
all=$(echo "$L" | grep -c 'message card shown'); right=$(echo "$L" | grep -c 'message card shown (SMS, 1 more)')
if [ "$all" = 1 ] && [ "$right" = 1 ]; then echo "  OK   kortet kom én gang, med riktig antall"; else echo "  FEIL ventet ett kort med «1 more», fikk $all kort ($right riktige)"; ok=0; fi
if echo "$L" | grep -qE 'Er du framme snart|Kari Nordmann|900 00 000'; then echo "  FEIL navn, nummer eller innhold står i loggen"; ok=0; else echo "  OK   navn, nummer og innhold står ikke i loggen"; fi
[ "$ok" = 1 ] || echo "MELDINGSKORTET FEILET" > "$BAD"
exit 0

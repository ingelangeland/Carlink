#!/usr/bin/env bash
# Simuleringen: hver gang hjemmeskjermen er bygget på nytt i Showroom-stegene (utseende eller tekststørrelse), skal lydbølgen gå igjen.
#   sjekk-lydbolge.sh <CarLinks egen logg> <fra> <til> <ombygginger> <systemlogg> <linjene, tas vare på> <feilfil>
# <fra> og <til> er «MM-dd HH:mm:ss» på emulatorens klokke. Dommen felles på CarLinks egen logg; systemloggen kan miste linjer, og telles
# bare til opplysning. Mangler loggen eller er den tom, er det en feil.
OWN="$1"; FROM="$2"; TO="$3"; WANT="$4"; SYS="$5"; KEEP="$6"; BAD="$7"; ok=1
LINES='look: look: (Classic|Showroom)|ui: sound wave runs'
# «ombygginger, uten bølge etterpå, tider»
judge() { awk '/look: look: /{if(n&&!w){s++;t=t" "at} n++; w=0; at=$2} /sound wave runs/{w=1} END{if(n&&!w){s++;t=t" "at} print n+0, s+0, t}'; }
grep -aE "$LINES" "$OWN" 2>/dev/null | tr -d '\r' | awk -v a="$FROM" -v b="$TO" 'a!="" && b!="" && substr($0,1,14)>=a && substr($0,1,14)<=b' | sed -n '/look: Showroom/,$p' > "$KEEP"
read -r n s t < <(judge < "$KEEP")
echo "Lydbølgen etter hver ombygging ($FROM til $TO):"
if [ ! -s "$KEEP" ]; then echo "  FEIL CarLinks egen logg mangler eller er tom"; ok=0
elif [ "$n" != "$WANT" ]; then echo "  FEIL $n ombygginger i CarLinks egen logg (ventet $WANT)"; ok=0; fi
if [ "$s" != 0 ]; then echo "  FEIL ingen lydbølge etter $s av $n ombygginger, bygget kl.: $t"; ok=0
elif [ "$ok" = 1 ]; then echo "  OK   lydbølgen går etter alle $n ombyggingene"; fi
own=$(grep -c 'sound wave runs' "$KEEP")
sys=$(grep -a CarLinkApp "$SYS" 2>/dev/null | sed -n '/look: Showroom/,$p' | grep -c 'sound wave runs')
echo "       «sound wave runs»: $own i egen logg, $sys i systemloggen (bare til opplysning)"
sed 's/^/    | /' "$KEEP"
[ "$ok" = 1 ] || echo "LYDBØLGEN FEILET" >> "$BAD"
exit 0

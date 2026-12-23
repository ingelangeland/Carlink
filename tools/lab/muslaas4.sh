#!/system/bin/sh
# LABORATORIUM 4 (bare emulator): hvor ofte låses den når appen stoppes like etter at Android begynte å koble til musa – uten installasjon?
# (lab 2 hadde feil i tellingen, og «to stopp på rad» prøvde ikke det den skulle: appen startet ikke av seg selv i emulatoren.)
. /data/local/tmp/felles.sh
omstart() { stop; sleep 2; start; j=0; while ! pidof com.android.systemui >/dev/null || ! dumpsys accessibility 2>/dev/null | grep -q "User state"; do sleep 1; j=$((j+1)); [ $j -gt 90 ] && break; done; sleep 8; off; sleep 1; on; waitb 20 || say "  ikke frisk: $(state)"; }
for d in 0 0.1 0.2 0.3 0.5 0.8 1.5; do ant=0; las=0; tomt=0
  for g in 1 2 3 4; do [ $(date +%s) -gt $END ] && break
    am force-stop $P; off; sleep 1; on; waitproc; [ -z "$(pidof $P)" ] && tomt=$((tomt+1)); sleep $d; bf=$(bound); am force-stop $P; ant=$((ant+1)); sleep 2
    if locked; then las=$((las+1)); omstart; fi; [ $las -ge 2 ] && break
  done; say "RATE tilkobling avbrutt $d s etter at prosessen startet: $las låst av $ant (prosess uteble: $tomt, siste gang alt tilkoblet ved stopp: $bf)"
done
say FERDIG4

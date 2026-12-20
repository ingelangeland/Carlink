#!/bin/sh
# CarLink bil-økt: tar opp alt bilen sender (XCarBusLexusCar rxData) med nøyaktig tid, pluss stegmerker.
# Bare leser. Bruk (fra repo-mappa, etter finn-skjerm.ps1):
#   sh tools/bilokt/opptak.sh start          – tar opp til «stop» (kjøres i bakgrunnen)
#   sh tools/bilokt/opptak.sh mark "3a ..."  – stegmerke i samme opptak
#   sh tools/bilokt/opptak.sh stop          – sluttmerke og antall (selve opptaket stoppes så)
ADB="${ADB:-adb}"; T=$(tr -d '\r\n' < bilokt-resultat/skjerm.txt)
case "$1" in
  start)
    f="bilokt-resultat/bilsignaler-$(date +%Y%m%d-%H%M%S).txt"
    echo "$f" > bilokt-resultat/opptak-fil.txt
    # -v epoch,usec: tid i mikrosekunder; CarLinkStep = stegmerkene
    exec "$ADB" -s "$T" logcat -b main -v epoch,usec -T 1 -s XCarBusLexusCar:D CarLinkStep:I > "$f" ;;
  mark) "$ADB" -s "$T" shell log -t CarLinkStep "\"$2\"" ;;
  # «start» stoppes av den som startet den (Claude stopper bakgrunnsjobben); «stop» setter sluttmerket og teller
  stop) "$ADB" -s "$T" shell log -t CarLinkStep "\"stop\""; sleep 1
        f=$(cat bilokt-resultat/opptak-fil.txt); echo "$f: $(grep -c rxData "$f") signaler" ;;
esac

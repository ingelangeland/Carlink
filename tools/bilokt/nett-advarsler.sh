#!/bin/sh
# Androids lagring av «non-monotonic»-advarsler om databruk (2.1d i PLAN.md). Endrer bare én vanlig innstilling, og bare for disse
# advarslene; «paa» sletter innstillingen igjen, så alt er som fra fabrikken.
#   sh tools/bilokt/nett-advarsler.sh <adresse:7575> status | av | paa
A="$1"; K=dropbox:netstats_error
case "$2" in
  av)  adb -s "$A" shell settings put global $K disabled ;;
  paa) adb -s "$A" shell settings delete global $K ;;
  status) ;;
  *) echo "bruk: $0 <adresse:7575> status|av|paa"; exit 1 ;;
esac
echo "innstilling: $(adb -s "$A" shell settings get global $K | tr -d '\r')   (null = fabrikk, disabled = lagres ikke)"
# Per tilkobling: når Wi-Fi ble tatt i bruk, når Android godkjente nettet, og hvor mange advarsler som kom
adb -s "$A" shell 'logcat -d -b main,system -v time' | tr -d '\r' | awk '
  /Found non-monotonic/ {n++}
  /Switching to new default network/ {print $1, $2, "Wi-Fi i bruk (advarsler hittil: " n+0 ")"}
  /validation passed/ {print $1, $2, "Android godkjente nettet (advarsler hittil: " n+0 ")"}
  END {print "advarsler i loggen: " n+0}'

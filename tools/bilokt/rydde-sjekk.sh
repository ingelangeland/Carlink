#!/bin/sh
# Hva kan ryddes på bilskjermen? BARE LESING: sletter, stopper og endrer ingenting. Rører ikke spd-tjenestene.
#   sh tools/bilokt/rydde-sjekk.sh <adresse:7575> | tee bilokt-resultat/rydde-sjekk.txt
[ -n "$1" ] || { echo "bruk: $0 <adresse:7575>"; exit 1; }
adb -s "$1" shell sh <<'SKJERM' | tr -d '\r'
echo "== Plass"
df -h /data
echo "== Historikk over databruk (KB og filer)"
du -sk /data/system/netstats
ls -l /data/system/netstats
echo "== Feilrapporter: antall per type, og samlet KB"
du -sk /data/system/dropbox
ls /data/system/dropbox | sed 's/@.*//' | sort | uniq -c | sort -rn | head -n 15
echo "== Gamle krasjfiler og installasjonsfiler (KB)"
du -sk /data/tombstones /data/anr /data/local/tmp 2>/dev/null
ls -l /data/local/tmp
echo "== Største mellomlagre (KB)"
du -sk /data/data/*/cache 2>/dev/null | sort -rn | head -n 10
echo "== Minne"
grep -E 'MemTotal|MemAvailable|SwapTotal|SwapFree' /proc/meminfo
echo "== Hva som er startet, i rekkefølge (tid, app, grunn)"
logcat -d -b events -v time | grep am_proc_start | sed -E 's/^([^ ]+ [^ ]+).*\[[0-9]+,[0-9]+,[0-9]+,([^,]*),([^,]*).*/\1 \2 (\3)/' | tail -n 80
SKJERM

#!/bin/sh
# CarLink bil-økt: måler oppstarten av hjemmeskjermen flere ganger på rad, for én eller flere versjoner av CarLink.
# CarLink startes på nytt hver gang (som «Restart CarLink») – bilskjermen startes ikke på nytt, og ingenting annet endres.
# Bruk (fra repo-mappa, etter finn-skjerm.ps1), rundt ett minutt per versjon:
#   sh tools/bilokt/maal-oppstart.sh 4 bilokt-resultat/CarLink-bilskjerm.apk bilokt-resultat/CarLink-beta-start.apk
#   sh tools/bilokt/maal-oppstart.sh 4            – bare den som er på skjermen nå
# For et rettferdig svar: kjør versjonene i rekkefølgen a b b a, og bruk bare optimaliserte bygg (release), aldri debug.
export MSYS_NO_PATHCONV=1
ADB="${ADB:-adb}"; T=$(tr -d '\r\n' < bilokt-resultat/skjerm.txt)
RUNS="$1"; shift
OUT="bilokt-resultat/oppstart-$(date +%Y%m%d-%H%M%S).txt"
P=no.carlink.launcher; LOGS=/data/data/$P/files/logs

# Musa skal være tilkoblet før CarLink stoppes, og komme tilbake etterpå. 23. desember 2026 ble CarLink stoppet midt i tilkoblingen rett etter
# en installasjon: Android låste musa til skjermen ble startet på nytt. Gir 0 når «mouse service connected» står etter siste start og tjenesten er i gang.
mouse_ok() {
  "$ADB" -s "$T" shell "f=\$(ls -t $LOGS/* | head -1); awk '/--- no.carlink.launcher started/{c=0} /mouse service connected/{c++} END{exit c?0:1}' \$f && dumpsys accessibility | grep -q 'Service.label=CarLink joystick' && echo MUS-OK" | grep -q MUS-OK
}
need_mouse() {   # venter høyst $1 s, stopper alt hvis musa ikke kommer
  w=0; while [ "$w" -lt "$1" ]; do mouse_ok && return 0; sleep 2; w=$((w + 2)); done
  echo "STOPP: musa er ikke tilkoblet ($2). Ingen flere omstarter – se i loggen før noe annet gjøres."; exit 1
}

measure() {
  i=1
  while [ "$i" -le "$RUNS" ]; do
    need_mouse 40 "før omstart $i av $1"
    # Linjene etter denne omstarten: tell linjene i dagens logg først
    n=$("$ADB" -s "$T" shell "f=\$(ls -t $LOGS | head -1); wc -l < $LOGS/\$f" | tr -d '\r ')
    "$ADB" -s "$T" shell "am force-stop $P; sleep 1; am start -n $P/no.carlink.ReceiverActivity >/dev/null"
    # Ferdig når «first 5 s» står i loggen (skrives 8 s etter at hjemmeskjermen åpnes, loggen lagres hvert 3. s); høyst 20 s
    w=0
    while [ "$w" -lt 20 ]; do
      sleep 1; w=$((w + 1))
      r=$("$ADB" -s "$T" shell "f=\$(ls -t $LOGS | head -1); tail -n +$((n + 1)) $LOGS/\$f | grep -E 'startup: (SUMMARY|parts|first 5 s)'" | tr -d '\r')
      case "$r" in *"first 5 s"*) break ;; esac
    done
    echo "$r" | sed "s/^/$1 #$i  /" | tee -a "$OUT"
    need_mouse 40 "etter omstart $i av $1"
    i=$((i + 1))
  done
}

[ $# -eq 0 ] && measure "på skjermen"
for apk in "$@"; do
  "$ADB" -s "$T" install -r "$apk" 2>&1 | tail -1
  sleep 20                                  # aldri stopp CarLink rett etter en installasjon: Android kobler til musa da
  measure "$(basename "$apk" .apk)"
done

echo; echo "Oppsummert (median):"
# Per versjon: tid til første bilde, trege bilder, verste bilde og tapt tid de første 5 sekundene
awk '
  { name = $1 }
  /SUMMARY/   { if (match($0, /on screen in [0-9]+,[0-9]+/)) { v = substr($0, RSTART + 13, RLENGTH - 13); sub(",", ".", v); add(name, "a", v * 1000) } }
  /first 5 s/ { for (i = 1; i <= NF; i++) { if ($i == "slow") add(name, "b", $(i-1)); if ($i == "worst") add(name, "c", $(i+1)); if ($i == "ms" && $(i+1) == "lost") add(name, "d", $(i-1)) } }
  function add(n, k, v) { c[n, k]++; val[n, k, c[n, k]] = v + 0; names[n] = 1 }
  function med(n, k,   m, i, j, t) { m = c[n, k]; if (!m) return "?"
    for (i = 1; i <= m; i++) x[i] = val[n, k, i]
    for (i = 1; i < m; i++) for (j = i + 1; j <= m; j++) if (x[j] < x[i]) { t = x[i]; x[i] = x[j]; x[j] = t }
    return m % 2 ? x[(m + 1) / 2] : (x[m / 2] + x[m / 2 + 1]) / 2 }
  END { for (n in names) printf "  %-22s første bilde %s ms · %s trege bilder · verste %s ms · %s ms tapt (av %d målinger)\n", n, med(n, "a"), med(n, "b"), med(n, "c"), med(n, "d"), c[n, "d"] }
' "$OUT" | sort | tee -a "$OUT"
echo "Lagret: $OUT"

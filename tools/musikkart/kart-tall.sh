#!/usr/bin/env bash
# Leser målingene fra bil-maal.sh: flyt og minne på musikksiden mot vanlig Google Maps. Kjøres på PC-en:
#   bash tools/musikkart/kart-tall.sh bilokt-resultat/musikkart.txt
# Kode 0 = godt nok, 1 = noe mangler (ta det på nytt), 3 = ikke godt nok. Siste måling med samme merke gjelder.
[ -f "${1:-}" ] || { echo "bruk: kart-tall.sh <fil>"; exit 2; }
tr -d '\r' < "$1" | awk '
function lagslutt(   i,d,n,sen,sum,felt) {      # ett lag er lest: hvor jevnt kom bildene?
  if (lag != "" && nt > 1) {
    n = sen = sum = 0
    for (i = 2; i <= nt; i++) { d = (t[i] - t[i-1]) / 1000000; if (d <= 0) continue; n++; sum += d; if (d > 34) sen++ }
    felt = (lag ~ /no\.carlink/)
    if (n >= 30 && (merke ~ /^felt/ ? (felt && lag ~ /SurfaceView/) : !felt) && t[nt] > sist[merke]) { sist[merke] = t[nt]; fps[merke] = 1000 * n / sum; sene[merke] = 100 * sen / n } }
  lag = ""; nt = 0 }
/^######## merke=/ { lagslutt(); split($2, a, "="); merke = a[2]; if (!(merke in sett)) rekke[++nr] = merke; sett[merke] = 1
  delete fps[merke]; delete sene[merke]; delete sist[merke]; delete carlink[merke]; delete hjelper[merke]; delete skjermer[merke]; delete wl[merke]; delete hel[merke]; next }
/^LAG /      { lagslutt(); lag = substr($0, 5); next }
/^SLUTT-LAG/ { lagslutt(); next }
lag != "" && NF == 3 { v = ($2 + 0 > 0 && $2 + 0 < 9e18) ? $2 : $3; if (v + 0 > 0 && v + 0 < 9e18) t[++nt] = v; next }
/^MINNE no.carlink.launcher TOTAL/ { carlink[merke] = $4 / 1024; next }
/^HJELPER [0-9]/ { hjelper[merke] = $2 / 1024; next }
/^SKJERMER [0-9]/ { skjermer[merke] = $2; next }
/^WAKELOCKS [0-9]/ { wl[merke] = $2; next }
/^######## ferdig/ { hel[merke] = 1 }
function tall(a, m, f) { return (m in a) ? sprintf(f, a[m]) : "–" }
function mangler(s) { print "MANGLER: " s; feil = 1 }
function darlig(s) { print "IKKE GODT NOK: " s; ille = 1 }
END {
  printf "%-8s %9s %9s %9s %7s\n", "merke", "CarLink", "hjelper", "bilder/s", "sene"
  for (i = 1; i <= nr; i++) { m = rekke[i]; printf "%-8s %9s %9s %9s %7s\n", m, tall(carlink,m,"%d MB"), tall(hjelper,m,"%d MB"), tall(fps,m,"%.0f"), tall(sene,m,"%.0f %%"); if (!(m in hel)) mangler("målingen «" m "» ble avbrutt") }
  for (k = 1; k <= 3; k++) for (j = 1; j <= 2; j++) { m = (j == 1 ? "felt" : "vanlig") k; if (!(m in fps)) mangler("flyten i «" m "» (kartet må dras mens målingen tas)"); else { f[j] += fps[m] / 3; s[j] += sene[m] / 3 } }
  if (!("for" in carlink) || !("felt1" in carlink) || !("etter" in carlink)) mangler("minnet til CarLink i «for», «felt1» eller «etter»")
  if (!("felt1" in hjelper)) mangler("hjelperen i «felt1»")
  if (!("etter" in skjermer) || !("etter" in wl) || !("for" in wl)) mangler("skjermer eller wake locks i «for» eller «etter»")
  if (feil) { print "SVAR: ikke målt"; exit 1 }
  printf "Flyt, snitt av tre: feltet %.0f bilder/s mot %.0f, sene %.0f %% mot %.0f %%\n", f[1], f[2], s[1], s[2]
  printf "Minne: CarLink og hjelperen %+d MB med kartet, CarLink %+d MB etterpå\n", carlink["felt1"] - carlink["for"] + hjelper["felt1"], carlink["etter"] - carlink["for"]
  if (f[1] < 0.8 * f[2]) darlig("under 80 % av bildene i vanlig Maps")
  if (carlink["etter"] - carlink["for"] > 40) darlig("over 40 MB mer minne etter at siden er lukket")
  if (skjermer["etter"] != 1 || ("etter" in hjelper)) darlig("skjermen eller hjelperen ligger igjen etterpå")
  if (wl["etter"] > wl["for"]) darlig("flere låser som holder skjermen våken enn før")
  if (ille) { print "SVAR: målt, ikke godt nok"; exit 3 }
  print "SVAR: godt nok" }'
exit "${PIPESTATUS[1]}"

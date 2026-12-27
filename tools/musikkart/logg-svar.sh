#!/usr/bin/env bash
# Leser CarLinks logg fra bil-økten: R, bil av og på, taster og kameraet mens Google Maps står på musikksiden. Kjøres på PC-en:
#   bash tools/musikkart/logg-svar.sh <carlink-logg> [fra hh:mm]
# Kode 0 = godt nok, 1 = noe er ikke prøvd nok ganger, 3 = ikke godt nok.
[ -f "${1:-}" ] || { echo "bruk: logg-svar.sh <logg> [hh:mm]"; exit 2; }
tr -d '\r' < "$1" | awk -v fra="${2:-00:00}" '
$2 < fra { next }
function darlig(s) { print "IKKE GODT NOK: " s; ille = 1 }
function mangler(s) { print "MANGLER: " s; feil = 1 }
/ map: field opened/   { kart = 1; if (vent) { tilbake++; vent = 0 } if (/NOT stopped/) darlig($2 " et annet tastatur enn CarLinks: tastene fra bilen stoppes ikke") }
/ map: field closed/   { kart = 0 }
/ map: closed Maps put behind/ { bak++ }
/ map: closed Maps came in front/ { darlig($2 " Maps kom foran da feltet ble lukket") }
/ map: first picture/  { split($0, a, "first picture "); ms = a[2] + 0; bilder++; if (ms > verst) verst = ms }
/ map: Maps is connected to CarLink/ { bundet++ }
/ map: [0-9]+ Tab\/Enter from the car stopped/ { for (i = 1; i < NF; i++) if ($i == "map:") taster += $(i+1) }
/ map WARN/ || / map: error/ { darlig($2 " " substr($0, index($0, "map"), 120)) }
/ app: out of reverse → / { if (kart) { if (/→ CarLink/) r++; else darlig($2 " etter R kom ikke siden: " substr($0, index($0, "→"))) } }
/ app: black before the camera: asked/ && kart { split($0, a, "gone "); ms = a[2] + 0; kam++; if (ms > kverst) kverst = ms }
/ map: car off – the map and the helper are closed/ { av++; vent = 1 }
/ app: in front at start:/ && /android.apps.maps/ { darlig($2 " vanlig Maps lå foran ved bilstart (d)") }
END {
  printf "Første bilde: %d ganger, senest %d ms · tilbake på siden etter R: %d · bil av med kart: %d, kartet tilbake ved start: %d\n", bilder, verst, r, av, tilbake
  printf "Kameraet framme: %d ganger, senest %d ms (i dag 494–561) · taster fra bilen stoppet: %d · Maps lagt bak: %d\n", kam, kverst, taster, bak
  if (r < 3) mangler("tre ganger ut av R med kartet (" r+0 ")")
  if (tilbake < 3) mangler("tre bilstarter etter bil av med kartet (" tilbake+0 ")")
  if (!bundet || !taster) mangler("taster fra bilen på vei til Maps: ingen er sett stoppet")
  if (!kam) mangler("kameraet med kartet på siden"); else if (kverst > 600) darlig("kameraet kom senere enn i dag")
  if (ille) { print "SVAR: ikke godt nok"; exit 3 }
  if (feil) { print "SVAR: ikke prøvd nok"; exit 1 }
  print "SVAR: godt nok" }'
exit "${PIPESTATUS[1]}"

#!/usr/bin/env bash
# Simuleringen: står musas liste over knappene for den siden som vises, og lyser det prikken står på? (bil-økt 4, tools/sim-showroom.sh)
#   sjekk-plasser.sh <systemlogg> <feilfil>
# Den samme veien gås fire ganger: uten rettelsene, med hver av dem alene, og med begge. Uten dem skal feilen vise seg; gjør den ikke det, er den
# ikke gjenskapt, og da sier kjøringen ingenting om at rettelsene virker. Er noe galt med dem på, føres det til i feilfila, og bygget blir rødt.
# Får musa ingen plasser på en side, er det en feil for seg, også uten rettelsene: det er ikke bilfeilen, og teller ikke som gjenskapt.
# «Bare sikringen» finner knappen først når prikken har stått stille et øyeblikk. Der er det derfor bare det som aldri lyste, som er feil.
# «Bare siden lest direkte» går uten sikringen, som ingen skjerm gjør: der tåles ett sted som ikke rakk å lyse (1 av 51 på main 28. desember 2026).
LOG="$1"; BAD="$2"
echo "Plassene musa har, på hver side (Learning, hjem, Settings, Screen, Look, tilbake til Screen, All apps):"
grep -a 'CarLinkApp' "$LOG" 2>/dev/null | tr -d '\r' | grep -a 'mouse: demo walk ' | sed 's/^.*mouse: demo walk //' | awk '
function num(re, s) { if (!match($0, re)) return -1; s = substr($0, RSTART, RLENGTH); gsub(/[^0-9.]/, "", s); return s + 0 }
{ m = ($0 ~ /page read directly/ ? "A" : "") ($0 ~ /safety net on/ ? "B" : ""); if (m == "") m = "0"
  match($0, /[0-9]+ of [0-9]+ lit/); split(substr($0, RSTART, RLENGTH), a, " ")
  if (num("page in the list [0-9]+") < 1) { none[m]++; where[m] = where[m] " " $1 }
  s2 = $0; never[m] += gsub(/[(]never[)]/, "", s2)
  w = num("worst list: [0-9]+"); n[m]++; dark[m] += a[3] - a[1]; asked[m] += a[3]; if (!($0 ~ /^Home /) && w > wrong[m]) wrong[m] = w
  mean[m] += num("mean [0-9.]+ ms"); main[m] += num("[(][0-9.]+ on the main"); line[NR] = $0 }
END {
  name["0"] = "uten rettelsene"; name["A"] = "bare siden lest direkte"; name["B"] = "bare sikringen"; name["AB"] = "begge rettelsene"; split("0 A B AB", o, " "); bad = 0
  for (i = 1; i <= 4; i++) { m = o[i]; if (n[m] == 0) { printf "  FEIL %s: ikke kjørt\n", name[m]; bad = 1; continue }
    s = sprintf("%s: %d av %d steder uten lys, inntil %d plasser i lista som ikke sto på siden, henting %.1f ms i snitt (%.1f på skjermtråden)", name[m], dark[m], asked[m], wrong[m], mean[m] / n[m], main[m] / n[m])
    if (n[m] != 7 || asked[m] < 24) { printf "  FEIL %s (%d av 7 sider)\n", s, n[m]; bad = 1; continue }
    if (none[m] > 0) { printf "  FEIL %s: musa fikk ingen plasser på %d av 7 sider (%s) – de var ikke i vinduslista fra Android, og feilen fra bilen er ikke prøvd\n", name[m], none[m], substr(where[m], 2); bad = 1; continue }
    if (m == "0") { if (dark[m] + wrong[m] > 0) printf "  OK   feilen er gjenskapt %s\n", s; else printf "  IKKE GJENSKAPT %s\n", s; continue }
    ok = m == "B" ? never[m] == 0 : dark[m] <= (m == "A" ? 1 : 0) && wrong[m] == 0; if (m == "B") s = s sprintf(" · %d lyste aldri", never[m]); printf "  %s %s\n", ok ? "OK  " : "FEIL", s; if (!ok) bad = 1 }
  if (n["0"] && n["AB"] && !none["0"] && !none["AB"]) { d = mean["AB"] / n["AB"] - mean["0"] / n["0"]; ok = d <= 1; printf "  %s hentingen er %.1f ms %s enn før (høyst 1 ms tregere er godt nok)\n", ok ? "OK  " : "FEIL", d < 0 ? -d : d, d < 0 ? "raskere" : "tregere"; if (!ok) bad = 1 }
  for (i = 1; i <= NR; i++) print "    | " line[i]
  exit bad }'
[ "${PIPESTATUS[4]}" = 0 ] || echo "PLASSENE FEILET" >> "$BAD"
exit 0

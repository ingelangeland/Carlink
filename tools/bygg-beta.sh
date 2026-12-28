#!/usr/bin/env bash
# Bygger en testversjon på eierens PC (Git Bash). Legger aldri ut noe.
#   bash tools/bygg-beta.sh skjerm  3.9.1 roads   -> CarLink-beta-roads.apk         (bilskjermen)
#   bash tools/bygg-beta.sh telefon 3.9.1 sms2    -> CarLink-Sender-beta-sms2.apk   (telefonen)
# Tester og kodekontroll (lint) kjøres i samme bygg. Tredje valg «--disk» etter navnet kopierer også til eierens Google Disk.
# Kjør den helst i en egen kopi (git clone) i en midlertidig mappe, så mappa til eieren er urørt. Ett bygg om gangen: PC-en har lite minne.
set -uo pipefail
APP="${1:-}"; BASE="${2:-}"; WHAT="${3:-}"; DISK="${4:-}"
case "$APP" in
  skjerm)  MOD=launcher; OUT="CarLink-beta-$WHAT.apk" ;;
  telefon) MOD=sender;   OUT="CarLink-Sender-beta-$WHAT.apk" ;;
  *) echo "bruk: bygg-beta.sh skjerm|telefon <versjon> <hva> [--disk]"; exit 2 ;;
esac
[[ "$BASE" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ && "$WHAT" =~ ^[a-z0-9]+$ ]] || { echo "versjon må være som 3.9.1, og <hva> bare små bokstaver og tall"; exit 2; }
cd "$(git rev-parse --show-toplevel)" || exit 1
git diff --quiet HEAD -- VERSION || { echo "VERSION er endret og ikke lagret – stopper"; exit 1; }

# Samme versjonskode som den utgitte: lavere ville blitt nektet av Android, høyere ville stoppet neste ekte oppdatering
REPO=$(git remote get-url origin | sed -E 's#(\.git)?$##; s#.*github.com[:/]##')
CODE=$(curl -sfL -m 30 "https://github.com/$REPO/releases/download/siste/version.json" | grep -oE '"versionCode": *[0-9]+' | grep -oE '[0-9]+')
[ -n "$CODE" ] || { echo "fikk ikke lest den utgitte versjonskoden (nett?) – stopper"; exit 1; }
export GITHUB_RUN_NUMBER="$CODE"

# Ett bygg om gangen, også når flere chatter jobber: vent på det som går (høyst 15 min). En lås uten levende program ryddes.
LOCK="${LOCALAPPDATA:-/tmp}/Temp/carlink-bygg.lock"; w=0
until mkdir "$LOCK" 2>/dev/null; do
  P=$(cat "$LOCK/pid" 2>/dev/null)
  if [ -n "$P" ] && ! kill -0 "$P" 2>/dev/null; then echo "rydder låsen etter et bygg som er borte"; rm -rf "$LOCK"; continue; fi
  [ $w = 0 ] && echo "et annet bygg går – venter"
  [ $w -ge 900 ] && { echo "ventet 15 min – stopper"; exit 1; }
  sleep 5; w=$((w+5))
done
echo $$ > "$LOCK/pid"
LOG=$(mktemp); trap 'git checkout -q -- VERSION; rm -f "$LOG"; rm -rf "$LOCK"' EXIT
echo "$BASE-beta-$WHAT" > VERSION
gradle -q --parallel :core:testDebugUnitTest --rerun ":$MOD:lintDebug" ":$MOD:assembleRelease" > "$LOG" 2>&1; R=$?
[ -f "$MOD/build/lint.txt" ] && echo "lint: $(tail -1 "$MOD/build/lint.txt")"
grep -ho 'testsuite name="[^"]*" tests="[0-9]*" skipped="[0-9]*" failures="[0-9]*" errors="[0-9]*"' core/build/test-results/testDebugUnitTest/*.xml 2>/dev/null |
  awk -F'"' '{t+=$4;f+=$8+$10} END{print "tester:",t+0,"feil:",f+0}'
[ $R = 0 ] || { echo "BYGGET FEILET"; grep -E '^e: |FAILED|went wrong' -A3 "$LOG" | head -30; exit 1; }

APK="$MOD/build/outputs/apk/release/$MOD-release.apk"
BT=$(ls -d "$LOCALAPPDATA"/Android/Sdk/build-tools/* | sort -V | tail -1)
"$BT/apksigner.bat" verify --print-certs "$APK" 2>/dev/null | grep -qi 'SHA-256 digest: 530e00b3' || { echo "FEIL SIGNATUR – ikke bruk denne"; exit 1; }
"$BT/aapt2.exe" dump badging "$APK" | head -1 | cut -c1-110
DEST="$USERPROFILE/Documents/carlink claude/bilokt-resultat"; [ -d "$DEST" ] || DEST="$PWD"
cp "$APK" "$DEST/$OUT" && echo "klar: $DEST/$OUT"
if [ "$DISK" = "--disk" ]; then G="/g/My Drive/2.FILES/0.SELVDESIGN APPER"; cp "$APK" "$G/$OUT" && cmp "$APK" "$G/$OUT" && echo "på Google Disk: $OUT"; fi

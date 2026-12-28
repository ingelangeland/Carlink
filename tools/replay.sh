#!/usr/bin/env bash
# Avspillingstesten (3.1.6): ekte meldinger fra bilen (tools/simulering/bilsignaler-20261220.txt, tatt opp i eierens bil 20. desember
# 2026) spilles av gjennom CarLinks egen tolkning og handling i en Android 9-emulator 1920×720, med samme tid mellom meldingene.
# Kjøres av GitHub (simulate, SIM=bil-avspilling) via tools/simulate.sh. Går noe galt, lages AVSPILLING-FEIL-*.txt og bygget blir rødt.
set -u
ADB_BIN="$(command -v adb)"
adb() { timeout 120 "$ADB_BIN" "$@"; }
OUT=sim; mkdir -p "$OUT"
SIM="${SIM:-bil-avspilling}"
L=no.carlink.launcher/no.carlink.ReceiverActivity
REC=tools/simulering/bilsignaler-20261220.txt
fail() { echo "  FEIL $1"; ok=0; }

adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell svc power stayon true
adb shell wm density 160
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell input keyevent 82
"$ADB_BIN" logcat -v time > "$OUT/avspilling-logcat.txt" 2>&1 &

adb install -r -g ut/CarLink-bilskjerm.apk
adb shell cmd role add-role-holder android.app.role.HOME no.carlink.launcher 2>/dev/null || true
adb shell am start -W -n "$L" --ez demo true --ez mousedemo true --es show home ${EXTRA:-} > /dev/null; sleep 6
# MUS=reserve: samme avspilling med reservemusa (BackupMouse, se MouseRules) – skal gi nøyaktig de samme reaksjonene
SVC=no.carlink.launcher/no.carlink.JoyMouseService
if [ "${MUS:-}" = "reserve" ]; then SVC=no.carlink.launcher/no.carlink.BackupMouse; fi
adb shell settings put secure enabled_accessibility_services "$SVC"
adb shell settings put secure accessibility_enabled 1
sleep 6
adb shell am start -W -n "$L" --ez demo true --ez mousedemo true --es show home > /dev/null; sleep 4

# Opptaket inn i CarLinks egen mappe (appen trenger ingen tillatelse for å lese den)
DIR=/sdcard/Android/data/no.carlink.launcher/files
adb shell mkdir -p "$DIR"
adb push "$REC" "$DIR/replay.txt" > /dev/null
# Når CarLink starter et hjelpeprogram, heter det et øyeblikk det samme som CarLink, og pidof gir to numre (22. desember 2026: «4576 5141» →
# «4576» ble feilaktig regnet som omstart). Spør på nytt til det bare er ett.
carpid() { local p; for i in 1 2 3 4 5 6 7 8; do p=$(adb shell pidof no.carlink.launcher | tr -d '\r'); case "$p" in *" "*) sleep 0.5;; *) break;; esac; done; echo "$p"; }
# Steg 6–8 (Meny og Hjem) trenger en kjent start: en annen app foran delt skjerm i CarLink. Før avgjorde siktetrykkene i steg 2–5 hva som sto fremme,
# og i en treg emulator traff de forskjellig (28. desember 2026: to røde kjøringer av samme kode som var grønn). Opptaket har 25,8 s uten stikke og
# knapper fra «step 6-8» til første Meny-trykk. Tilstanden settes der mens avspillingen går, så tidene mellom meldingene er urørt.
CLOCK=com.google.android.deskclock
start_state() {
  local t0 seen=0 comp top="" ui="" why="step 6 was not seen"
  quick() { timeout 10 "$ADB_BIN" "$@" 2> /dev/null; }
  comp=$(quick shell cmd package resolve-activity --brief $CLOCK | tr -d '\r' | grep "^$CLOCK/" | tail -1)
  sleep 110                                                  # steg 6 kommer tidligst 134 s etter starten
  for _ in $(seq 1 240); do quick logcat -d -s CarLinkReplay:I | grep -q 'step 6-8' && { seen=1; break; }; sleep 1; done
  if [ "$seen" = 1 ]; then
    t0=$SECONDS; why="too late"
    early() { [ $((SECONDS - t0)) -lt "$1" ]; }              # aldri noe nytt fram når Meny-trykket nærmer seg
    early 14 && quick shell am start -W -n "$L" --ez demo true --ez mousedemo true --es show home > /dev/null
    early 14 && quick shell am start -W -n "$L" --ez demo true --ez mousedemo true --es show split > /dev/null
    early 14 && quick shell am start -W -f 0x10008000 -n "${comp:-$CLOCK/com.android.deskclock.DeskClock}" > /dev/null
    while early 20; do
      ui=$(quick logcat -d -s CarLinkReplay:I CarLinkApp:I | awk '/CarLinkReplay.*step 6-8/{p=1} p' | tr -d '\r' | grep -E 'ui: (home|split|map|music page|settings opened)' | tail -1 | sed 's/^.*ui: //')
      top=$(quick shell dumpsys activity activities | tr -d '\r' | grep -m1 mResumedActivity | grep -oE '[a-z0-9_.]+/[A-Za-z0-9_.]+')
      case "$ui|$top" in "split view music+apps|$CLOCK/"*) why=""; break;; esac
      why="not reached"; sleep 1
    done
  fi
  if [ -z "$why" ]; then why="ok"; else why="wrong ($why)"; fi
  quick shell "log -p i -t CarLinkReplay 'start state $why after $((SECONDS - ${t0:-SECONDS})) s - in front ${top:-?}, CarLink ${ui:-?}'"
}
pid0=$(carpid)
want=$(grep -c 'rxData:' "$REC")
echo "Spiller av $want meldinger fra bilen (CarLink pid $pid0) ..."
adb shell am start -W -n "$L" --ez demo true --ez mousedemo true --es replay replay.txt --es show home > /dev/null
# (magnetjobben sammenlignes ikke med fasiten og går som før)
[ -z "${EXTRA:-}" ] && { start_state > /dev/null 2>&1 & STATE=$!; }

# Vent til avspillingen er ferdig (høyst 9 minutter), skjermbilde underveis
for i in $(seq 1 108); do
  sleep 5
  if adb logcat -d -s CarLinkReplay:I | grep -qE 'done:|FAILED'; then break; fi
  [ "$i" = 12 ] && adb exec-out screencap -p > "$OUT/$SIM-under.png"
done
adb exec-out screencap -p > "$OUT/$SIM-etter.png"
pid1=$(carpid)
adb logcat -d -s CarLinkReplay:I CarLinkApp:I > "$OUT/avspilling.txt"
adb shell dumpsys gfxinfo no.carlink.launcher > "$OUT/avspilling-bilder.txt"

# «Noe er feil» (PLAN 2.13): to raske trykk på Legg på, som et eget lite opptak etterpå, så fasiten under er urørt
# Med magneten «lys, ikke dra»: slå den av mens musa er i gang
[ -n "${EXTRA:-}" ] && { adb shell am start -W -n "$L" --ez demo true --ez mousedemo true --ez lightmagnet false --es show home > /dev/null; sleep 2; }
adb push tools/simulering/to-raske-legg-paa.txt "$DIR/par.txt" > /dev/null
adb shell am start -W -n "$L" --ez demo true --ez mousedemo true --es replay par.txt --es show home > /dev/null
for i in $(seq 1 24); do sleep 5; [ "$(adb logcat -d -s CarLinkReplay:I | grep -cE 'done:|FAILED')" -ge 2 ] && break; done
adb logcat -d -s CarLinkReplay:I CarLinkApp:I | awk '/CarLinkReplay.*start:/{n++} n>=2' > "$OUT/avspilling-par.txt"

# Ett nytt forsøk fra en ren start (CarLink stoppet og startet, tom logg) – bare når det første ga et avvik
replay_again() {
  {
    kill "${STATE:-}"                                         # venter den fortsatt på steg 6 (første forsøk stoppet), skal den ikke blande seg inn her
    # Musetjenesten må slås av og på igjen etter force-stop, ellers kobler Android den ikke til på nytt
    adb shell settings put secure enabled_accessibility_services '""'; adb shell settings put secure accessibility_enabled 0
    adb shell am force-stop no.carlink.launcher; adb logcat -c; sleep 2
    adb shell am start -W -n "$L" --ez demo true --ez mousedemo true --es show home; sleep 6
    adb shell settings put secure enabled_accessibility_services "$SVC"
    adb shell settings put secure accessibility_enabled 1; sleep 8
    for i in $(seq 1 12); do adb logcat -d | grep -q 'mouse service connected' && break; sleep 2; done
    adb shell am start -W -n "$L" --ez demo true --ez mousedemo true --es show home; sleep 4
    adb shell am start -W -n "$L" --ez demo true --ez mousedemo true --es replay replay.txt --es show home
    start_state &
    for i in $(seq 1 108); do sleep 5; adb logcat -d -s CarLinkReplay:I | grep -qE 'done:|FAILED' && break; done
    adb logcat -d -s CarLinkReplay:I | grep -q 'start:' || echo "andre forsøk startet ikke" >> "$OUT/avspilling2-merknad.txt"
    adb logcat -d -s CarLinkReplay:I CarLinkApp:I > "$OUT/avspilling2.txt"
  } > /dev/null 2>&1
}

ok=1
A="$OUT/avspilling.txt"
{
  echo "Avspilling av bilens meldinger ($want meldinger, opptak fra bilen 20. desember 2026):"
  done=$(grep -m1 'done:' "$A")
  if [ -n "$done" ]; then echo "  OK   $(echo "$done" | sed 's/.*done: /ferdig: /')"; else fail "avspillingen ble ikke ferdig: $(grep -m1 'FAILED' "$A")"; fi
  got=$(echo "$done" | sed -n 's/.*done: \([0-9]*\) car messages.*/\1/p')
  [ -n "$got" ] && [ "$got" = "$want" ] && echo "  OK   alle meldingene gikk gjennom tolkningen" || fail "bare ${got:-0} av $want meldinger gikk gjennom"
  pos=$(echo "$done" | sed -n 's/.* \([0-9]*\) pointer positions.*/\1/p')
  [ "${pos:-0}" -ge 900 ] && echo "  OK   pekeren fikk $pos posisjoner" || fail "pekeren fikk bare ${pos:-0} posisjoner (ventet over 900)"
  [ -n "$pid1" ] && [ "$pid1" = "$pid0" ] && echo "  OK   CarLink kjørte hele tiden (ingen omstart)" || fail "CarLink startet på nytt eller stoppet (pid $pid0 → ${pid1:-ingen})"
  for what in "Menu button:" "Home button:" "wheel button" "doors:" "hang-up button"; do
    n=$(grep -c "$what" "$A")
    [ "$n" -gt 0 ] && echo "  OK   «$what» $n gang(er)" || fail "ingen «$what» – bilens knapp ble ikke forstått"
  done
  # Girspaken og bilens reverssignal i den innspilte ryggingen (20. desember 19:40:35–19:40:40)
  for what in "gear P → R" "gear R → P" "the car's reverse signal on" "the car's reverse signal off"; do
    n=$(grep -c "$what" "$A")
    [ "$n" = 1 ] && echo "  OK   «$what» 1 gang" || fail "«$what» $n ganger (ventet 1)"
  done
  # Emulatoren har ikke root: akkurat den linjen er ventet der. Alle andre fangede feil feller testen
  noroot='root command: IOException: Cannot run program "su"'
  c=$(grep -vF "$noroot" "$A" | grep -c 'caught WARN')
  [ "$c" = 0 ] && echo "  OK   ingen feil fanget" || { fail "$c feil fanget:"; grep -vF "$noroot" "$A" | grep -A3 'caught WARN' | head -20 | sed 's/^/       /'; }
  grep -q 'FATAL EXCEPTION' "$OUT/avspilling-logcat.txt" && grep -A3 'FATAL EXCEPTION' "$OUT/avspilling-logcat.txt" | grep -q carlink && fail "CarLink krasjet"
  echo; echo "  Bilder under avspillingen:"; grep -E "Total frames rendered|Janky frames|50th percentile|90th percentile|99th percentile" "$OUT/avspilling-bilder.txt" | head -5 | sed 's/^/    /'
  # (emulatoren har ikke root: startvaktens omstarter er støy her)
  echo; echo "  Hendelser:"; grep -E 'CarLinkApp: .*(replay: step|Menu button|Home button|wheel button|doors:|hang-up|joystick:|screen:)' "$A" | grep -v 'start guard' | sed 's/^.*CarLinkApp: /    /' | head -80
  # 3.3.3: hver reaksjon på bilens knapper, rattet og dørene, i rekkefølge og uten tider, sammenlignet med fasiten
  # (tools/simulering/forventet-hendelser.txt, laget fra koden før oppdelingen). Ett avvik = feil.
  F=tools/simulering/forventet-hendelser.txt
  said=$(bash tools/sjekk-avspilling.sh "$A" "$F" "$OUT/avspilling-hendelser.txt" "$OUT/avspilling-avvik.txt"); same=$?
  n=$(wc -l < "$OUT/avspilling-hendelser.txt")
  if [ -n "${EXTRA:-}" ]; then
    # Med magneten på treffer trykkene andre steder enn i fasiten: her prøves det at magneten er i gang, og at alt over fortsatt stemmer
    # (fra loggen som tas opp hele tiden: magneten slås på før avspillingen)
    grep 'CarLinkApp.*joystick: .*magnet' "$OUT/avspilling-logcat.txt" > "$OUT/avspilling-magnet.txt"
    for what in 'light magnet on$' 'light magnet off$'; do
      tr -d '\r' < "$OUT/avspilling-magnet.txt" | grep -q "$what" && echo "  OK   «$what»" || fail "ingen «$what» i loggen"
    done
    sed 's/^/    /' "$OUT/avspilling-magnet.txt" | head -40
  elif [ -f "$F" ]; then
    echo "$said"
    if [ "$same" = 0 ]; then echo "  OK   alle $n reaksjoner er like som før oppdelingen"
    else
      # Emulatoren er treg og ujevn: om et «Tilbake» er ferdig før neste trykk, kan avgjøre én reaksjon (sett 21. desember: samme kode
      # grønn ved omkjøring). En ekte feil gir samme avvik igjen – derfor ett nytt forsøk fra en ren start før det regnes som feil.
      echo "  ...  første forsøk ga et avvik:"; sed 's/^/       /' "$OUT/avspilling-avvik.txt" | head -20
      replay_again
      bash tools/sjekk-avspilling.sh "$OUT/avspilling2.txt" "$F" "$OUT/avspilling-hendelser2.txt" "$OUT/avspilling-avvik2.txt"; same=$?
      if [ "$same" = 0 ]; then
        echo "  OK   andre forsøk fra en ren start: alle reaksjoner er like som før (første avvik var tilfeldig tid i emulatoren)"
      else
        if [ "$same" = 2 ]; then fail "starttilstanden før steg 6 var feil i andre forsøk også – feil i testen, sier ikke noe om knappene:"
        else fail "reaksjonene er ikke som før – også i andre forsøk:"; fi
        sed 's/^/       /' "$OUT/avspilling-avvik2.txt" | head -40; fi
    fi
  else echo "  (ingen fasit ennå – $n reaksjoner skrevet til avspilling-hendelser.txt)"; fi
  echo; bash tools/sjekk-noe-er-feil.sh avspilling "$OUT/avspilling-par.txt" "$OUT/NOEERFEIL-FEIL-$SIM.txt"
  echo; echo "  Alle reaksjoner (til fasiten):"; sed 's/^/    | /' "$OUT/avspilling-hendelser.txt"
  [ "$ok" = 1 ] || echo "AVSPILLINGEN FEILET" > "$OUT/AVSPILLING-FEIL-$SIM.txt"
} > "$OUT/RAPPORT-$SIM.txt"
cat "$OUT/RAPPORT-$SIM.txt"
exit 0

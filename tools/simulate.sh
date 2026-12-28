#!/usr/bin/env bash
# Simulering av CarLink i Android-emulator. Kjøres av GitHub Actions, én gang per skjermformat.
# SIM=21x9 (1920x824) eller SIM=16x9 (1920x1080). Emulatoren starter direkte i riktig størrelse.
set -u
# Avspillingstesten (ekte bilmeldinger) har sitt eget skript og sin egen jobb, så de andre simuleringene ikke tar lengre tid
case "${SIM:-}" in bil-avspilling*) exec bash tools/replay.sh;; bil-musevei*) exec bash tools/sim-musevei.sh;; bil-hjemplass*) exec bash tools/sim-hjemplass.sh;; bil-kalender*) exec bash tools/sim-kalender.sh;; esac
ADB_BIN="$(command -v adb)"
adb() { timeout 120 "$ADB_BIN" "$@"; }
alive() { [ "$(timeout 10 "$ADB_BIN" get-state 2>/dev/null)" = "device" ]; }
SIM="${SIM:-16x9}"
TAG="${TAG:-}"
OUT=sim
mkdir -p "$OUT"
L=no.carlink.launcher/no.carlink.ReceiverActivity
S=no.carlink.sender/no.carlink.SenderActivity

# Koordinater regnes ut fra skjermstørrelse og tetthet (dp → piksler)
DENS="${DENS:-240}"
read W H < <(timeout 30 "$ADB_BIN" shell wm size | tail -1 | sed 's/.*: //; s/x/ /')
# Launcheren skalerer selv opp lave tettheter (skjermhøyde ≈ 500 dp), regn med den effektive
EFF=$(awk -v h="$H" -v w="$W" -v s="$DENS" 'BEGIN{m=(h<w)?h:w; if (m*160/s > 600) printf "%d", int(m*160/500); else print s}')
dp() { awk -v d="$1" -v s="$EFF" 'BEGIN{printf "%d", d*s/160}'; }
shot() {
  sleep "$2"
  if ! alive; then
    # Første gang: hva skjedde med emulatoren på maskinen den kjører på?
    [ -f "$OUT/EMULATOR-$SIM$TAG.txt" ] || { echo "emulatorprosesser: $(pgrep -c qemu)"; free -m; sudo -n dmesg 2>/dev/null | grep -iE "out of memory|killed process|segfault" | tail -5; } > "$OUT/EMULATOR-$SIM$TAG.txt"
    echo "EMULATOREN SVARER IKKE (ved $1)" | tee -a "$OUT/EMULATOR-$SIM$TAG.txt"; return
  fi
  adb exec-out screencap -p > "$OUT/$SIM$TAG-$1.png"; echo "skjermbilde $SIM$TAG-$1"
}
EXTRA="${EXTRA:-}"
go() { adb shell am start -W -n "$L" --ez demo true --es show "$1" $EXTRA > /dev/null; }

adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell svc power stayon true
adb shell wm density "$DENS"
echo "Skjerm: ${W}x${H} @ ${DENS} dpi (CarLink bruker ${EFF})"
# Skjul emulatorens egne systemdialoger så de ikke dekker skjermbildene
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell input keyevent 82
adb shell wm size

# Diagnose: skjermbilde av vanlig Android før CarLink startes, og fortløpende systemlogg
"$ADB_BIN" logcat -v time > "$OUT/logcat-stream.txt" 2>&1 &
shot 00-for-carlink 2

if [ "$SIM" = "telefon" ]; then
  adb install -r -g ut/CarLink-Sender-telefon.apk
  adb shell am start -W -n "$S" > /dev/null
  shot 01-sender-veiviser 6
  adb shell input keyevent 4
  shot 01b-sender-batteri-sporsmal 4
  adb shell input keyevent 4
  shot 01c-sender 3
  # De fire fanene (med tillatelsene gitt, så veiviseren ikke dekker dem), og undersidene i Settings (åpnes med et trykk på navnet)
  adb shell cmd notification allow_listener no.carlink.sender/no.carlink.MediaListener 2>/dev/null || true
  adb shell dumpsys deviceidle whitelist +no.carlink.sender > /dev/null 2>&1 || true
  adb shell settings put secure show_ime_with_hard_keyboard 1      # tastaturet skal vises selv om emulatoren har et eget
  MANGLER=""
  # Trykk der [$1] står på skjermen. Finnes det ikke på fire forsøk, blir jobben rød
  trykk() {
    local xy i
    for i in 1 2 3 4; do
      adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
      xy=$(adb shell cat /sdcard/ui.xml 2>/dev/null | tr '>' '\n' | grep -F -m1 -e "text=\"$1\"" -e "content-desc=\"$1\"" | grep -oE 'bounds="[^"]*"' | grep -oE '[0-9]+' | tr '\n' ' ')
      [ -n "$xy" ] && { set -- "$1" $xy; adb shell input tap $((($2+$4)/2)) $((($3+$5)/2)); return 0; }
      sleep 1
    done
    MANGLER="$MANGLER «$1»"; echo "FANT IKKE «$1» på skjermen"; return 1
  }
  fane() { adb shell am start -W -f 0x20000000 -n "$S" --ez demolook true --ei tab "$1" > /dev/null; }
  adb shell am force-stop no.carlink.sender
  for t in 0:02a-home 1:02b-sharing 2:02c-logs 3:02d-settings; do fane "${t%%:*}"; shot "${t#*:}" 3; done
  for u in "Permissions:03a-permissions" "Automatic start:03b-automatic-start" "Faster hotspot:03c-faster-hotspot" "Connection:03d-connection" "Updates:03e-updates"; do
    trykk "${u%%:*}" && shot "${u#*:}" 1 && adb shell input keyevent 4      # Tilbake går til Settings
  done
  trykk "Connection" && trykk "None – the screen finds the phone" && shot 03f-choice 1; adb shell input keyevent 4
  trykk "Home" && trykk "Address or place" && shot 02e-keyboard 2; adb shell input keyevent 4
  # Noe mangler: uten tilgang til varsler spør appen, og Home viser «Fix it»
  adb shell cmd notification disallow_listener no.carlink.sender/no.carlink.MediaListener 2>/dev/null || true
  adb shell am force-stop no.carlink.sender; fane 0; shot 04a-question 3
  trykk "Cancel" && shot 04b-something-missing 1
  adb shell dumpsys meminfo no.carlink.sender > "$OUT/minne-telefon.txt"
  { echo "CarLink Sender på telefon (S24 Ultra-lik skjerm)"; grep -m1 "TOTAL PSS" "$OUT/minne-telefon.txt"; echo "Ikke funnet på skjermen:${MANGLER:- ingenting}"; } > "$OUT/RAPPORT-$SIM.txt"
  cat "$OUT/RAPPORT-$SIM.txt"
  if grep -A3 "FATAL EXCEPTION" "$OUT/logcat-stream.txt" | grep -q "no.carlink"; then echo "KRASJ FUNNET" > "$OUT/KRASJ-$SIM.txt"; fi
  [ -z "$MANGLER" ] || exit 1
  exit 0
fi

echo "== Installerer"
adb install -r -g ut/CarLink-bilskjerm.apk
adb install -r -g ut/CarLink-Sender-telefon.apk || echo "Sender-appen krever Android 10 – hoppes over her"

go home;  shot 01-hjem 12
adb logcat -d -s CarLinkUi:* > "$OUT/ui.txt" 2>&1 || true
adb shell wm density >> "$OUT/ui.txt" 2>&1 || true
# Bruk tettheten CarLink faktisk valgte (står i loggen)
E2=$(grep -o "bruker [0-9]* dpi" "$OUT/ui.txt" | tail -1 | grep -o "[0-9]*")
[ -n "$E2" ] && EFF=$E2
echo "CarLink-tetthet: $EFF"
# Skillelinjen mellom panel 1 og 2 i delt visning (meny 88dp, marg 10dp, 60 % / 40 %)
DIV_X=$(awk -v W="$W" -v s="$EFF" 'BEGIN{k=s/160; avail=W-(88+20)*k-14*k; printf "%d", (98)*k + 0.6*avail + 7*k}')
DIV_Y=$((H / 2))
# «Neste låt» i musikklinjen
NEXT_X=$(dp 187); NEXT_Y=$((H - $(dp 62)))
# Trykk utenfor app-oversikten (nederst til venstre)
OUT_X=$(dp 30); OUT_Y=$((H - $(dp 20)))

          shot 02-hjem-litt-senere 3
go nav;   shot 03-hjem-navigasjon 5
# Trykk på pilboksen skal åpne Google Maps (CarLinks eget kart er fjernet, eier 23. desember 2026)
if [ "$W" = 1920 ]; then
  # Beviset er Androids egen melding om at noen starter Google Maps (CarLinks egen logg kopieres ikke til systemloggen her)
  maps_startet() { adb logcat -d | grep -c 'START u0 .*com\.google\.android\.apps\.maps/' || true; }
  FOR=$(maps_startet)
  adb shell input tap $((W * 80 / 100)) $((H * 50 / 100))
          shot 03b-pilboks-trykket 5
  ETTER=$(maps_startet); echo "Google Maps startet: $FOR ganger før trykket, $ETTER etter"
  if [ "${ETTER:-0}" -gt "${FOR:-0}" ]; then echo "OK   pilboksen åpner Google Maps" > "$OUT/pilboks.txt"
  else echo "FEIL pilboksen åpnet ikke Google Maps" > "$OUT/pilboks.txt"; cp "$OUT/pilboks.txt" "$OUT/PILBOKS-FEIL-$SIM$TAG.txt"
    adb logcat -d | grep 'START u0' | tail -5; adb shell dumpsys activity activities | grep -m2 ResumedActivity; fi
fi
go split; shot 04-delt-skjerm 15
adb shell input swipe $DIV_X $DIV_Y $((DIV_X-280)) $DIV_Y 900
          shot 05-delt-skjerm-etter-dra 3
go music; shot 07-musikk 5
go apps;  shot 08-apper-panel 5
go drawer; shot 08b-appoversikt 4
# Trykk i hjørnet utenfor (skal lukke → hjemmeskjerm)
adb shell input tap $OUT_X $OUT_Y
          shot 08d-trykk-utenfor 2
go home;  sleep 4
adb shell input tap $NEXT_X $NEXT_Y      # «neste låt» i musikklinjen → nytt cover og nye farger
          shot 09-hjem-neste-lat 6

# --- Tunnel: demoturen kjører gjennom Lørentunnelen (Ring 3) i 80 km/t og mister GPS-en inne i den.
#     Sjekker at CarLink demper før/ved innkjøringen, beholder fartsgrensen inne og gir lyset tilbake etter.
echo "== Tunnel"
adb shell am start -W -n "$L" --ez demo true --ez tunneltest true --es show home $EXTRA > /dev/null
          shot 16-tunnel-for 32
          shot 17-tunnel-inne 28
          shot 18-tunnel-etter 38
# Bare linjene fra og med starten av tunnelturen (loggen tømmes ikke – den trengs til krasjsjekken)
adb logcat -d -s CarLinkRoad:* CarLinkDemo:* 2>&1 | sed -n '/tunnel test: waiting/,$p' > "$OUT/tunnel.txt" || true
adb shell am start -W -n "$L" --ez demo true --ez tunneltest false --es show home $EXTRA > /dev/null
{
  echo "Tunneltest (Lørentunnelen, 80 km/t, GPS borte inne i tunnelen):"
  ok=1
  dim=$(grep -n "tunnel – dimming" "$OUT/tunnel.txt" | head -1 | cut -d: -f1)
  lost=$(grep -n "GPS lost (inside" "$OUT/tunnel.txt" | head -1 | cut -d: -f1)
  back=$(grep -n "GPS back" "$OUT/tunnel.txt" | head -1 | cut -d: -f1)
  over=$(grep -n "tunnel over" "$OUT/tunnel.txt" | head -1 | cut -d: -f1)
  if [ -n "$dim" ] && [ -n "$lost" ] && [ "$dim" -lt "$lost" ]; then echo "  OK   skjermen dempes før GPS-en forsvinner (ved innkjøringen)"; else echo "  FEIL tunnelen ble ikke oppdaget før GPS-en forsvant"; ok=0; fi
  if [ -n "$over" ] && [ -n "$back" ] && [ "$over" -gt "$back" ]; then echo "  OK   lyset tilbake etter tunnelen"; else echo "  FEIL lyset kom ikke tilbake etter tunnelen"; ok=0; fi
  if [ -n "$lost" ] && [ -n "$back" ] && sed -n "${lost},${back}p" "$OUT/tunnel.txt" | grep -q "speed limit unknown"; then echo "  FEIL fartsgrensen forsvant inne i tunnelen"; ok=0; else echo "  OK   fartsgrensen beholdes inne i tunnelen"; fi
  echo; echo "  Hendelser:"; grep -E "CarLinkRoad|CarLinkDemo" "$OUT/tunnel.txt" | sed 's/^/    /' | tail -25
  [ "$ok" = 1 ] || echo "TUNNELTEST FEILET" > "$OUT/TUNNEL-FEIL-$SIM$TAG.txt"
} > "$OUT/tunnel-rapport.txt"
cat "$OUT/tunnel-rapport.txt"

# --- Fartsskiltet i de ulike plasseringene (1 = over favorittene, 3 = øverst til venstre), vanlig og størst
for v in 1:2:19a-skilt-over-favoritter 1:5:19b-skilt-over-favoritter-stor 3:2:19c-skilt-venstre 3:5:19d-skilt-venstre-stor 0:2:19e-skilt-hoyre 2:2:19f-skilt-ved-vaeret; do
  IFS=: read -r p z n <<< "$v"
  adb shell am start -W -n "$L" --ez demo true --ei signpos "$p" --ei signsize "$z" --es show home $EXTRA > /dev/null
  shot "$n" 8
done
adb shell am start -W -n "$L" --ez demo true --ei signpos 0 --ei signsize 2 --es show home $EXTRA > /dev/null

# --- Telefon: meldinger, samtaler og menyen (liksom-data)
adb shell am start -W -n "$L" --ez demo true --es phonedemo none --es show home $EXTRA > /dev/null
          shot 20a-hjem-telefon 4
adb shell am start -W -n "$L" --ez demo true --es phonedemo none --es show messages $EXTRA > /dev/null
          shot 20b-meldinger 3
adb shell am start -W -n "$L" --ez demo true --es phonedemo none --es show calls $EXTRA > /dev/null
          shot 20c-samtaler 3
adb shell am start -W -n "$L" --ez demo true --es phonedemo none --es show notifs $EXTRA > /dev/null
          shot 20l-notifikasjoner 3
adb shell am start -W -n "$L" --ez demo true --es phonedemo none --ez phonefull true --es show calls $EXTRA > /dev/null
          shot 20c2-samtaler-fullskjerm 3
adb shell am start -W -n "$L" --ez demo true --es phonedemo none --ez phonefull false --es show contacts --es t9 527 $EXTRA > /dev/null
          shot 20c3-kontakter-t9 3
adb shell am start -W -n "$L" --ez demo true --ez phonefull false --es show home $EXTRA > /dev/null
adb shell am start -W -n "$L" --ez demo true --es show menu --es menupage PHONE $EXTRA > /dev/null
          shot 20d-meny-telefon 3

echo "== Ytelse"
# --- Meny og joystick-opptak
go menu;  shot 12-meny 3
adb shell am start -W -n "$L" --ez demo true --es show menu --es menupage JOYSTICK $EXTRA > /dev/null
          shot 12b-meny-joystick 3
adb shell am start -W -n "$L" --ez demo true --es show menu --es menupage ACCESS $EXTRA > /dev/null
          shot 12d-meny-tilganger 3
for pg in UPDATES:12h-meny-oppdateringer MAP:12e-meny-navigasjon SCREEN:12f-meny-skjerm LINK:12g-meny-tilkobling; do
  adb shell am start -W -n "$L" --ez demo true --es show menu --es menupage ${pg%%:*} $EXTRA > /dev/null
  shot ${pg#*:} 3
done
# Pekeren (valget «lys, ikke dra» kommer hit)
adb shell am start -W -n "$L" --ez demo true --es show menu --es menupage JOYSTICK --es menusub Pointer $EXTRA > /dev/null
          shot 12l-meny-peker 3
adb shell input keyevent 4; sleep 1
# Lysstyrke: kurvene for kveld og morgen (automatisk lysstyrke slås på i demoen for bildet)
adb shell am start -W -n "$L" --ez demo true --es show menu --es menupage SCREEN --es menusub Brightness --ez brightdemo true $EXTRA > /dev/null
          shot 12i-meny-lysstyrke 3
adb shell input swipe $((W * 6 / 10)) $((H * 8 / 10)) $((W * 6 / 10)) $((H * 2 / 10)) 600
adb shell input swipe $((W * 6 / 10)) $((H * 8 / 10)) $((W * 6 / 10)) $((H * 2 / 10)) 600
          shot 12j-meny-lysstyrke-rullet 2
# Mellomrom i verdien må beskyttes for skallet på emulatoren
adb shell am start -W -n "$L" --ez demo true --es show menu --es menupage MAP --es menusub "'Speed limit'" $EXTRA > /dev/null
          shot 12k-meny-fartsgrense 3
adb shell input keyevent 4
          shot 12c-meny-lukket 2
go joystick; sleep 6
for k in DPAD_UP DPAD_DOWN DPAD_LEFT DPAD_RIGHT DPAD_CENTER BACK; do adb shell input keyevent KEYCODE_$k; done
adb shell input trackball roll 2 1
adb shell input mouse tap 400 300
          shot 14-joystick-opptak 2
sleep 80
          shot 15-joystick-ferdig 1
adb logcat -d | grep -i "joystick" | tail -3 || true

# --- Flyt i menyene: åpne/lukke app-oversikten med knappen og dra i delt skjerm (målt)
GRID_X=$(dp 54); GRID_Y=$(dp 44)
go home; sleep 4
adb shell dumpsys gfxinfo no.carlink.launcher reset > /dev/null
for i in 1 2 3 4; do
  adb shell input tap $GRID_X $GRID_Y; sleep 1.5
  adb shell input tap $OUT_X $OUT_Y;   sleep 1.5
done
adb shell dumpsys gfxinfo no.carlink.launcher > "$OUT/grafikk-oversikt.txt"
go split; sleep 6
adb shell dumpsys gfxinfo no.carlink.launcher reset > /dev/null
for i in 1 2 3; do
  adb shell input swipe $DIV_X $DIV_Y $((DIV_X-250)) $DIV_Y 700; sleep 0.8
  adb shell input swipe $((DIV_X-250)) $DIV_Y $DIV_X $DIV_Y 700; sleep 0.8
done
adb shell dumpsys gfxinfo no.carlink.launcher > "$OUT/grafikk-dra.txt"

# --- Ekte tilkobling uten Bluetooth: skjermen finner telefonen over Wi-Fi (samme enhet i testen)
# Gi tillatelsene på forhånd så veiviserne ikke dekker bildene
adb shell cmd role add-role-holder android.app.role.HOME no.carlink.launcher 2>/dev/null || true
adb shell cmd notification allow_listener no.carlink.launcher/no.carlink.MediaListener 2>/dev/null || true
adb shell cmd notification allow_listener no.carlink.sender/no.carlink.MediaListener 2>/dev/null || true
adb shell dumpsys deviceidle whitelist +no.carlink.sender > /dev/null 2>&1 || true
adb shell am force-stop no.carlink.launcher
adb shell am start -W -n "$L" > /dev/null
sleep 3
adb shell am start -W -n "$S" --ez autoconnect true > /dev/null
          shot 10-sender-wifi-tilkobling 12
adb shell am start -W -n "$L" > /dev/null
          shot 11-skjerm-wifi-tilkoblet 4
adb logcat -d | grep -E "Tilkoblet|CarLink" | tail -5 > "$OUT/wifi.txt" || true
adb shell am force-stop no.carlink.sender
adb shell am force-stop no.carlink.launcher

go home; sleep 5
adb shell dumpsys gfxinfo no.carlink.launcher reset > /dev/null
sleep 15
adb shell dumpsys gfxinfo no.carlink.launcher > "$OUT/grafikk.txt"
adb shell top -b -d 5 -n 2 -o PID,%CPU,%MEM,RES,NAME | grep -E "carlink|PID" | tail -4 > "$OUT/cpu.txt"
adb shell dumpsys meminfo no.carlink.launcher > "$OUT/minne-bilskjerm.txt"


# Samtalevinduet ligger over alt og trenger CarLinks musetjeneste (slås på helt til slutt)
adb shell settings put secure enabled_accessibility_services no.carlink.launcher/no.carlink.JoyMouseService
adb shell settings put secure accessibility_enabled 1
sleep 4
adb shell am start -W -n "$L" --ez demo true --es phonedemo ring --es show home $EXTRA > /dev/null
          shot 20e-samtalevindu 4
# Telefonkortet slik legg på-knappen på rattet viser det over andre apper
adb shell am start -W -n "$L" --ez demo true --es phonedemo none --ez phonewindow true --es show home $EXTRA > /dev/null
          shot 20j-telefonkort 5
adb shell input tap 20 700; sleep 1
adb shell am start -W -n "$L" --ez demo true --es phonedemo none --es show home $EXTRA > /dev/null
# Meldingskortet (tre meldinger, én av dem gammel): kortet, og samtalen slik «Open» viser den
adb shell am start -W -n "$L" --ez demo true --es phonedemo message --es show home $EXTRA > /dev/null
          shot 20m-meldingskort 3
adb shell am start -W -n "$L" --ez demo true --es conv sms:90000000 --es show messages $EXTRA > /dev/null
          shot 20n-melding-aapnet 3
# «Noe er feil» (PLAN 2.13): to raske trykk på Legg på → fartsskiltet → første valg → bekreftelsen, og så musikk uten at noe velges
if [ "$W" = 1920 ]; then
  mark() { adb shell am start -W -n "$L" --ez demo true --es phonedemo none --ez markdemo true --es show home $EXTRA > /dev/null; }
  mark; shot 26a-noe-er-feil 4
  adb shell input tap 260 298; shot 26b-noe-er-feil-skilt 1
  # Bekreftelsen står i 1,5 s: tre bilder på rad tatt inne i emulatoren, så ett av dem treffer uansett hvor treg den er
  adb shell 'input tap 213 298; for i in 1 2 3; do sleep 0.3; screencap -p /data/local/tmp/merke$i.png; done'
  for i in 1 2 3; do adb pull /data/local/tmp/merke$i.png "$OUT/$SIM$TAG-26c-noe-er-feil-lagret-$i.png" > /dev/null; done
  sleep 2; mark; sleep 4
  adb shell input tap 726 298; shot 26d-noe-er-feil-musikk 1
  sleep 14
fi
adb shell am start -W -n "$L" --ez demo true --es phonedemo none --es show home $EXTRA > /dev/null
adb shell am start -W -n "$L" --ez demo true --ez mousedemo true --es show home $EXTRA > /dev/null; sleep 3
for d in 128:20f-dor-forer 80:20g-dor-hoyre 8:20h-bagasje; do   # førerdør, begge på høyre side, bagasjeluka
  adb shell am start -W -n "$L" --ez demo true --ei doordemo 0 --es show home $EXTRA > /dev/null
  adb shell am start -W -n "$L" --ez demo true --ei doordemo ${d%%:*} --es show home $EXTRA > /dev/null
  shot ${d#*:} 3
done
# Samme varsel under rygging: bare en smal stripe øverst
adb shell am start -W -n "$L" --ez demo true --ei doordemo 0 --es show home $EXTRA > /dev/null
adb shell am start -W -n "$L" --ez demo true --ei doordemo 136 --ez doorrev true --es show home $EXTRA > /dev/null
          shot 20i-dor-rygging 3
# Batteri og vær i hver størrelse (skal stå på høyde med snarveiene)
adb shell am start -W -n "$L" --ez demo true --ei doordemo 0 --es show home $EXTRA > /dev/null
adb shell am start -W -n "$L" --ez demo true --ei topstatus 2 --ei topstyle 1 --es show home $EXTRA > /dev/null
shot 20k-status-kant 2
for z in 0 2 1; do
  adb shell am start -W -n "$L" --ez demo true --ei topstatus $z --es show home $EXTRA > /dev/null
  shot 20j-status-$z 2
done
# Musepekeren like ved en knapp: ingen ramme rundt knappen lenger
adb shell am start -W -n "$L" --ez demo true --ez mousedemo true --ei dotx 870 --ei doty 282 --es show home $EXTRA > /dev/null
          shot 24a-musa-ved-knapp 4
# En app som åpnes skjult bak CarLink: bildet skal vise CarLink, ikke appen (Innstillinger)
adb shell am start -W -n "$L" --ez demo true --es hidedemo com.android.settings --es show home $EXTRA > /dev/null
shot 23a-skjult-app 6
adb shell dumpsys activity activities | grep -m1 mResumedActivity > "$OUT/skjult-app.txt"
adb shell am start -W -n "$L" --ez demo true --es show home $EXTRA > /dev/null; shot 23b-etter-skjult-app 3
# Hjemmeskjermen ved bilstart når innstillingene lå åpne (PLAN 2.23): bare på samme Android som bilskjermen
[ "$SIM" = "bil-android9" ] && bash tools/sjekk-hjem-start.sh "$OUT/logcat-stream.txt" "$OUT/hjem-start.txt" "$OUT/HJEMSTART-FEIL-$SIM$TAG.txt" "$OUT/HJEMSTART-SYSTEMLOGG-$SIM$TAG.txt"
# Pilboksen med eierens tekststørrelse (Large) og lang veitekst: hele linjer, ingenting kuttet (PLAN 2.16)
adb shell am start -W -n "$L" --ez demo true --ef uiscale 1.15 --ei signpos 3 --ei signsize 2 --ez navlong true --es show nav $EXTRA > /dev/null
shot 25-pilboks-stor-skrift 5
# Utseendet «Showroom»: egne bilder og minnemåling, etter alle stegene i Classic (bare på bilskjermens mål)
CLASSIC="$OUT/logcat-stream.txt"
if [ "$W" = 1920 ] && [ "$H" = 720 ]; then CLASSIC="$OUT/logcat-classic.txt"; . tools/sim-showroom.sh; fi
# CarLink Diagnose: batterifanen med oppdiktede tall
if [ -f ut/CarLink-Diagnose.apk ]; then
  adb install -r -g ut/CarLink-Diagnose.apk
  adb shell am start -W -n no.carlink.diagnose/no.carlink.diagnose.DiagnoseActivity --ez demo true --ei tab 7 > /dev/null
  shot 22a-diagnose-batteri 5
  adb shell input swipe $((W/2)) $((H*8/10)) $((W/2)) $((H*2/10)) 600; shot 22b-diagnose-batteri 2
  adb shell input swipe $((W/2)) $((H*8/10)) $((W/2)) $((H*2/10)) 600; shot 22c-diagnose-batteri 2
fi
adb logcat -d > "$OUT/logcat.txt"
{
  echo "CarLink – simuleringsrapport ($SIM)"
  echo "==============================="
  echo; echo "Krasj i CarLink:"
  grep -A 30 "FATAL EXCEPTION" "$OUT/logcat.txt" | grep -B3 -A30 "carlink" | head -60 || true
  echo; echo "ANR (appen svarer ikke):"; grep -E "ANR in no.carlink" "$OUT/logcat.txt" || echo "  ingen"
  echo; echo "Bildeflyt på hjemmeskjermen i 15 s:"
  grep -E "Total frames rendered|Janky frames|50th percentile|90th percentile|99th percentile" "$OUT/grafikk.txt" | head -6
  echo; echo "Flyt: åpne/lukke app-oversikten 4 ganger:"
  grep -E "Total frames rendered|Janky frames:|50th percentile|90th percentile|50th gpu|90th gpu" "$OUT/grafikk-oversikt.txt" | head -6
  echo; echo "Flyt: dra skillelinjen i delt skjerm 6 ganger:"
  grep -E "Total frames rendered|Janky frames:|50th percentile|90th percentile|50th gpu|90th gpu" "$OUT/grafikk-dra.txt" | head -6
  echo; echo "Trykk på pilboksen:"; cat "$OUT/pilboks.txt" 2>/dev/null
  echo; echo "CPU (hjemmeskjerm med demo, programvaregrafikk i emulator):"; cat "$OUT/cpu.txt"
  echo; echo "Minne (TOTAL PSS i kB):"
  echo -n "  bilskjerm: "; grep -m1 "TOTAL PSS" "$OUT/minne-bilskjerm.txt" || true
  [ -f "$OUT/minne-telefon.txt" ] && { echo -n "  telefon:   "; grep -m1 "TOTAL PSS" "$OUT/minne-telefon.txt"; }
  echo; echo "App skjult bak CarLink (skal være Innstillinger):"; cat "$OUT/skjult-app.txt" 2>/dev/null
  [ -f "$OUT/hjem-start.txt" ] && { echo; cat "$OUT/hjem-start.txt"; }
  echo; bash tools/sjekk-meldingskort.sh "$CLASSIC" "$OUT/MELDINGSKORT-FEIL-$SIM$TAG.txt"
  [ "$W" = 1920 ] && { echo; bash tools/sjekk-noe-er-feil.sh valg "$CLASSIC" "$OUT/NOEERFEIL-FEIL-$SIM$TAG.txt"; }
  [ -f "$OUT/minne-utseende.txt" ] && { echo; bash tools/sjekk-showroom.sh "$OUT/logcat-showroom.txt" "$OUT/SHOWROOM-FEIL-$SIM$TAG.txt" "$OUT/ro-CLASSIC.txt" "$OUT/ro-SHOWROOM.txt"; echo; bash tools/sjekk-classic-meny.sh "$OUT/logcat-classic-meny.txt" "$OUT/SHOWROOM-FEIL-$SIM$TAG.txt" "$OUT/ro-CLASSIC.txt" "$OUT/ro-NEW.txt"; echo; cat "$OUT/minne-utseende.txt"; }
  echo; echo "Skjermskalering:"; cat "$OUT/ui.txt" 2>/dev/null | tail -6
  echo; echo "APK-størrelser:"; ls -l ut/*.apk | awk '{printf "  %s  %.1f MB\n", $9, $5/1048576}'
  echo; cat "$OUT/tunnel-rapport.txt" 2>/dev/null
} > "$OUT/RAPPORT-$SIM$TAG.txt"
cat "$OUT/RAPPORT-$SIM$TAG.txt"
tail -400 "$OUT/logcat-stream.txt" > "$OUT/LOGG-SISTE-$SIM$TAG.txt" 2>/dev/null
if grep -A3 "FATAL EXCEPTION" "$OUT/logcat.txt" | grep -q carlink; then echo "KRASJ FUNNET" > "$OUT/KRASJ-$SIM$TAG.txt"; fi
# Helt til slutt (adb startes på nytt): CarLinks egen logg. Linjene om veidata tas vare på, så en rød tunneltest kan forklares. Bare i emulatoren
adb root > /dev/null 2>&1; timeout 30 "$ADB_BIN" wait-for-device
EGEN=$(mktemp)      # selve loggen legges ikke ved
for i in 1 2 3 4 5; do adb shell 'cat /data/data/no.carlink.launcher/files/logs/*' 2>/dev/null > "$EGEN"; grep -aq "look: " "$EGEN" && break; sleep 2; done
grep -aiE "download|could not check|road data" "$EGEN" | head -60 > "$OUT/veidata-$SIM$TAG.txt"
if [ -n "${SHOWROOM_FRA+x}" ]; then
  { echo; bash tools/sjekk-lydbolge.sh "$EGEN" "$SHOWROOM_FRA" "$SHOWROOM_TIL" 5 "$OUT/logcat-showroom.txt" "$OUT/lydbolge-$SIM$TAG.txt" "$OUT/SHOWROOM-FEIL-$SIM$TAG.txt"; } | tee -a "$OUT/RAPPORT-$SIM$TAG.txt"
fi
rm -f "$EGEN"
exit 0

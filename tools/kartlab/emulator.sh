#!/usr/bin/env bash
# Bare laboratoriet: prøver kartvinduet (KartLab.kt) på Android 9-emulatoren. Hjelperen startes med adb-root her, i bilen med su.
set -u
mkdir -p sim; R=sim/rapport.txt; : > "$R"
say() { echo "$*" | tee -a "$R"; }
PKG=no.carlink.launcher; ACT=$PKG/no.carlink.KartLabActivity
adb root > /dev/null; sleep 4; adb wait-for-device
if [ "${LABDEL:-}" != uten ]; then
  # Emulatoren mangler egenskapen vanlige enheter har i handheld_core_hardware.xml. Slås på bare i denne engangs-emulatoren.
  adb shell 'D=/data/local/tmp/perm; cp -a /system/etc/permissions $D && echo "<permissions><feature name=\"android.software.activities_on_secondary_displays\" /></permissions>" > $D/lab.xml && chmod 644 $D/lab.xml && chcon -R u:object_r:system_file:s0 $D && mount -o bind $D /system/etc/permissions; setprop sys.boot_completed 0; stop; sleep 2; start'
  for i in $(seq 1 90); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 1; done; sleep 8
fi
adb shell wm density 160
say "== skjermen"
adb shell 'getprop ro.build.fingerprint; getenforce; pm list features | grep -iE "secondary|freeform|multi"; wm size; wm density; dumpsys package com.google.android.apps.maps | grep -m2 -E "versionName|targetSdk"; ls -l /system/xbin/su' | tee -a "$R"
adb install -r -g ut/CarLink-bilskjerm.apk | tee -a "$R"
adb shell cmd package set-home-activity $PKG/no.carlink.ReceiverActivity | tee -a "$R"; adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; adb shell settings put system screen_off_timeout 1800000
applog() { adb shell "cat /data/data/$PKG/files/logs/* 2>/dev/null" | tr -d '\r' | grep -a 'mapwindow'; }
shot() { adb exec-out screencap -p > "sim/$1.png"; }
btn() { applog | grep 'buttons:' | tail -1 | grep -oE "$1=[0-9]+,[0-9]+" | cut -d= -f2 | tr ',' ' '; }
press() { local p; p=$(btn "$1"); say "-- trykker $1 ($p)"; adb shell input tap $p; }
state() { say "-- $1: skjermer: $(adb shell dumpsys display | grep -c 'mDisplayId=') · fokus: $(adb shell dumpsys activity activities | grep -m1 mFocusedStack | tr -d '\r') · øverst: $(adb shell dumpsys activity activities | grep mResumedActivity | tr -s ' ' | tr -d '\r' | tr '\n' '|')"; say "   vindu: $(adb shell dumpsys window | grep mCurrentFocus | tr -d '\r' | tr '\n' '|')"; }
helper() {
  APK=$(adb shell pm path $PKG | head -1 | tr -d '\r' | cut -d: -f2)
  adb shell "CLASSPATH=$APK exec app_process /system/bin no.carlink.MapHelper" >> "sim/hjelper-$1.txt" 2>&1 &
}
# Vent til CarLinks logg har fått én linje til av typen $1 (høyst $2 s) – ingen faste, lange pauser
antall() { applog | grep -cE "$1"; }
vent() { local n=$1 k=$2 i; for i in $(seq 1 $((k*2))); do [ "$(antall "$3")" -gt "$n" ] && return 0; sleep 0.5; done; say "   (ventet $k s på «$3» uten svar)"; return 1; }
pid() { adb shell pidof "$APP" | tr -d '\r'; }
hendelser() { adb logcat -b events -d | grep -E 'am_(pause|resume|focused|set_resumed|on_paused|on_resume|relaunch|destroy|finish)' | cut -c1-170 | tail -25 | tee -a "$R"; adb logcat -b events -c; }
apne() {
  local n; n=$(antall 'maps-launched'); timeout 30 adb shell am start -W -n $ACT --es app "$APP" | grep -E 'Status|Error' | tee -a "$R"
  [ "${1:-}" = igjen ] || { sleep 1; helper "$DEL"; }
  vent "$n" 40 'maps-launched'; sleep 4
}
bredde() { local n; n=$(antall ' resized'); press Width; vent "$n" 10 ' resized'; sleep 2; shot "$1"; state "$1"; }
trykk() {
  local n
  adb logcat -b events -c; P0=$(pid)
  adb shell input tap 1212 68; sleep 6      # «Skip» på Maps' velkomstside
  adb shell input tap 600 60; sleep 3; shot 2-trykk; state "etter trykk"
  adb shell input swipe 900 500 700 250 800; sleep 3; shot 3-dra; state "etter dra"
  adb shell input tap 1700 150; sleep 2; state "etter trykk på musikkortet"
  say "hendelser under trykk, dra og trykk på kortet:"; hendelser
  bredde 4-936; bredde 5-1888; bredde 6-1240
  say "hendelser under breddebytte:"; hendelser
  adb shell input keyevent 4; sleep 3; shot 7-tilbake; state "Tilbake én gang"
  adb shell input keyevent 4; sleep 4; shot 8-tilbake; state "Tilbake to ganger"
  # Settings-søket med tastatur mister fokus ved breddebytte (Android 9). Close skal virke likevel.
  if applog | tail -1 | grep -q 'trial ended'; then say "Tilbake førte ut"; else n=$(antall 'trial closed'); press Close; vent "$n" 8 'trial closed'; sleep 2; shot 9-close; state "Close etter Tilbake"; fi
  say "hjelper igjen: $(adb shell ps -A -o PID,USER,ARGS | grep -c '[M]apHelper')"
  say "prosess før $P0, etter $(pid)"
  adb shell dumpsys gfxinfo "$APP" | grep -E 'Total frames|Janky|percentile' | tr -d '\r' | tee -a "$R"
}
utinn() {
  P0=$(pid); press "Full Maps"; sleep 4; shot 2-full; state fullskjerm
  apne igjen; shot 3-tilbake; state "tilbake i feltet"
  adb shell am start -n $ACT --es app "$APP" > /dev/null; sleep 4; state "åpnet mens den alt vises (Maps skal ha fokus)"
  adb shell input keyevent 3; sleep 3; shot 4-hjem; state Hjem
  apne igjen; shot 5-inn-igjen; state "inn igjen"
  say "minne: $(adb shell dumpsys meminfo $PKG | grep -m1 TOTAL | tr -d '\r') | app: $(adb shell dumpsys meminfo "$APP" | grep -m1 TOTAL | tr -d '\r')"
  local n; n=$(antall 'trial closed'); press Close; vent "$n" 8 'trial closed'; sleep 2; shot 6-lukket; state lukket
  say "prosess før $P0, etter $(pid) · hjelper igjen: $(adb shell ps -A -o PID,USER,ARGS | grep -c '[M]apHelper')"
}
stopp() {
  adb shell am force-stop $PKG; sleep 3; shot 2-stoppet; state "CarLink tvangsstoppet"
  say "hjelper igjen: $(adb shell ps -A -o PID,USER,ARGS | grep -c '[M]apHelper')"
}
uten() { say "egenskapen mangler: hjelperen skal ikke ha noe å gjøre"; }
APP=${LABAPP:?}; DEL=${LABDEL:?}
say "######## $DEL med $APP"
if adb shell pm path "$APP" | grep -q package; then
  adb logcat -c; adb logcat -b events -c
  if [ "$DEL" = uten ]; then adb shell am start -W -n $ACT --es app "$APP" > /dev/null; sleep 5; else apne; fi
  shot 1-1240; state åpnet
  $DEL
else say "$APP finnes ikke i emulatoren"; fi
adb logcat -d > sim/system.txt
say ""; say "######## CarLinks logg"; sleep 3; applog >> "$R"
say "######## feil i systemloggen"; grep -hE 'FATAL|avc: .*(su|shell|carlink)|MapHelper|ANR in|Permission Denial' sim/system.txt | cut -c1-220 | sort -k6 | uniq -c -f5 | head -30 >> "$R"
cat sim/hjelper-*.txt >> "$R"
exit 0

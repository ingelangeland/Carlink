#!/system/bin/sh
# LABORATORIUM 5 (bare emulator): rettelsen selv. Appen gjør alt; skriptet lager bare låsen og ser på. Ekte root-kode via en liten su-bro.
. /data/local/tmp/felles.sh
B=$P/no.carlink.BackupMouse
LOGG() { ls -t /data/data/$P/files/logs/* 2>/dev/null | head -1; }
linjer() { grep -E "joystick: (mouse|Android does not|both|backup mouse)|carlink.launcher started" $(LOGG) | tail -n ${1:-8} | cut -c7-190 | sed 's/^/      /'; }
b2() { dumpsys accessibility | grep -c "Service.label=CarLink joystick (backup)"; }
b1() { dumpsys accessibility | grep "Service.label=CarLink joystick" | grep -vc "(backup)"; }
mus() { echo "vanlig=$(dumpsys accessibility | grep -o 'Service.label=CarLink joystick,' | wc -l) reserve=$(dumpsys accessibility | grep -o 'Service.label=CarLink joystick (backup)' | wc -l)"; }
noen() { dumpsys accessibility | grep -c "Service.label=CarLink joystick"; }
ventmus() { s0=$(date +%s); while [ $(($(date +%s)-s0)) -lt $1 ]; do [ "$(noen)" -gt 0 ] && { echo "$(($(date +%s)-s0)) s"; return 0; }; sleep 1; done; echo "ALDRI ($1 s)"; return 1; }
# Bilens lytter starter CarLink igjen etter et stopp; i emulatoren gjør vi det med å åpne CarLink
apne() { am start -n $P/no.carlink.ReceiverActivity >/dev/null 2>&1; }
omstart() { stop; sleep 2; start; j=0; while ! pidof com.android.systemui >/dev/null || ! dumpsys accessibility 2>/dev/null | grep -q "User state"; do sleep 1; j=$((j+1)); [ $j -gt 90 ] && break; done; sleep 10; settings put global boot_count $(($(settings get global boot_count)+1)); }
las() { k=0; while [ $k -lt 10 ]; do settings put secure enabled_accessibility_services $1; settings put secure accessibility_enabled 1; pm install -r $APK >/dev/null 2>&1; waitproc; am force-stop $P; sleep 1; k=$((k+1)); dumpsys activity services | grep ConnectionRecord | grep -q "DEAD.*${1##*.}" && return 0; done; say "  fikk ikke låst"; return 1; }
say "su-bro: $(echo 'id; exit' | su -c sh | head -1)"
if [ "$DEL" = 1 ]; then
say "=== 1. vanlig start: ingenting av opptrappingen"
for n in 1 2 3 4 5; do am force-stop $P; sleep 1; apne; say "  start $n: mus etter $(ventmus 40) · $(mus)"; sleep 2; done; sleep 12; linjer 12
[ "$(noen)" -gt 0 ] || { say "musa kommer ikke ved vanlig start – oppsettet virker ikke, stopper"; exit 1; }
say "=== 2. låst, fem ganger: kommer musa av seg selv?"
for n in 1 2 3 4 5; do las $A; apne; say "  $n: mus etter $(ventmus 60) · $(mus)"; linjer 5; am force-stop $P; sleep 1; apne; say "     neste vanlige start i samme oppstart: $(ventmus 40) · $(mus)"; omstart; apne; say "     etter omstart av Android: $(ventmus 40) · $(mus) · linjer i Androids liste $(cmd package query-services --brief -a android.accessibilityservice.AccessibilityService | grep -c carlink)"; sleep 11; say "     10 s senere: linjer $(cmd package query-services --brief -a android.accessibilityservice.AccessibilityService | grep -c carlink)"; [ $(date +%s) -gt $END ] && break; done
say "=== 3. stopp midt i hvert steg (låst fra før)"
for t in 3 12 16 21 24; do las $A; apne; sleep $t; am force-stop $P; sleep 1; apne; say "  stoppet etter $t s, startet igjen: mus etter $(ventmus 60) · $(mus)"; omstart; done
else
apne; ventmus 40; [ "$(noen)" -gt 0 ] || { say "musa kommer ikke ved vanlig start – stopper"; exit 1; }
say "=== 4. bilen av (skjermen mørk) midt i"; las $A; apne; sleep 6; input keyevent 223; sleep 40; say "  40 s mørkt: $(mus)"; linjer 4; input keyevent 224; input keyevent 82; say "  lyst igjen: mus etter $(ventmus 90) · $(mus)"; linjer 5
say "=== 5. begge låst"; las $B; apne; say "  mus: $(ventmus 60)"; linjer 7; c1=$(grep -c "" $(LOGG)); sleep 30; apne; sleep 6; say "  musemeldinger når CarLink vises etter at den ga seg: $(tail -n +$((c1+1)) $(LOGG) | grep -c 'joystick: mouse')"
input keyevent 223; sleep 4; input keyevent 224; input keyevent 82; sleep 12; say "  skjermen av og på (som når bilen slås på), ennå låst:"; linjer 3
say "=== 5b. ga opp, og så går det an igjen: kommer musa når bilen slås på?"; omstart; settings put secure enabled_accessibility_services '""'; mv /system/xbin/su /system/xbin/su.borte; am force-stop $P; sleep 1; apne; j=0; while [ $j -lt 320 ] && ! grep -a "carlink.launcher started\|STILL MISSING" $(LOGG) | tail -1 | grep -q STILL; do sleep 2; j=$((j+2)); done; say "  uten root ga den opp etter ca. $j s · $(mus)"; mv /system/xbin/su.borte /system/xbin/su; apne; sleep 8; say "  root tilbake, CarLink vist, ingen bilstart: $(mus)"
input keyevent 223; sleep 4; input keyevent 224; input keyevent 82; say "  bilen på: mus etter $(ventmus 40) · $(mus)"; linjer 4
say "=== 6. den vanlige kommer mens reserven er i gang"; omstart; apne; ventmus 40 >/dev/null; las $A; apne; ventmus 60 >/dev/null; say "  før: $(mus)"; omstart; settings put secure enabled_accessibility_services $B:$A; apne; sleep 25; say "  begge i lista etter omstart: $(mus) · lista $(settings get secure enabled_accessibility_services)"; linjer 6
fi
grep -hE "FATAL|AndroidRuntime: java" /data/local/tmp/krasj 2>/dev/null | head; logcat -d -b crash | grep -A6 "$P" | head -20
say FERDIG5

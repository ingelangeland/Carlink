#!/system/bin/sh
# LABORATORIUM 7 (bare emulator): låst fem ganger. CarLink får stå urørt i 30 s etter at musa kom, så CarLinks egne linjer blir lagret.
. /data/local/tmp/felles.sh
LOGG() { ls -t /data/data/$P/files/logs/* | head -1; }
tj() { dumpsys accessibility | grep -o "Service.label=CarLink joystick[^,]*" | tr '\n' ';'; }
apne() { am start -n $P/no.carlink.ReceiverActivity >/dev/null 2>&1; }
omstart() { settings put secure enabled_accessibility_services ""; stop; sleep 2; start; j=0; while ! pidof com.android.systemui >/dev/null || ! dumpsys accessibility 2>/dev/null | grep -q "User state"; do sleep 1; j=$((j+1)); [ $j -gt 90 ] && break; done; sleep 10; settings put global boot_count $(($(settings get global boot_count)+1)); }
dod() { dumpsys activity services | grep ConnectionRecord | grep "DEAD.*JoyMouseService"; }
las() { k=0; while [ $k -lt 12 ]; do am force-stop $P; settings put secure enabled_accessibility_services ""; sleep 1; settings put secure enabled_accessibility_services $A; settings put secure accessibility_enabled 1; waitproc; am force-stop $P; sleep 2; k=$((k+1)); [ -n "$(dod)" ] && return 0; done; return 1; }
for n in 1 2 3 4 5; do
  las && say "=== $n: LÅST. $(dod | tr -s ' ')" || say "=== $n: ikke merket låst"
  apne; s0=$(date +%s); sleep 2; p1=$(pidof $P | cut -d' ' -f1); say "CarLink startet, prosess $p1"; f=""
  while [ $(($(date +%s)-s0)) -lt 60 ]; do t=$(tj); [ "$t" != "$f" ] && { say "dumpsys: tjenester «$t»"; f="$t"; }; [ -n "$t" ] && break; sleep 1; done
  sleep 30; say "30 s senere: tjenester «$(tj)», prosess $(pidof $P | cut -d' ' -f1) (startet: $p1)"
  awk '/--- no.carlink.launcher started/{b=""} {b=b $0 "\n"} END{printf "%s",b}' $(LOGG) | grep -E "launcher started|joystick( WARN)?: (mouse|Android does|using|the screen|both)" | cut -c7-200 | sed 's/^/    /'
  omstart
done
say FERDIG7

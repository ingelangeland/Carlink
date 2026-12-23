#!/system/bin/sh
# LABORATORIUM 3 (bare emulator): reservemusa avslått i manifestet, slått på av appen selv.
. /data/local/tmp/felles.sh
B=$P/no.carlink.BackupMouse; OLD=/data/local/tmp/old.apk
friskstart() { stop; sleep 2; start; i=0; while ! pidof com.android.systemui >/dev/null || ! dumpsys accessibility 2>/dev/null | grep -q "User state"; do sleep 1; i=$((i+1)); [ $i -gt 90 ] && break; done; sleep 10; }
res() { am broadcast -f 0x20 -n $P/no.carlink.LabReceiver --es c $1 >/dev/null; sleep 1; }
synlig() { cmd package query-services --brief -a android.accessibilityservice.AccessibilityService | grep -c "carlink"; }
til() { settings put secure enabled_accessibility_services $1; settings put secure accessibility_enabled 1; }
vent2() { i=0; while [ $i -lt $1 ]; do [ "$(bound2)" = 1 ] && { echo "$i s"; return 0; }; sleep 1; i=$((i+1)); done; echo "aldri ($1 s)"; return 1; }
las() { k=0; while [ $k -lt 8 ]; do on; pm install -r $APK >/dev/null 2>&1; waitproc; am force-stop $P; sleep 3; locked && return 0; k=$((k+1)); done; return 1; }
healthy; say "1. frisk: første=$(bound), CarLink-linjer i Androids liste: $(synlig)"
las; say "2. første låst: $(state)"
p1=$(pidof $P); res enable; p2=$(pidof $P); say "   reserven slått på av appen selv: prosess $p1 → $p2 (likt = CarLink stoppet ikke), linjer: $(synlig)"
off; sleep 1; til $B; say "   reserven tilkoblet etter $(vent2 12) · første=$(bound) andre=$(bound2)"
for n in 1 2 3 4 5; do am force-stop $P; sleep 4; e=$(settings get secure enabled_accessibility_services); a=$(bound2); til $B; say "3. vanlig stopp $n: lista «$e», kom selv=$a, etter ny innstilling $(vent2 10)"; done
say "4. lås reserven også"; k=0; while [ $k -lt 8 ]; do til $B; pm install -r $APK >/dev/null 2>&1; waitproc; am force-stop $P; sleep 3; off; sleep 1; til $B; [ "$(vent2 8)" = "aldri (8 s)" ] && break; k=$((k+1)); done
vent2 5 >/dev/null || { off; sleep 1; on; waitb 8; say "   BEGGE LÅST: første=$(bound) andre=$(bound2) · død: $(dumpsys activity services | grep ConnectionRecord | grep -E 'DEAD.*(JoyMouse|BackupMouse)' | grep -oE 'JoyMouseService|BackupMouse' | sort -u | tr '\n' ' ')"; }
off; sleep 1; til $B; friskstart; say "5. omstart av Android med reserven i lista: kom selv: $(vent2 20)"
off; sleep 1; res disable; on; waitb 10; say "   tilbake til vanlig mus: første=$(bound) andre=$(bound2), linjer: $(synlig)"
res enable; til "$A:$B"; sleep 6; say "6. begge i lista samtidig: første=$(bound) andre=$(bound2)"
off; sleep 1; res disable; on; waitb 10; las; res enable; off; sleep 1; til $B; vent2 10 >/dev/null; say "7. gå tilbake til 3.9.0 mens reserven brukes: første=$(bound) andre=$(bound2)"
pm install -r -d $OLD; sleep 6; say "   lista etter installasjonen: $(settings get secure enabled_accessibility_services)"
gammel() { cur=$(settings get secure enabled_accessibility_services | sed "s#$A##g; s#::#:#g; s#^:##; s#:\$##"); if [ -z "$cur" ] || [ "$cur" = "null" ]; then settings put secure enabled_accessibility_services $A; else settings put secure enabled_accessibility_services "$cur"; sleep 0.3; settings put secure enabled_accessibility_services "$cur:$A"; fi; settings put secure accessibility_enabled 1; }
gammel; waitb 10; say "   3.9.0 sin egen «re-enabled»: første=$(bound) · $(state)"
friskstart; gammel; waitb 15; say "   etter omstart av Android: første=$(bound) · $(state)"
pm install -r $APK >/dev/null 2>&1; sleep 6; gammel; waitb 10; say "   ny versjon inn igjen: første=$(bound) andre=$(bound2) linjer $(synlig)"
say FERDIG3

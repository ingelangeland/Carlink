#!/system/bin/sh
# LABORATORIUM (bare emulator, Android 9): gjenskaper at Android «låser» musetjenesten, og prøver hva som løser det.
P=no.carlink.launcher; A=$P/no.carlink.JoyMouseService; B=$P/no.carlink.JoyMouseService2; APK=/data/local/tmp/l.apk
say() { echo "$(date +%H:%M:%S) $*"; }
bound() { dumpsys accessibility | grep -c "Service.label=CarLink joystick"; }
bound2() { dumpsys accessibility | grep -c "Service.label=CarLink second"; }
conn() { dumpsys activity services $A 2>/dev/null | grep -c "ConnectionRecord"; }
dead() { dumpsys activity services 2>/dev/null | grep "ConnectionRecord" | grep -c "DEAD.*JoyMouseService"; }
state() { echo "bundet=$(bound) koblinger=$(conn) død=$(dead) prosess=$(pidof $P || echo ingen) på=$(settings get secure enabled_accessibility_services)"; }
off() { settings put secure enabled_accessibility_services '""'; }
on() { settings put secure enabled_accessibility_services $A; settings put secure accessibility_enabled 1; }
waitb() { i=0; while [ $i -lt $1 ]; do [ "$(bound)" = 1 ] && return 0; sleep 1; i=$((i+1)); done; return 1; }
# En vanlig, ekte av/på som MÅ virke når ingenting er låst
healthy() { off; sleep 1; on; waitb 12; }
waitproc() { n=0; while [ -z "$(pidof $P)" ] && [ $n -lt 200 ]; do sleep 0.02; n=$((n+1)); done; }
locked() { off; sleep 1; on; if waitb 8; then return 1; fi; return 0; }
# A = som i bilen: installer, stopp midt i oppstarten. B = slå på tjenesten, stopp midt i tilkoblingen.
try() {
  case $1 in
    A) on; pm install -r $APK >/dev/null 2>&1; waitproc; sleep $2; am force-stop $P ;;
    B) am force-stop $P; off; sleep 1; on; waitproc; sleep $2; am force-stop $P ;;
    C) am force-stop $P; off; sleep 1; on; sleep $2; am force-stop $P ;;
  esac
}
TRIES=0
lock() {   # prøver til den er låst; skriver hvor mange forsøk
  for round in 1 2 3 4 5 6; do for d in 0 0.05 0.1 0.15 0.2 0.3 0.45; do for m in $MODES; do
    TRIES=$((TRIES+1)); try $m $d
    if locked; then sleep 6; if [ "$(bound)" = 0 ]; then say "LÅST: måte $m, stopp $d s etter, forsøk $TRIES · $(state)"; return 0; fi; fi
  done; done; [ $(date +%s) -gt $END ] && return 1; done; return 1
}
cure() {   # navn, og funksjonen som prøves
  if [ "$(bound)" = 1 ]; then lock || { say "fikk ikke låst igjen – hopper over $1"; return; }; fi
  $1; if waitb 12; then r="LØST"; else r="fortsatt låst"; fi; say "KUR $1: $r · $(state)"
}
k0_vent20() { sleep 20; }
k1_av_paa_03() { off; sleep 0.3; on; }
k2_av_vent_til_sluppet() { off; i=0; while [ "$(conn)" != 0 ] && [ $i -lt 15 ]; do sleep 1; i=$((i+1)); done; say "  Android slapp etter $i s (15 = aldri), koblinger=$(conn)"; on; }
k3_hovedbryter() { off; settings put secure accessibility_enabled 0; sleep 2; on; }
k4_drep_prosess() { kill -9 $(pidof $P) 2>/dev/null; sleep 2; off; sleep 1; on; }
k5_rolig_force_stop() { am force-stop $P; sleep 3; on; }
k6_komponent_av_paa() { off; pm disable $A; sleep 2; pm enable $A; sleep 1; on; }
k7_komponent_av_paa_uten_off() { pm disable $A; sleep 2; pm enable $A; sleep 1; on; }
k8_installer_paa_nytt() { on; pm install -r $APK >/dev/null 2>&1; sleep 5; on; }
END=$(($(date +%s)+${LIMIT:-900}))
say "Android $(getprop ro.build.version.release), $(getprop ro.product.model), $(id | cut -c1-20)"
cmd notification allow_listener $P/no.carlink.MediaListener
healthy && say "FRISK FRA START: $(state)" || { say "tjenesten kobles ikke til i det hele tatt: $(state)"; exit 1; }
say "=== a) gjenskape"; MODES="A B C"
if lock; then
  logcat -d -b events,system -v time | grep -E "JoyMouse|am_(kill|proc_start).*carlink|pkg removed" | tail -12
  dumpsys activity services $A | head -12
  say "=== b) hva løser den?"
  for k in k0_vent20 k1_av_paa_03 k2_av_vent_til_sluppet k3_hovedbryter k4_drep_prosess k5_rolig_force_stop k6_komponent_av_paa k7_komponent_av_paa_uten_off k8_installer_paa_nytt; do cure $k; done
  [ "$(bound)" = 1 ] && lock
  say "=== annet tjenestenavn mens den første er låst: $(state)"
  settings put secure enabled_accessibility_services $B; i=0; while [ "$(bound2)" = 0 ] && [ $i -lt 12 ]; do sleep 1; i=$((i+1)); done
  say "KUR annet_navn: $([ "$(bound2)" = 1 ] && echo "LØST etter $i s" || echo "fortsatt låst") · bundet2=$(bound2) $(state)"
else say "IKKE GJENSKAPT på $TRIES forsøk"; fi
say "FERDIG"

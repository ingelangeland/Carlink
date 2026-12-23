#!/system/bin/sh
# LABORATORIUM 2 (bare emulator): hvor lett oppstår låsen, og er byttet til et annet tjenestenavn trygt?
. /data/local/tmp/felles.sh
friskstart() { stop; sleep 2; start; i=0; while [ "$(getprop sys.boot_completed)" != 1 ] || ! dumpsys accessibility >/dev/null 2>&1 || ! pidof com.android.systemui >/dev/null; do sleep 1; i=$((i+1)); [ $i -gt 90 ] && break; done; sleep 8; off; sleep 1; on; waitb 25 || say "  ADVARSEL: ikke frisk etter omstart av Android: $(state)"; }
rate() { # navn, måte, stopptider
  navn=$1; m=$2; shift 2; n=0; l=0
  for d in "$@"; do [ $(date +%s) -gt $END ] && break; n=$((n+1)); try $m $d; sleep 3; on; if ! waitb 6 && locked; then l=$((l+1)); say "  $navn: låst ved $d s"; friskstart; else healthy >/dev/null; fi; done
  say "RATE $navn: $l låst av $n"
}
tryX() { :; }
try() { case $1 in
  A) pm install -r $APK >/dev/null 2>&1; waitproc; sleep $2; am force-stop $P ;;
  N) am force-stop $P ;;                                            # vanlig: stoppes mens musa er i gang, starter av seg selv
  R) am force-stop $P; waitproc; sleep $2; am force-stop $P ;;      # to stopp på rad, det andre mens den starter igjen
  I) pm install -r $APK >/dev/null 2>&1 ;;                          # vanlig oppdatering
esac; }
say "tjenester i emulatoren:"; cmd package query-services --brief -a android.accessibilityservice.AccessibilityService | grep / | grep -v carlink | head
healthy; say "start: $(state)"
rate "vanlig stopp" N 0 0 0 0 0 0 0 0 0 0
rate "vanlig oppdatering" I 0 0 0 0 0
rate "to stopp på rad" R 0 0.1 0.2 0.3 0.5 1 2
rate "stopp rett etter installasjon" A 0 0.1 0.2 0.3 0.5 1 2
say "=== bytte fram og tilbake uten lås (bare vår egen del av lista endres)"
TB=$(cmd package query-services --brief -a android.accessibilityservice.AccessibilityService | grep / | grep -v carlink | head -1 | tr -d ' ')
andre() { [ -z "$TB" ] && { echo "ingen"; return; }; dumpsys accessibility | grep -A8 "services:" | grep -o "Service.label=[^,]*" | grep -vc CarLink; }
sett() { settings put secure enabled_accessibility_services "${TB:+$TB:}$1"; settings put secure accessibility_enabled 1; }
sett $A; sleep 5; say "annen tjeneste «$TB»: bundet $(andre) · første=$(bound) andre=$(bound2)"
sett $B; sleep 4; say "byttet til andre: annen tjeneste $(andre) · første=$(bound) andre=$(bound2)"
sett $A; sleep 4; say "tilbake til første: annen tjeneste $(andre) · første=$(bound) andre=$(bound2)"
say "=== lås den første, så bytt mens en annen tjeneste er på"; off; sleep 1; on; waitb 8; k=0
while [ $k -lt 8 ]; do try A 0; sleep 3; if locked; then break; fi; k=$((k+1)); done; say "låst: $(state)"
sett $B; sleep 5; say "byttet: annen tjeneste $(andre) · første=$(bound) andre=$(bound2)"
am force-stop $P; sleep 3; sett $B; sleep 5; say "andre etter vanlig stopp: andre=$(bound2) annen tjeneste $(andre)"
friskstart; say "etter omstart av Android virker den første igjen: første=$(bound) andre=$(bound2)"
say FERDIG2

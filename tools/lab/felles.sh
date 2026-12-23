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
waitproc() { wp=0; while [ -z "$(pidof $P)" ] && [ $wp -lt 200 ]; do sleep 0.02; wp=$((wp+1)); done; }
locked() { off; sleep 1; on; if waitb 8; then return 1; fi; return 0; }
END=$(($(date +%s)+${LIMIT:-900}))

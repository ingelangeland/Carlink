#!/usr/bin/env bash
# Lab: hva gjør «cmd package compile» på Android 9 med CarLink i gang, når den avbrytes, og med profilen i installasjonen (.dm)?
mkdir -p lab-ut; exec > >(tee lab-ut/resultat.txt) 2>&1
P=no.carlink.launcher; M=$P/no.carlink.JoyMouseService; L=$P/no.carlink.ReceiverActivity
say() { echo; echo "### $(date +%H:%M:%S) $*"; }
sh_() { timeout 120 adb shell "$@" | tr -d '\r'; }
st() { sh_ "echo \"  $1: \$(dumpsys package dexopt | grep -A3 '\[$P\]' | grep -o '\[status.*'); odex=\$(ls -l /data/app/$P-*/oat/*/base.odex 2>/dev/null | awk '{print \$5}') cur=\$(stat -c %s /data/misc/profiles/cur/0/$P/primary.prof 2>/dev/null) ref=\$(stat -c %s /data/misc/profiles/ref/$P/primary.prof 2>/dev/null) pid=\$(pidof $P) mus=\$(dumpsys accessibility | grep -c 'Service.label=CarLink joystick') filer=\$(ls /data/app/$P-*/oat/* | tr '\n' ' ')\""; }
inst() { adb install -r -g "ut/$1.apk" | tail -1; }
run() { sh_ "settings put secure enabled_accessibility_services $M; settings put secure accessibility_enabled 1; am start -W -n $L --ez demo true --es show home >/dev/null"; sleep 15; }
starts() { for i in 1 2 3 4 5 6; do sh_ "am force-stop $P; sleep 2; am start -W -n $L --ez demo true --es show home | grep TotalTime" | tr '\n' ' '; sleep 4; done; echo; }
C="cmd package compile -m speed-profile -f $P"
adb root; sleep 3; adb wait-for-device; adb logcat -G 8M
sh_ "settings put global hide_error_dialogs 1; settings put global window_animation_scale 0; input keyevent 82"
# «su -c sh» finnes ikke på emulatoren: en liten stedfortreder sender skriptet til et skall som er root (bare i laben)
relay() {
  adb root; sleep 3; adb wait-for-device; adb remount
  cat > /tmp/su <<'X'
#!/system/bin/sh
d=/data/local/tmp/relay; n=$$; cat > $d/$n.tmp; mv $d/$n.tmp $d/$n.in
while [ ! -f $d/$n.done ]; do sleep 0.1; done; cat $d/$n.out
X
  cat > /tmp/relay.sh <<'X'
d=/data/local/tmp/relay; rm -rf $d; mkdir -p $d; chmod 777 $d; setenforce 0
while true; do for f in $d/*.in; do [ -f "$f" ] || continue; b=${f%.in}; mv $f $b.run; (sh $b.run > $b.out 2>&1; chmod 666 $b.out; touch $b.done; chmod 666 $b.done) & done; sleep 0.1; done
X
  adb push /tmp/su /system/bin/su; adb push /tmp/relay.sh /data/local/tmp/relay.sh; adb shell "chmod 755 /system/bin/su; ls -l /system/bin/su"
  adb shell "nohup sh /data/local/tmp/relay.sh >/dev/null 2>&1 &" & sleep 3
}
logg() { sh_ "cat /data/data/$P/files/logs/* | grep -a ' compile'" | sed 's/^/    logg: /'; }
venter() { sh_ "n=0; while [ -z \"\$(pidof dex2oat)\" ] && [ \$n -lt 1500 ]; do sleep 0.05; n=\$((n+1)); done; echo \"  dex2oat=\$(pidof dex2oat)\""; }
aapne() { sh_ "am start -W -n $L --ez demo true --es show home >/dev/null"; }
minne() { sh_ "echo \"  minne $1: \$(dumpsys meminfo $P | grep -E 'TOTAL:|^ +(Java Heap|Code|Private Other|TOTAL):' | tr -s ' ' | tr '\n' ';') fritt \$(grep MemAvailable /proc/meminfo | tr -s ' ')\""; }
mus() { sh_ "settings put secure enabled_accessibility_services $M; settings put secure accessibility_enabled 1"; }
omstart() { sh_ "am force-stop $P; sleep 1"; aapne; }
topp() { sh_ "m=0; n=0; while [ \$n -lt 700 ]; do d=\$(pidof dex2oat); if [ -n \"\$d\" ]; then sett=1; r=\$(grep VmHWM /proc/\$d/status 2>/dev/null | tr -dc 0-9); [ -n \"\$r\" ] && [ \$r -gt \$m ] && m=\$r; elif [ -n \"\$sett\" ]; then break; fi; sleep 0.05; n=\$((n+1)); done; echo \"  oversetteren brukte på det meste \$m kB\""; }
drep() { sh_ "n=0; while [ -z \"\$(pgrep -f 'compilation-reaso[n]=unknown' | head -1)\" ] && [ \$n -lt 1000 ]; do sleep 0.05; n=\$((n+1)); done; sleep 0.2; kill -9 \$(pgrep -f 'dex2oat.*compilation-reaso[n]=unknown') && echo '  oversetteren drept'"; }
drap() { echo "  stopp av CarLink i loggen (fra «$1»):"; adb logcat -d -b events | grep -E 'am_kill|am_proc_died|am_crash' | grep "$P" | cut -c1-150 | sed 's/^/    /'; }
relay
case "$1" in
vanlig)
  inst ny; mus; aapne; sleep 9; st "før"; minne "før (ikke oversatt)"; adb logcat -b events -c; topp; sleep 5; st "etter, samme prosess"; minne "etter, samme prosess"; drap "før"; logg
  say "ny start: skal ikke gjøres igjen"; omstart; sleep 30; st "ny start"; minne "ny start (oversatt)"; logg
  say "samme versjon på nytt, uoversatt, samme ventetid"; inst ny; aapne; sleep 9; minne "ny installasjon (ikke oversatt)"; sleep 25; st "oversatt på nytt"; logg ;;
trykk)
  inst ny; mus; sh_ "am start -W -n $L --ez demo true --es show map >/dev/null"; say "CarLink med kartet fra start, 40 s uten trykk"; sleep 40; st "kart"; logg
  say "CarLink med navigasjon, 30 s uten trykk"; sh_ "input keyevent 0; am start -W -n $L --ez demo true --es show nav >/dev/null"; sleep 30; st "navigasjon"; logg
  say "hjemmeskjermen, trykk hvert 1,5 s"; (sh_ "i=0; while [ \$i -lt 24 ]; do input keyevent 0; sleep 1.2; i=\$((i+1)); done") & aapne; sleep 20; st "trykk"
  sh_ "am start -W -a android.settings.SETTINGS >/dev/null"; wait $!; say "en annen app fremme over hjemmeskjermen, 45 s uten trykk"; sleep 45; sh_ "dumpsys activity activities | grep mResumedActivity"; st "annen app"; logg
  say "hjemmeskjermen i ro"; aapne; sleep 30; st "ro"; logg ;;
tid1|tid2)
  # 9 s per start; hovedtallene leses fra CarLinks egen logg, merket med størrelsen på den oversatte koden
  T_() { for i in 1 2 3 4 5 6 7 8; do sh_ "am force-stop $P; sleep 1; am start -W -n $L --ez demo true --es show nav >/dev/null; sleep 9; echo \"$1 cpu=\$(cat /proc/\$(pidof $P | cut -d' ' -f1)/stat | awk '{print (\$14+\$15)*10}') odex=\$(ls -l /data/app/$P-*/oat/*/base.odex | awk '{print \$5}')\""; done; }
  O_() { sh_ "am force-stop $P; am start -W -n $L --ez demo true --es show nav >/dev/null; sleep 45; $C"; st "oversatt"; }
  inst ny; mus; sh_ "am start -W -n $L --ez demo true --es show nav >/dev/null"; sleep 12
  T_ A1; O_; T_ B1; inst ny; sh_ "am start -W -n $L --ez demo true --es show nav >/dev/null"; sleep 12; T_ A2; O_; T_ B2
  sh_ "cat /data/data/$P/files/logs/*" | grep -aE 'startup: (first picture really|opening step|compiled code|first 5 s)|perf WARN: screen thread' ;;
kollisjon)
  H="CLASSPATH=\$(ls -d /data/app/$P-*/base.apk) app_process /system/bin no.carlink.TaskCloser homes xx"
  inst ny; mus; sh_ "am start -W -n $L --ez demo true --es show nav >/dev/null"; sleep 45
  for d in 0.1 0.3 0.6 1.0 1.5 2.5; do
    say "hjelpeprogram $d s etter at oversettingen begynte"; inst ny; sh_ "am start -W -n $L --ez demo true --es show nav >/dev/null"; sleep 45
    sh_ "($C) & n=0; while [ -z \"\$(pgrep -f 'compilation-reaso[n]=unknown')\" ] && [ \$n -lt 400 ]; do sleep 0.02; n=\$((n+1)); done; sleep $d; $H >/dev/null 2>&1; wait"; sleep 4; st "etter kollisjonen"
    omstart; sleep 6; st "ny start"; echo "  krasj så langt: $(adb logcat -d -b crash | grep -c $P)"
  done
  say "appens egen oversetting, kollisjon, og neste start"; inst ny; aapne; sh_ "n=0; while [ -z \"\$(pgrep -f 'compilation-reaso[n]=unknown')\" ] && [ \$n -lt 1500 ]; do sleep 0.02; n=\$((n+1)); done; sleep 0.1; $H >/dev/null 2>&1"; sleep 6; st "etter"; logg; omstart; sleep 40; st "neste start"; logg ;;
stoppet)
  inst ny; mus; aapne; sleep 8; st "før"; venter; sleep 0.3; sh_ "am force-stop $P"; sleep 9; st "CarLink stoppet midt i"; mus; aapne; sleep 35; st "startet igjen"; logg; say "en start til"; omstart; sleep 30; st "en start til"; logg ;;
drept)
  inst ny; mus; aapne; sleep 8; st "før"; drep; sleep 6; st "etter første"; logg
  say "ny start, drept igjen"; omstart; drep; sleep 6; st "etter andre"; logg
  say "tredje start: skal være stille"; omstart; sleep 40; st "tredje"; logg; say "fjerde"; omstart; sleep 30; st "fjerde"; logg
  say "drept én gang, så i fred"; inst ny; aapne; drep; sleep 6; st "drept"; omstart; sleep 35; st "neste start"; logg ;;
strom)
  inst ny; mus; aapne; sleep 8; st "før"
  timeout 100 adb shell "n=0; while [ -z \"\$(pidof dex2oat)\" ] && [ \$n -lt 1000 ]; do sleep 0.05; n=\$((n+1)); done; sleep 0.3; echo oversetter: \$(pidof dex2oat); echo 1 > /proc/sys/kernel/sysrq; echo b > /proc/sysrq-trigger"
  sleep 5; timeout 200 adb wait-for-device; n=0; while [ "$(timeout 10 adb shell getprop sys.boot_completed | tr -d '\r')" != 1 ] && [ $n -lt 90 ]; do sleep 2; n=$((n+1)); done
  adb root; sleep 4; adb wait-for-device; st "etter strømkuttet"; relay; omstart; sleep 40; st "neste start"; logg; say "en start til"; omstart; sleep 30; st "en start til"; logg ;;
esac
echo "krasj: $(adb logcat -d -b crash | grep -c $P)"
adb logcat -d -b main,system,events,crash -v time > lab-ut/logcat.txt

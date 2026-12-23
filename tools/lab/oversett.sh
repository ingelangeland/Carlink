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
case "$1" in
gaar)
  inst ny; st "rett etter installasjon"; run; st "etter første start"
  say "starttider før"; starts; run; st "før kommandoen"
  say "kommandoen mens CarLink og musa går"; sh_ "logcat -c"
  sh_ "($C; echo svar=\$?) > /data/local/tmp/svar 2>&1 & t0=\$(date +%s%N); n=0; while [ \$n -lt 400 ]; do d=\$(pidof dex2oat); if [ -n \"\$d\" ] && [ -z \"\$sett\" ]; then sett=1; echo '  dex2oat:'; ps -A -o PID,PPID,NI,PRI,PCY,NAME | grep dex2oat; cat /proc/\$d/cpuset; ls /proc/\$d/task | wc -l; fi; grep -q svar= /data/local/tmp/svar && break; sleep 0.05; n=\$((n+1)); done; echo \"  tid ms: \$(( (\$(date +%s%N)-t0)/1000000 ))\"; cat /data/local/tmp/svar"
  st "etter kommandoen"; sleep 10; st "10 s senere"
  adb logcat -d -b events,main,system | grep -E "am_kill|am_proc_died|am_proc_start|am_crash|dex2oat|installd|profman" | grep -E "$P|dex2oat" | cut -c1-420 | head -20
  say "starttider etter"; starts; run
  say "samme kommando en gang til (-f) og uten -f"; sh_ "time $C"; sh_ "time cmd package compile -m speed-profile $P"; st "etterpå"
  say "nice 19 foran kommandoen: arver dex2oat den?"; sh_ "(nice -n 19 $C >/dev/null) & n=0; while [ \$n -lt 200 ]; do d=\$(pidof dex2oat); [ -n \"\$d\" ] && { ps -A -o PID,NI,PCY,NAME | grep dex2oat; break; }; sleep 0.05; n=\$((n+1)); done; wait"
  say "--reset"; sh_ "cmd package compile --reset $P"; st "etter reset"
  sh_ "getprop | grep -i dex2oat"
  ;;
avbrudd)
  inst ny; run; st "før"
  say "1. CarLink tvangsstoppes (som ved ACC av) mens det oversettes"
  sh_ "($C > /data/local/tmp/svar 2>&1; echo svar=\$? >> /data/local/tmp/svar) & while [ -z \"\$(pidof dex2oat)\" ]; do sleep 0.02; done; sleep 0.3; am force-stop $P; wait; cat /data/local/tmp/svar"; st "etterpå"; run; st "startet igjen"
  say "2. den som ba om det, dør (kill -9) midt i"; sh_ "cmd package compile --reset $P" ; run
  sh_ "$C & k=\$!; while [ -z \"\$(pidof dex2oat)\" ]; do sleep 0.02; done; sleep 0.2; kill -9 \$k; echo 'drept'; n=0; while [ -n \"\$(pidof dex2oat)\" ] && [ \$n -lt 300 ]; do sleep 0.1; n=\$((n+1)); done"; st "etterpå"
  say "3. selve oversetteren dør midt i (minnemangel)"; sh_ "cmd package compile --reset $P"; run; st "før"
  sh_ "($C > /data/local/tmp/svar 2>&1; echo svar=\$? >> /data/local/tmp/svar) & while [ -z \"\$(pidof dex2oat)\" ]; do sleep 0.02; done; sleep 0.3; kill -9 \$(pidof dex2oat); wait; cat /data/local/tmp/svar"; st "etterpå"
  sh_ "am force-stop $P"; run; st "startet igjen"; sh_ "$C"; st "prøvd på nytt"
  say "4. ny versjon legges inn midt i"
  sh_ "($C > /data/local/tmp/svar 2>&1; echo svar=\$? >> /data/local/tmp/svar) & while [ -z \"\$(pidof dex2oat)\" ]; do sleep 0.02; done" ; inst ny; sh_ "sleep 5; cat /data/local/tmp/svar"; st "etterpå"; run; st "startet"
  adb logcat -d -b crash | head -20
  ;;
stromkutt)
  inst ny; run; st "før"
  for w in 0.3 1.0; do
    say "strømmen kuttes $w s etter at oversettingen begynte"; sh_ "sync"
    timeout 30 adb shell "($C >/dev/null 2>&1) & while [ -z \"\$(pidof dex2oat)\" ]; do sleep 0.02; done; sleep $w; echo oversetter nå: \$(pidof dex2oat); echo 1 > /proc/sys/kernel/sysrq; echo b > /proc/sysrq-trigger"
    sleep 5; timeout 200 adb wait-for-device; n=0; while [ "$(timeout 10 adb shell getprop sys.boot_completed | tr -d '\r')" != 1 ] && [ $n -lt 90 ]; do sleep 2; n=$((n+1)); done
    adb root; sleep 5; adb wait-for-device; st "etter omstart"; run; st "CarLink startet"; adb logcat -d -b crash | grep -c "$P"
    sh_ "$C"; st "prøvd på nytt"; sh_ "cmd package compile --reset $P"; run
  done
  ;;
dm)
  dminst() { s=$(sh_ "pm install-create -r -g" | grep -o '[0-9]*' | tail -1); adb push "ut/$1.apk" /data/local/tmp/a.apk >/dev/null; adb push "ut/$2.dm" /data/local/tmp/a.dm >/dev/null
    sh_ "pm install-write $s base.apk /data/local/tmp/a.apk; pm install-write $s base.dm /data/local/tmp/a.dm; pm install-commit $s"; }
  say "vanlig installasjon"; inst gammel; st "uten profil"; run; st "startet"; say "starttider"; starts
  say "samme versjon med profil i installasjonen"; time dminst gammel gammel; st "med profil"; run; st "startet"; say "starttider"; starts
  say "oppdatering 900 → 901 med profil"; time dminst ny ny; st "oppdatert"; run; st "startet"
  say "oppdatering uten profil"; time inst ny; st "uten profil"
  say "feil profil (fra en annen versjon)"; dminst ny gammel; st "feil profil"; run; st "startet"
  adb logcat -d -b crash | head -20
  ;;
esac
adb logcat -d -b main,system,events,crash -v time > lab-ut/logcat.txt

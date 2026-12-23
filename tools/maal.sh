#!/usr/bin/env bash
# Midlertidig måling: main mot grenen på samme emulator, annenhver gang. Flettes aldri.
set -u
L=no.carlink.launcher/no.carlink.ReceiverActivity; P=no.carlink.launcher
SVC=$P/no.carlink.JoyMouseService
mkdir -p sim; R=sim/maaling.csv; echo "runde,versjon,start,TotalTime_ms,PSS_kB,Java_kB,Native_kB,Kode_kB,pid" > $R
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell svc power stayon true; adb shell wm density 160; adb shell input keyevent 82
one() { # runde versjon apk
  adb uninstall $P > /dev/null 2>&1; adb install -r -g "$3" > /dev/null || { echo "FEIL install $2"; return; }
  adb shell cmd package compile -m speed -f $P > /dev/null 2>&1
  adb logcat -c
  for i in 0 1 2 3 4 5; do
    adb shell am force-stop $P; sleep 3
    t=$(adb shell am start -S -W -n $L --ez demo true --es show home | tr -d '\r' | sed -n 's/^TotalTime: //p')
    adb shell settings put secure enabled_accessibility_services $SVC
    adb shell settings put secure accessibility_enabled 1
    sleep 14
    m=$(adb shell dumpsys meminfo $P | tr -d '\r')
    g() { echo "$m" | sed -n "s/^ *$1: *\([0-9]*\).*/\1/p" | head -1; }
    tot=$(echo "$m" | sed -n 's/^ *TOTAL  *\([0-9]*\).*/\1/p' | head -1)
    echo "$1,$2,$i,$t,$tot,$(g 'Java Heap'),$(g 'Native Heap'),$(g Code),$(adb shell pidof $P | tr -d '\r')" | tee -a $R
  done
  adb logcat -d -v time | grep -E "CarLinkApp.*(startup|mouse|joystick|freeze|jank)" > "sim/logg-$1-$2.txt"
}
one 1 main main/CarLink-bilskjerm.apk;  one 1 gren gren/CarLink-bilskjerm.apk
one 2 gren gren/CarLink-bilskjerm.apk;  one 2 main main/CarLink-bilskjerm.apk
one 3 main main/CarLink-bilskjerm.apk;  one 3 gren gren/CarLink-bilskjerm.apk
cat $R

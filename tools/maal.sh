#!/usr/bin/env bash
# Midlertidig måling av minne: main, main en gang til (kontroll) og grenen, på samme emulator i skiftende rekkefølge. Flettes aldri.
set -u
P=no.carlink.launcher; L=$P/no.carlink.ReceiverActivity; SVC=$P/no.carlink.JoyMouseService
mkdir -p sim; R=sim/minne.csv; echo "runde,versjon,start,sted,PSS,Java,Native,Kode,Grafikk,Annet,NativeAlloc,JavaAlloc,Views" > $R
adb root > /dev/null; sleep 4; adb wait-for-device
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell svc power stayon true; adb shell wm density 160; adb shell input keyevent 82
mem() { # runde versjon start sted
  local pid; pid=$(adb shell pidof $P | tr -d '\r')
  adb shell kill -10 $pid; sleep 3; adb shell kill -10 $pid; sleep 3     # rydd Java-minnet (GC) før målingen
  adb shell dumpsys meminfo $P | tr -d '\r' > sim/m.txt
  g() { sed -n "s/^ *$1: *\([0-9]*\).*/\1/p" sim/m.txt | head -1; }
  na=$(awk '$1=="Native"&&$2=="Heap"&&NF>=8{print $(NF-1);exit}' sim/m.txt); ja=$(awk '$1=="Dalvik"&&$2=="Heap"&&NF>=8{print $(NF-1);exit}' sim/m.txt)
  tot=$(awk '$1=="TOTAL"{print $2;exit}' sim/m.txt)
  echo "$1,$2,$3,$4,$tot,$(g 'Java Heap'),$(g 'Native Heap'),$(g Code),$(g Graphics),$(g 'Private Other'),$na,$ja,$(sed -n 's/^ *Views: *\([0-9]*\).*/\1/p' sim/m.txt)" | tee -a $R
}
one() { # runde versjon apk
  adb uninstall $P > /dev/null 2>&1; adb install -r -g "$3" > /dev/null || { echo "FEIL install $2"; return; }
  adb shell cmd package compile -m speed -f $P > /dev/null 2>&1
  adb shell am start -S -W -n $L --ez demo true --es show home > /dev/null; sleep 8     # første start etter installering teller ikke
  for i in 1 2 3; do
    adb shell am force-stop $P; sleep 2
    adb shell am start -S -W -n $L --ez demo true --es show home > /dev/null
    adb shell settings put secure enabled_accessibility_services $SVC; adb shell settings put secure accessibility_enabled 1
    sleep 20; mem $1 $2 $i hjem
    adb shell am start -W -a android.settings.SETTINGS > /dev/null; sleep 6; mem $1 $2 $i bak
  done
  cp sim/m.txt "sim/meminfo-$1-$2.txt"
}
M=main/CarLink-bilskjerm.apk; G=gren/CarLink-bilskjerm.apk
one 1 main $M; one 1 gren $G; one 1 kontroll $M
one 2 gren $G; one 2 kontroll $M; one 2 main $M
one 3 kontroll $M; one 3 main $M; one 3 gren $G
one 4 main $M; one 4 kontroll $M; one 4 gren $G
# Grenen: minnet før og etter at vinduet er åpnet og lukket fem ganger
adb shell am start -W -n $L --ez demo true --es show home > /dev/null; sleep 8; mem 9 gren 0 "vindu-for"
for n in 1 2 3 4 5; do adb shell am start -n $L --ez demo true --es phonedemo none --ez markdemo true --es show home > /dev/null; sleep 11; [ $n = 1 ] && mem 9 gren 1 "vindu-etter-1"; done
mem 9 gren 5 "vindu-etter-5"
adb logcat -d -v time | grep "CarLinkApp.*mark:" > sim/logg-vindu.txt
rm -f sim/m.txt

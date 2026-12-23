#!/usr/bin/env bash
# Midlertidig måling av minne: main, main en gang til (kontroll) og grenen, på samme emulator i skiftende rekkefølge. Flettes aldri.
set -u
P=no.carlink.launcher; L=$P/no.carlink.ReceiverActivity; SVC=$P/no.carlink.JoyMouseService
mkdir -p sim; R=sim/vindu.csv; echo "runde,versjon,start,sted,PSS,Java,Native,Kode,Grafikk,Annet,NativeAlloc,JavaAlloc,Views" > $R
adb root > /dev/null; sleep 4; adb wait-for-device
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure immersive_mode_confirmations confirmed
"$(command -v adb)" logcat -G 16M; "$(command -v adb)" logcat -v time > sim/logcat-vindu.txt 2>&1 &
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

prep() { # versjon apk
  adb uninstall $P > /dev/null 2>&1; adb install -r -g "$2" > /dev/null || echo "FEIL install $1"
  adb shell cmd package compile -m speed -f $P > /dev/null 2>&1
  adb shell am start -S -W -n $L --ez demo true --es show home > /dev/null; sleep 8
  adb shell am force-stop $P; sleep 2
  adb shell am start -S -W -n $L --ez demo true --es show home > /dev/null
  adb shell settings put secure enabled_accessibility_services $SVC; adb shell settings put secure accessibility_enabled 1
  sleep 20; mem 1 $1 0 for
}
menu() { adb shell am start -W -n $L --ez demo true --es phonedemo none --es show calls > /dev/null; sleep 5; adb shell am start -W -n $L --ez demo true --es phonedemo none --es show home > /dev/null; sleep 5; }
prep main main/CarLink-bilskjerm.apk; menu; mem 1 main 1 telefonmeny; menu; menu; mem 1 main 3 telefonmeny
prep gren gren/CarLink-bilskjerm.apk; menu; mem 1 gren 1 telefonmeny
for n in $(seq 1 20); do
  adb shell am start -W -n $L --ez demo true --es phonedemo none --ez markdemo true --es show home > /dev/null; sleep 12
  case $n in 1|5|10|20) mem 1 gren $n vindu;; esac
done
kill %1; sleep 1
grep -cE "CarLinkApp.*something is wrong at" sim/logcat-vindu.txt > sim/antall-aapnet.txt; grep -cE "CarLinkApp.*closed by itself" sim/logcat-vindu.txt >> sim/antall-aapnet.txt
grep -E "CarLinkApp" sim/logcat-vindu.txt > sim/logg-vindu.txt; rm -f sim/logcat-vindu.txt sim/m.txt; cat sim/antall-aapnet.txt

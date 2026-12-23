#!/usr/bin/env bash
mkdir -p lab-ut sim; adb root; sleep 3; adb wait-for-device; adb shell settings put global hide_error_dialogs 1; adb shell settings put secure immersive_mode_confirmations confirmed; adb shell svc power stayon true
L=no.carlink.launcher/no.carlink.ReceiverActivity; D=/sdcard/Android/data/no.carlink.launcher/files
python3 - <<'P'
P=[l.split() for l in open('core/src/test/resources/rulletrykk.txt',encoding='utf-8') if l[0]!='#']; f=lambda t,b,s:'%.3f XCarBusLexusCar: rxData:22 2 %s %s ,length:4\n'%(1000+t,b,s)
# seks nøytrale meldinger først (7 s), så lista er framme før første trykk
pre=''.join('%.3f XCarBusLexusCar: rxData:11 8 4 14 0 0 0 0 0 0 ,length:10\n'%(990+i*1.2) for i in range(7))
open('ekte.txt','w').write(pre+''.join(f(float(a),b,c) for a,b,c in P))
open('rolig.txt','w').write(pre+''.join(f(i*1.1,'33',1)+f(i*1.1+.08,'33',0) for i in range(10)))
open('rask.txt','w').write(pre+''.join(f(i*.17,'33',1)+f(i*.17+.08,'33',0) for i in range(20)))
P
for v in for etter; do
  adb uninstall no.carlink.launcher >/dev/null 2>&1; adb install -r -g $v.apk >/dev/null
  adb shell am start -W -n $L --ez demo true --ez mousedemo true --es show home >/dev/null; sleep 6
  adb shell settings put secure enabled_accessibility_services no.carlink.launcher/no.carlink.JoyMouseService; adb shell settings put secure accessibility_enabled 1; sleep 6
  adb shell am start -W -n $L --ez demo true --ez mousedemo true --es show home >/dev/null; adb shell mkdir -p $D
  for t in rolig rask ekte; do for g in 1 2 3; do
    adb push $t.txt $D/$t.txt >/dev/null; adb shell am start -W -n $L --ez demo true --es replay $t.txt >/dev/null; adb logcat -c
    adb shell am start -W -n no.carlink.launcher/no.carlink.LabList -f 0x10008000 >/dev/null
    for i in $(seq 1 90); do adb logcat -d -s CarLinkReplay:I | grep -q done: && break; sleep 1; done; sleep 3
    adb logcat -d -v time -s LAB:I CarLinkApp:I CarLinkReplay:I > lab-ut/$v-$t-$g.txt
    python3 tools/lab/rull.py $v $t $g | tee -a lab-ut/resultat.txt
  done; done
done
adb logcat -d -b crash > lab-ut/krasj.txt

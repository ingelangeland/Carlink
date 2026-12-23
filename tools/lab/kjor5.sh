#!/usr/bin/env bash
mkdir -p lab-ut; adb root; sleep 3; adb wait-for-device; adb remount; sleep 2; adb shell setenforce 0
# su-bro: appens «su -c sh» sendes til en root-prosess på emulatoren (Android slipper ikke apper til ekte su der)
printf '#!/system/bin/sh\nexec nc 127.0.0.1 7999\n' > su; adb push su /data/local/tmp/su
adb shell 'cp /data/local/tmp/su /system/xbin/su && chmod 755 /system/xbin/su; ls -Z /system/xbin/su; which su'
adb shell 'nohup nc -s 127.0.0.1 -p 7999 -L sh >/dev/null 2>&1 &' ; sleep 2
adb push launcher/build/outputs/apk/debug/launcher-debug.apk /data/local/tmp/l.apk >/dev/null; adb push tools/lab/felles.sh /data/local/tmp/felles.sh >/dev/null; adb push tools/lab/muslaas5.sh /data/local/tmp/m.sh >/dev/null
adb shell pm install -r -g /data/local/tmp/l.apk; adb shell settings put global hide_error_dialogs 1; adb shell svc power stayon true; adb shell cmd notification allow_listener no.carlink.launcher/no.carlink.MediaListener
timeout 2200 adb shell "LIMIT=900 sh /data/local/tmp/m.sh" 2>&1 | tee lab-ut/resultat.txt
adb logcat -d -b main,system,events,crash -v time > lab-ut/logcat.txt; adb pull /data/data/no.carlink.launcher/files/logs lab-ut/ >/dev/null

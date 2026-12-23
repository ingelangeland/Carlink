#!/usr/bin/env bash
mkdir -p lab-ut; adb root; sleep 3; adb wait-for-device; adb remount; sleep 2; adb shell setenforce 0
# su-bro: appens «su -c sh» sendes til en root-prosess på emulatoren (Android slipper ikke apper til ekte su der)
CC=$(ls -d ${ANDROID_NDK_LATEST_HOME:-$ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin)/x86_64-linux-android28-clang
$CC -O2 -Wall -o bro tools/lab/bro.c || exit 1
adb push bro /data/local/tmp/bro; timeout 20 adb shell 'cp /data/local/tmp/bro /system/xbin/su && chmod 755 /system/xbin/su /data/local/tmp/bro && /data/local/tmp/bro d'; sleep 1
R=$(timeout 20 adb shell "echo 'id; exit' | su -c sh" | tr -d '\r'); echo "su-bro: $R"; case "$R" in *uid=0*) ;; *) echo "ROTBROEN SVARER IKKE – stopper"; exit 1;; esac
adb push launcher/build/outputs/apk/debug/launcher-debug.apk /data/local/tmp/l.apk >/dev/null; adb push tools/lab/felles.sh /data/local/tmp/felles.sh >/dev/null; adb push tools/lab/muslaas5.sh /data/local/tmp/m.sh >/dev/null
adb shell pm install -r -g /data/local/tmp/l.apk; adb shell settings put global hide_error_dialogs 1; adb shell svc power stayon true; adb shell cmd notification allow_listener no.carlink.launcher/no.carlink.MediaListener
timeout 1500 adb shell "DEL=$DEL LIMIT=1200 sh /data/local/tmp/m.sh" 2>&1 | tee lab-ut/resultat.txt
timeout 60 adb logcat -d -b main,system,events,crash -v time > lab-ut/logcat.txt; timeout 60 adb pull /data/data/no.carlink.launcher/files/logs lab-ut/ >/dev/null

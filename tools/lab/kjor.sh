#!/usr/bin/env bash
mkdir -p lab-ut; adb root; sleep 3; adb wait-for-device
adb push launcher/build/outputs/apk/debug/launcher-debug.apk /data/local/tmp/l.apk >/dev/null; adb push tools/lab/${LAB:-muslaas3}.sh /data/local/tmp/m2.sh >/dev/null; adb push old.apk /data/local/tmp/old.apk >/dev/null
adb shell pm install -r -g /data/local/tmp/l.apk; adb shell settings put global hide_error_dialogs 1
adb push tools/lab/felles.sh /data/local/tmp/felles.sh >/dev/null; adb shell cmd notification allow_listener no.carlink.launcher/no.carlink.MediaListener
timeout 1700 adb shell "LIMIT=1100 sh /data/local/tmp/m2.sh" 2>&1 | tee lab-ut/resultat.txt
adb logcat -d -b main,system,events,crash -v time > lab-ut/logcat.txt

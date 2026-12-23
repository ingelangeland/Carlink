#!/usr/bin/env bash
mkdir -p lab-ut; adb root; sleep 3; adb wait-for-device
adb push launcher/build/outputs/apk/debug/launcher-debug.apk /data/local/tmp/l.apk >/dev/null; adb push tools/lab/muslaas.sh /data/local/tmp/m.sh >/dev/null
adb shell pm install -r -g /data/local/tmp/l.apk; adb shell settings put global hide_error_dialogs 1
timeout 1500 adb shell "LIMIT=1200 sh /data/local/tmp/m.sh" 2>&1 | tee lab-ut/resultat.txt
adb logcat -d -b main,system,events,crash -v time > lab-ut/logcat.txt

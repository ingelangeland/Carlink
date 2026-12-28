#!/usr/bin/env bash
# Kontrollforsøk: de samme trinnene om igjen i 200 s, med gammel app, ny app eller ingen app. Når dør emulatoren?
mkdir -p sim; OUT=sim/$NAVN.txt; S=no.carlink.sender/no.carlink.SenderActivity
a() { timeout 15 adb "$@"; }
T0=$(date +%s); PID=$(pgrep -f 'qemu-system' | head -1)
echo "navn $NAVN, emulatoren startet for $(ps -o etimes= -p $PID) s siden" | tee $OUT
adb logcat -v time > sim/$NAVN-logcat.log 2>&1 &
a shell wm density 450; a shell svc power stayon true; a shell input keyevent 82
if [ "$APP" != ingen ]; then
  a install -r -g "ut/$APP.apk" | tail -1 | tee -a $OUT
  a shell cmd notification allow_listener no.carlink.sender/no.carlink.MediaListener; a shell dumpsys deviceidle whitelist +no.carlink.sender > /dev/null
fi
n=0
while [ $(( $(date +%s) - T0 )) -lt 200 ]; do
  t=$((n % 4)); n=$((n+1))
  if [ "$APP" = ingen ]; then a shell am start -a android.settings.$([ $((t%2)) = 0 ] && echo SETTINGS || echo DISPLAY_SETTINGS) > /dev/null
  else a shell am start -W -f 0x20000000 -n $S --ez demolook true --ei tab $t > /dev/null; fi
  sleep 1; a shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  a exec-out screencap -p > sim/$NAVN-siste.png; r=$?
  if [ $r != 0 ]; then
    echo "SVARER IKKE etter $(( $(date +%s) - T0 )) s, runde $n, kode $r; emulatoren har levd $(ps -o etimes= -p $PID 2>/dev/null || echo borte)" | tee -a $OUT
    # Hva venter emulatoren på? (trådene sine navn og hvor de står)
    sudo apt-get install -y -q gdb > /dev/null 2>&1
    sudo timeout 40 gdb -p $PID -batch -ex 'thread apply all bt 12' 2>/dev/null | grep -vE '^\[New|^warning' > sim/$NAVN-traader.txt
    sudo -n dmesg | tail -5 >> $OUT; exit 0
  fi
done
echo "LEVER etter $(( $(date +%s) - T0 )) s, $n runder" | tee -a $OUT

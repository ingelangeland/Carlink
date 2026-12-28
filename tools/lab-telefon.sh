#!/usr/bin/env bash
# Den ekte telefontesten, med en vakt som skriver ned hva emulatoren venter på når den slutter å svare
mkdir -p sim; PID=$(pgrep -f 'qemu-system' | head -1); V=sim/$NAVN-vakt.txt
vakt() {
  while sleep 2; do
    kill -0 "$PID" 2>/dev/null || { echo "$(date +%T) emulatoren er borte" >> $V; return; }
    timeout 9 adb shell true > /dev/null 2>&1 && continue
    echo "$(date +%T) svarer ikke" >> $V
    sudo timeout 45 gdb -p "$PID" -batch -ex 'thread apply all bt 14' > sim/$NAVN-traader.txt 2>&1
    echo "$(date +%T) trådene er skrevet" >> $V; return
  done
}
vakt & 
SIM=telefon DENS=450 bash tools/simulate.sh; r=$?
kill %1 2>/dev/null; echo "resultat $r" | tee -a $V
tail -c 1500000 sim/logcat-stream.txt > sim/$NAVN-logcat.log
exit 0

set -u
mkdir -p ut2; L=no.carlink.launcher/no.carlink.ReceiverActivity; T=no.carlink.navtest; R=ut2/result.txt
adb root; sleep 3; adb wait-for-device; adb reverse tcp:5599 tcp:5599; python3 maaling/relay.py > ut2/relay.txt 2>&1 &
sleep 1; adb shell settings put secure immersive_mode_confirmations confirmed; adb shell settings put global hide_error_dialogs 1
adb install -r -g apk/navtest.apk; adb logcat -c; adb logcat -v time > ut2/logcat.txt 2>&1 &
state() { grep -a NAVSTATE ut2/logcat.txt | grep -aoE "GONE|SHOWN.*" | tail -1 | tr -d '\r'; }
want() { local s; s=$(state); case "$s" in "$2"*) r=ok;; *) r=WRONG;; esac; echo "$V | $1 | $s | $r" | tee -a $R; }
car() { adb shell am start -W -n $L --ez demo true --es show "$@" > /dev/null; }
app() { adb shell am start -W -n $T/.Main --es do "$1" > /dev/null; sleep 2; car home; sleep 2; }
svc() { adb shell am startservice -n $T/.Nav --es do "$1" > /dev/null; sleep 2; }
for V in before after; do
  adb install -r -g apk/$V.apk; adb shell cmd notification allow_listener no.carlink.launcher/no.carlink.MediaListener
  car home; sleep 12; echo "== $V" >> ut2/logcat.txt
  app nav; want "route started" SHOWN
  svc plain; want "same notification, still running, not navigation" GONE
  app nav; svc detach; want "same notification turned into an ordinary one" GONE
  app nav; svc empty; want "same notification without content" GONE
  app nav; svc other; want "another ongoing Maps notification does not replace the route" "SHOWN 300 m"
  svc stop; want "route stopped" GONE
  app nav; adb shell 'kill -9 $(pidof no.carlink.launcher)'; sleep 3; car home; sleep 8; want "CarLink restarted in the middle of a route" "SHOWN 300 m"
  adb shell 'kill -9 $(pidof no.carlink.launcher)'; adb shell am force-stop $T; sleep 3; car home; sleep 8; want "route ended while CarLink was away" GONE
  app nav; adb shell cmd notification disallow_listener no.carlink.launcher/no.carlink.MediaListener; sleep 3; want "notification access lost" GONE
  adb shell cmd notification allow_listener no.carlink.launcher/no.carlink.MediaListener; sleep 4; want "notification access back, route still on" "SHOWN 300 m"
  car home --ez drop true; sleep 1; svc stop; sleep 33; want "removal never reported: safety check" GONE; car home --ez drop false
  svc stop; app nav; adb exec-out screencap -p > ut2/$V-arrow.png
  car recents --es closepkg $T; sleep 13; car home; sleep 2; want "Maps closed in the app switcher" GONE; echo "$V | Maps process after closing: [$(adb shell pidof $T | tr -d '\r')]" | tee -a $R
  adb exec-out screencap -p > ut2/$V-closed.png
  app nav; app stop; car recents --es closepkg $T; sleep 13; echo "$V | closed without a route: $(grep -a 'app switcher closed' ut2/logcat.txt | tail -1 | tr -d '\r' | sed 's/.*app switcher/app switcher/')" | tee -a $R
  adb shell am force-stop $T; car home; sleep 1
done
adb shell "cat /data/data/no.carlink.launcher/files/logs/*" > ut2/carlink-log.txt; grep -aE " nav: |app switcher closed|CRASH|listener" ut2/carlink-log.txt | tail -60 | tee ut2/log.txt; grep -a FATAL ut2/logcat.txt; cat $R

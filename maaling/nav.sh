set -u
mkdir -p ut2; L=no.carlink.launcher/no.carlink.ReceiverActivity; T=no.carlink.navtest; R=ut2/result.txt; N=no.carlink.launcher/no.carlink.MediaListener
adb root; sleep 3; adb wait-for-device; adb reverse tcp:5599 tcp:5599; adb reverse tcp:47800 tcp:47800
python3 maaling/relay.py > ut2/relay.txt 2>&1 &
echo down > phone.cmd; python3 -u maaling/phone.py > ut2/phone.txt 2>&1 &
sleep 1; adb shell settings put secure immersive_mode_confirmations confirmed; adb shell settings put global hide_error_dialogs 1
adb install -r -g apk/navtest.apk; adb logcat -c; adb logcat -v time > ut2/logcat.txt 2>&1 &
states() { grep -a NAVSTATE ut2/logcat.txt | grep -aoE "GONE|SHOWN.*" | tr -d '\r'; }
say() { echo "$V | $1 | $2 | $3" | tee -a $R; }
want() { local s; s=$(states | tail -1); case "$s" in "$2"*) say "$1" "$s" ok;; *) say "$1" "$s" WRONG;; esac; }
mark() { M=$(states | wc -l); }
# pila skal ha staatt hele tiden siden mark: ingen GONE, og fortsatt den rette til slutt
steady() { local g n s; g=$(states | tail -n +$((M+1)) | grep -c GONE); n=$(states | tail -n +$((M+1)) | grep -c SHOWN); s=$(states | tail -1)
  case "$g$s" in "0$2"*) say "$1" "$s, gone $g times, $n updates" ok;; *) say "$1" "$s, gone $g times, $n updates" WRONG;; esac; }
car() { adb shell am start -W -n $L --ez demo true --es show "$@" > /dev/null; }
app() { adb shell am start -W -n $T/.Main --es do "$1" > /dev/null; sleep 2; car home; sleep 2; }
svc() { adb shell am startservice -n $T/.Nav --es do "$1" > /dev/null; sleep ${2:-2}; }
closed() { grep -a 'app switcher closed' ut2/logcat.txt | tail -1 | tr -d '\r' | sed 's/.*app switcher/app switcher/'; }
for V in before after; do
  echo down > phone.cmd
  adb install -r -g apk/$V.apk; adb shell cmd notification allow_listener $N
  car home; sleep 12; echo "== $V" >> ut2/logcat.txt
  # --- pila skal bort
  app nav; want "route started" SHOWN
  svc plain 8; want "same notification, still running, not navigation" GONE
  app nav; svc detach; want "same notification turned into an ordinary one" GONE
  app nav; svc empty 8; want "same notification without content" GONE
  app nav; svc stop; want "route stopped" GONE
  adb shell am force-stop $T; app nav; adb shell 'kill -9 $(pidof no.carlink.launcher)'; adb shell am force-stop $T; sleep 3; car home; sleep 8; want "route ended while CarLink was away" GONE
  app nav; adb shell cmd notification disallow_listener $N; sleep 18; want "notification access lost for good" GONE
  adb shell cmd notification allow_listener $N; sleep 4; want "notification access back, route still on" "SHOWN 300 m"
  car home --ez drop true; sleep 1; svc stop; sleep 42; want "removal never reported: safety check" GONE; car home --ez drop false
  # --- pila skal IKKE bort
  svc stop; app nav; mark; svc burst 9; steady "STAYS: 60 updates in 6 s" "SHOWN 300 m"
  mark; svc blip 11; steady "STAYS: 3 s without mark/content (new route, tunnel)" "SHOWN 300 m"
  mark; svc other 8; steady "STAYS: another ongoing Maps notification" "SHOWN 300 m"
  mark; adb shell cmd notification disallow_listener $N; sleep 3; adb shell cmd notification allow_listener $N; sleep 17; steady "STAYS: notification access away 3 s" "SHOWN 300 m"
  mark; sleep 75; steady "STAYS: 75 s with no update from Maps (safety check runs)" "SHOWN 300 m"
  adb shell 'kill -9 $(pidof no.carlink.launcher)'; sleep 3; car home; sleep 8; want "STAYS: CarLink restarted in the middle of a route" "SHOWN 300 m"
  adb shell am start -W -a android.settings.SETTINGS > /dev/null; sleep 2; car home; sleep 2; P=$(adb shell pidof $T | tr -d '\r')
  mark; car recents --es closepkg com.android.settings; sleep 13; car home; sleep 2; steady "STAYS: another app closed in the switcher" "SHOWN 300 m"
  say "  ... $(closed)" "Maps process [$P] -> [$(adb shell pidof $T | tr -d '\r')]" -
  # --- Maps lukkes av eieren
  car recents --es closepkg $T; sleep 13; car home; sleep 2; want "Maps closed in the app switcher" GONE; say "  ... $(closed)" "Maps process after: [$(adb shell pidof $T | tr -d '\r')]" -
  app nav; app stop; car recents --es closepkg $T; sleep 13; car home; say "Maps closed without a route (must not be force-stopped)" "$(closed)" -
  adb shell am force-stop $T; sleep 1
  # --- pila fra telefonen
  echo up > phone.cmd; car home --ez link true; sleep 12; want "phone: arrow shown" "SHOWN PHONE"
  mark; echo down > phone.cmd; sleep 3; echo up > phone.cmd; sleep 20; steady "STAYS: phone connection away 3 s" "SHOWN PHONE"
  mark; echo down > phone.cmd; sleep 8; echo up > phone.cmd; sleep 20; steady "STAYS: phone connection away 8 s" "SHOWN PHONE"
  echo down > phone.cmd; sleep 20; want "phone: connection gone for good" GONE
  echo up > phone.cmd; sleep 8; want "phone: back, arrow shown" "SHOWN PHONE"
  echo down > phone.cmd; sleep 2; echo none > phone.cmd; sleep 7; want "phone: route ended during the lapse" GONE
  echo up > phone.cmd; sleep 8; echo none > phone.cmd; sleep 2; want "phone: route ended on the phone" GONE
  echo down > phone.cmd; sleep 2
done
adb shell "cat /data/data/no.carlink.launcher/files/logs/*" > ut2/carlink-log.txt; grep -aE " nav: |app switcher closed|CRASH|connection ended|connected to the phone" ut2/carlink-log.txt > ut2/log.txt; tail -80 ut2/log.txt; grep -a FATAL ut2/logcat.txt; cat $R

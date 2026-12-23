set -u
mkdir -p ut2; L=no.carlink.launcher/no.carlink.ReceiverActivity
adb shell wm density 240; adb shell settings put global hide_error_dialogs 1; adb shell settings put secure immersive_mode_confirmations confirmed
adb logcat -v time > ut2/logcat.txt 2>&1 &
s() { adb shell am start -W -n $L --ez demo true --es show "$1" "${@:3}" > /dev/null; sleep "${W:-5}"; adb exec-out screencap -p > "ut2/$V-$2.png"; }
for V in before after; do
  adb install -r -g "apk/$V.apk" || exit 1
  W=20 s home 0-home --ef uiscale 1.15 --ei signpos 3 --ei signsize 2
  s nav car-large --ez navcar true
  s nav long-large --ez navlong true
  s nav short-large
  s nav long-xl --ez navlong true --ef uiscale 1.3
  s nav long-normal --ez navlong true --ef uiscale 1.0
  s nav long-large-sign-right --ez navlong true --ef uiscale 1.15 --ei signpos 0 --ei signsize 2
  s home gone --ei signpos 3 --ei signsize 2
done
adb shell am start -W -n $L --ez demo true --es show home --ez navcheck true > /dev/null
for i in $(seq 60); do grep -q "NAVCHECK.*done" ut2/logcat.txt && break; sleep 2; done
grep -E "NAVCHECK|FATAL|AndroidRuntime" ut2/logcat.txt > ut2/check.txt; cat ut2/check.txt

# Bare på grenen bil-plasser-lab: hvorfor får musa ingen knapper etter at tjenesten er startet på nytt?
# For hver omstart: Androids egen vindusliste, så siden med stikka i ro, så med tommelen på stikka (da tar musa tastefokuset, som i bilen).
vinduer() { echo "-- $1"; adb shell dumpsys accessibility | grep -a 'Window\[' | tr -d '\r' | cut -c1-260 | sed 's/^/   /'; adb shell dumpsys window windows | grep -a mCurrentFocus | tr -d '\r'; }
av_og_paa() {
  adb shell settings put secure accessibility_enabled 0; adb shell settings delete secure enabled_accessibility_services > /dev/null; sleep 2
  adb shell settings put secure enabled_accessibility_services "$MUS"; adb shell settings put secure accessibility_enabled 1; sleep 4
}
echo "== LAB"
for n in 1 2 3 4; do for maate in av_og_paa bilstart; do
  $maate; vinduer "$maate $n: rett etter"
  at --ez pageold false --ez netoff false --es show menu; sleep 2; walk "$maate-$n-i-ro"; vinduer "$maate $n: etter veien med stikka i ro"
  at --ez stick true --es show menu; walk "$maate-$n-med-stikka"; vinduer "$maate $n: etter veien med stikka"
  at --ez stick false --es show home
done; done
grep -a 'mouse: demo walk ' "$OUT/logcat-stream.txt" | sed 's/^.*mouse: //'

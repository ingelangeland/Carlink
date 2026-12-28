# Musikksiden med Google Maps i bilen: ett øyeblikksbilde. BARE LESER – endrer ingenting. Tar ca. 5 sekunder. Kjøres fra PC-en (Git Bash):
#   adb -s <skjerm> shell sh -s <merke> < tools/musikkart/bil-maal.sh >> bilokt-resultat/musikkart.txt
# <merke>: for | felt1–3 | vanlig1–3 | etter. felt og vanlig tas MENS kartet dras (visningen «Map» mot vanlig Maps): bare de siste 127 bildene telles.
# Tallene leses av kart-tall.sh på PC-en. Ingen dumpsys mot spd/spd.Hal (CLAUDE.md).
# Alt leses inn først: skriptet kommer på stdin, og ingen kommando skal få spise av det.
maal() {
M=com.google.android.apps.maps; C=no.carlink.launcher
echo "######## merke=${1:-uten} kl=$(date +%H:%M:%S)"
# Flyten først, mens kartet fortsatt beveger seg
dumpsys SurfaceFlinger --list | grep -E "ReceiverActivity|$M/" | grep -v -E '^(Background|Dim|Bounds|AppWindowToken|WindowToken|Task|Stack)' | while read -r L; do
  echo "LAG $L"; dumpsys SurfaceFlinger --latency "$L"
done
echo "SLUTT-LAG"
for p in $C $M; do echo MINNE $p $(dumpsys meminfo $p | grep -m1 'TOTAL'); done
echo HJELPER $(ps -A -o RSS,ARGS | grep '[M]apHelper' | head -1)
echo LEDIG $(grep MemAvailable /proc/meminfo)
echo "SKJERMER $(dumpsys display | grep -c 'mDisplayId=')"
echo "WAKELOCKS $(dumpsys power | grep -A12 '^Wake Locks' | grep -c carlink)"
echo "== hvor appene ligger"; dumpsys activity activities | grep -E '^Display #|mResumedActivity|mFocusedStack' | cut -c1-150 | head -12
echo "== fokus"; dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'; dumpsys input_method | grep -m1 mInputShown
echo "== prosessor nå"; top -b -n 2 -d 2 -m 6 -q -o PID,%CPU,ARGS 2>/dev/null | tail -6
echo "== CarLinks logg"; cat /data/data/$C/files/logs/* 2>/dev/null | grep " map: " | tail -25
echo "######## ferdig"
}
maal "$1" < /dev/null

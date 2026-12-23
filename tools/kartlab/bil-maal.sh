# Kartvindu i bilen: ett øyeblikksbilde. BARE LESER – endrer ingenting. Tar ca. 6 sekunder. Kjøres fra PC-en:
#   adb -s <skjerm> shell sh < tools/kartlab/bil-maal.sh >> bilokt-resultat/kartvindu.txt
# Ingen dumpsys mot spd/spd.Hal (CLAUDE.md).
M=com.google.android.apps.maps; C=no.carlink.launcher
echo; echo "######## $(date +%H:%M:%S)"
echo "støtte for apper på ekstra skjerm: $(pm list features | grep -c activities_on_secondary_displays)  Android-sdk $(getprop ro.build.version.sdk)  Maps $(dumpsys package $M | grep -m1 versionName)"
echo "== skjermer"; dumpsys display | grep -E 'mBaseDisplayInfo=' | cut -c1-150
echo "== hvor appene ligger"; dumpsys activity activities | grep -E '^Display #|mResumedActivity|mFocusedStack|\* TaskRecord' | cut -c1-150 | head -30
echo "== fokus og tastatur"; dumpsys window | grep -E 'mCurrentFocus|mFocusedApp' ; dumpsys input_method | grep -m1 mInputShown
echo "== hjelper og prosesser"; ps -A -o PID,USER,RSS,ARGS | grep -E '[M]apHelper|apps\.map[s]|carlink\.launche[r]'
echo "== minne (KB)"; grep -E 'MemAvailable|SwapFree' /proc/meminfo; for p in $C $M; do echo "$p $(dumpsys meminfo $p | grep -m1 'TOTAL')"; done
echo "== prosessor nå"; top -b -n 2 -d 3 -m 8 -q -o PID,%CPU,ARGS 2>/dev/null | tail -8
echo "== tegning i Maps siden forrige nullstilling"; dumpsys gfxinfo $M | grep -E 'Total frames|Janky frames|50th|90th|99th'
echo "== wake locks fra oss (skal være 0)"; dumpsys power | grep -A12 '^Wake Locks' | grep -c carlink
echo "== siste i CarLinks logg"; cat /data/data/$C/files/logs/* 2>/dev/null | grep mapwindow | tail -25

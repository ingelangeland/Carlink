# Stoppes bilens Tab og Enter før Google Maps på kartsiden? Ca. 25 sekunder. Kjøres fra PC-en (Git Bash), med kartsiden framme og kartet synlig:
#   adb -s <skjerm> shell sh < tools/musikkart/tast-prove.sh
# Sender Tab, Enter og Tilbake slik bilen gjør. ENDRER INGENTING ANNET. Ikke rør stikka eller skjermen imens.
# Alt leses inn først: skriptet kommer på stdin, og ingen kommando skal få spise av det.
prove() {
M=com.google.android.apps.maps; C=no.carlink.launcher; ille=0
logg() { cat /data/data/$C/files/logs/* 2>/dev/null | grep " map: "; }
fokus() { dumpsys window | grep -m1 'mCurrentFocus'; }
svar() { if [ "$1" = 1 ]; then echo "JA   $2"; else echo "NEI  $2"; ille=1; fi; }
har() { case "$1" in *"$2"*) echo 1;; *) echo 0;; esac; }
f=$(fokus); svar "$(har "$f" 'CarLink map keys')" "tastevinduet har tastene:$f"
r=$(dumpsys activity activities | grep 'mResumedActivity'); svar "$(har "$r" "$M")" "Maps er i gang og ikke på pause"
n1=$(logg | wc -l); s1=$(dumpsys activity activities | grep -c "Hist.*$M")
for k in 61 61 66 61 66; do input keyevent $k; done
sleep 8          # samlet til én linje etter 3 s, og loggen lagres hvert 3. s
ny=$(logg | tail -n +$((n1 + 1)))
sum=0; for x in $(echo "$ny" | grep 'Tab/Enter from the car stopped' | sed 's/.* map: \([0-9]*\) .*/\1/'); do sum=$((sum + x)); done
svar "$([ "$sum" -ge 5 ] && echo 1 || echo 0)" "$sum av 5 taster er sett stoppet i loggen"
s2=$(dumpsys activity activities | grep -c "Hist.*$M"); svar "$([ "$s1" = "$s2" ] && echo 1 || echo 0)" "Maps åpnet ingen ny side ($s1 før, $s2 etter)"
n2=$(logg | wc -l); input keyevent 4; sleep 5
ny=$(logg | tail -n +$((n2 + 1)))
svar "$(har "$ny" 'let go of the keys')" "Tilbake slapp gjennom til Maps"
case "$ny" in
  *"left with Back"*) echo "     Maps hadde ingenting åpent og ble forlatt med Tilbake: hjemskjermen nå. Det er riktig." ;;
  *) f=$(fokus); svar "$(har "$f" 'CarLink map keys')" "tastevinduet tok tastene igjen:$f" ;;
esac
[ $ille = 0 ] && echo "SVAR: tastene stoppes" || { echo "SVAR: virker ikke – siste linjer:"; logg | tail -15; }
}
prove < /dev/null

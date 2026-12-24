#!/usr/bin/env bash
# Simuleringen (Android 9, som i bilen): hjemmeskjermen kommer selv når innstillingene lå åpne ved bilstart (PLAN 2.23).
#   sjekk-hjem-start.sh <systemlogg> <rapport> <feilfil>
# Androids innstillinger står for bilskjermens, og skjermen slukkes og tennes som når bilen slås av og på.
LOG="$1"; REP="$2"; BAD="$3"; ok=1
L=no.carlink.launcher/no.carlink.ReceiverActivity
sh_() { timeout 60 adb shell "$@"; }
front() { sh_ dumpsys activity activities | grep -m1 mResumedActivity; }
lines() { grep -c "were in front when the car was switched on – $1" "$LOG"; }
want() { if echo "$1" | grep -q "$2"; then echo "  OK   $3"; else echo "  FEIL $3: $1"; ok=0; fi; }
{
  echo "Hjemmeskjermen ved bilstart:"
  sh_ locksettings set-disabled true > /dev/null
  sh_ am start -W -n "$L" --ez demo true --ei homestartdemo 12000 --es show home > /dev/null
  sh_ am start -W -a android.settings.SETTINGS > /dev/null; sleep 2
  want "$(front)" "com.android.settings" "innstillingene ligger foran"
  sh_ input keyevent 223; sleep 13                     # «bilen av» etter 12 s
  want "$(sh_ dumpsys power | grep -m1 mWakefulness=)" "Asleep\|Dozing" "skjermen er mørk"
  want "$(lines showing)" "^0$" "ingenting skjer mens skjermen er mørk"
  sh_ input keyevent 224; sleep 8
  want "$(front)" "no.carlink.launcher" "CarLink kom fram av seg selv"
  want "$(lines showing)" "^1$" "én linje i loggen"
  sh_ am start -W -a android.settings.SETTINGS > /dev/null; sleep 5
  want "$(front)" "com.android.settings" "innstillingene får stå når de åpnes etterpå"
  want "$(lines showing)" "^1$" "fortsatt bare ett forsøk"
  grep -E "were in front when the car was switched on|window at start" "$LOG" | sed 's/^/    | /' | head -20
  sh_ am start -W -n "$L" --ez demo true --es show home > /dev/null
} > "$REP" 2>&1
cat "$REP"
[ "$ok" = 1 ] || echo "HJEM VED BILSTART FEILET" > "$BAD"
exit 0

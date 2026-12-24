#!/usr/bin/env bash
# Simuleringen (Android 9, som i bilen): hjemmeskjermen kommer selv når innstillingene lå åpne ved bilstart (PLAN 2.23).
#   sjekk-hjem-start.sh <systemlogg som skrives fortløpende> <rapport> <feilfil> <utdrag av systemloggen>
# Androids innstillinger står for bilskjermens. Skjermen slukkes («bilen av») og tennes («bilen på»). Hvert steg venter på linja eller
# appen det gjelder, med en tidsgrense. Utdraget (fra før slukking til 10 s etter tenning) tas alltid vare på.
LOG="$1"; REP="$2"; BAD="$3"; CUT="$4"; ok=1
L=no.carlink.launcher/no.carlink.ReceiverActivity
SHOW="were in front when the car was switched on – showing CarLink"
sh_() { timeout 60 adb shell "$@"; }
front() { sh_ dumpsys activity activities | grep -m1 mResumedActivity; }
now() { wc -l < "$LOG"; }
since() { tail -n +$(($1 + 1)) "$LOG" | grep -a "CarLinkApp"; }                 # CarLinks egne linjer etter linje $1
say() { if [ "$1" = 0 ]; then echo "  OK   $2"; else echo "  FEIL $2${3:+: $3}"; ok=0; fi; }
# waitlog <sekunder> <fra linje> <tekst> · waitfront <sekunder> <app>
waitlog() { local e=$((SECONDS + $1)); until since "$2" | grep -q "$3"; do [ $SECONDS -ge $e ] && return 1; sleep 0.5; done; }
waitfront() { local e=$((SECONDS + $1)); until front | grep -q "$2"; do [ $SECONDS -ge $e ] && return 1; sleep 0.5; done; }
{
  echo "Hjemmeskjermen ved bilstart:"
  sh_ locksettings set-disabled true > /dev/null
  sh_ am start -W -n "$L" --ez demo true --ez homestartdemo true --es show home > /dev/null
  sh_ am start -W -a android.settings.SETTINGS > /dev/null
  waitfront 15 com.android.settings; say $? "innstillingene ligger foran" "$(front)"
  sleep 2; a=$(now)
  sh_ input keyevent 223
  waitlog 20 "$a" "marked as car off"; say $? "skjermen slukket, bilen merket som av"
  waitlog 20 "$a" "CarLink is resting" && rest=ja || rest=nei
  echo "       CarLink hvilte før skjermen ble tent: $rest"
  [ "$(since "$a" | grep -c "$SHOW")" = 0 ]; say $? "ingenting skjer mens skjermen er mørk"
  b=$(now)
  sh_ input keyevent 224
  waitlog 15 "$b" "screen on: "; say $? "CarLink så at skjermen ble tent"
  waitfront 20 no.carlink.launcher; say $? "CarLink kom fram av seg selv" "$(front)"
  waitlog 5 "$b" "$SHOW"; sleep 10; c=$(now)
  n=$(since "$b" | grep -c "$SHOW"); [ "$n" = 1 ]; say $? "nøyaktig én «showing CarLink»" "$n"
  s=$(since "$a" | grep -E "CarLink is resting|CarLink awake again" | tail -1)
  ! echo "$s" | grep -q "is resting"; say $? "CarLink er ikke i hvile" "$s"
  sh_ am start -W -a android.settings.SETTINGS > /dev/null; sleep 6
  front | grep -q com.android.settings; say $? "innstillingene får stå når de åpnes etterpå" "$(front)"
  n=$(since "$b" | grep -c "$SHOW"); [ "$n" = 1 ]; say $? "fortsatt bare ett forsøk" "$n"
  since "$a" | grep -E "screen o(n|ff)|second look|window event|switched on|resting|awake again" | sed 's/^/    | /' | head -30
  sh_ am start -W -n "$L" --ez demo true --es show home > /dev/null
  sed -n "$((a > 40 ? a - 40 : 1)),${c}p" "$LOG" > "$CUT"
} > "$REP" 2>&1
cat "$REP"
[ "$ok" = 1 ] || echo "HJEM VED BILSTART FEILET" > "$BAD"
exit 0

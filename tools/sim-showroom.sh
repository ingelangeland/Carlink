# Hentes inn av simulate.sh, etter alle stegene i Classic (som er uendret): utseendet «Showroom» på bilskjermen (1920x720).
# Bilder: 27 = siden der utseendet velges, 28 = Showroom, 29 = tilbake i Classic. Så minnet med hvert utseende, likt målt.
cp "$OUT/logcat-stream.txt" "$OUT/logcat-classic.txt"      # kontrollene av Classic-stegene teller bare sine egne linjer
at() { adb shell am start -W -n "$L" --ez demo true --es phonedemo none "$@" $EXTRA > /dev/null; }
page() { at --es show menu --es menupage "$1" --es menusub "'$2'"; }
back() { adb shell input keyevent 4; }
marked() { at --ez markdemo true --es show home; }

at --ef uiscale 1.0 --es show home; sleep 4
at --es look CLASSIC --es show home
page SCREEN Look;                    shot 27-utseende-classic 3
SHOWROOM_FRA=$(adb shell "date '+%m-%d %H:%M:%S'" | tr -d '\r')          # tidene avgrenser linjene i CarLinks egen logg (sjekk-lydbolge.sh)
at --es show home; at --es look SHOWROOM --es show home; sleep 5
# Menyen gjennom sine egne knapper: tre nivåer, og tilbake samme vei
at --es show menu;                   shot 28a-showroom-meny 4
adb shell input tap 610 250;         shot 28b-showroom-joystick 2
adb shell input tap 144 250;         shot 28c-showroom-pekeren 2
back; sleep 1; back;                 shot 28d-showroom-tilbake 2
# To trykk på samme sted rett etter hverandre: det andre skal åpne Learning, som står der når det første er gjort ferdig
adb shell 'input tap 610 250; input tap 610 250'
                                     shot 28e-showroom-to-raske 2
back; sleep 1; back; sleep 1
page SCREEN Look;                    shot 28f-showroom-utseende 3
page SCREEN Brightness;              shot 28g-showroom-lysstyrke 3
page JOYSTICK 'Car buttons';         shot 28h-showroom-bilknapper 3
adb shell input swipe 1200 600 1200 200 600
                                     shot 28i-showroom-bilknapper-rullet 2
at --es show home
# Markeringen under musa, på menyen og i oversikten: svakt, middels, sterkt, av
for g in 1:lite 2:middels 3:mye 0:av; do
  at --es show home; at --ez mousedemo true --ei glow ${g%%:*} --ei dotx $((600 + ${g%%:*} * 5)) --ei doty 250 --es show menu
  shot 28j-showroom-mus-${g#*:} 4
done
at --ei glow 2 --ei dotx 1 --ei doty 1 --es show drawer
                                     shot 28k-showroom-oversikt 4
marked;                              shot 28l-showroom-noe-er-feil 4
adb shell input tap 260 250;         shot 28m-showroom-noe-er-feil-skilt 1
sleep 14
# Tekststørrelsen velges i menyen (Large): hjemmeskjermen bygges på nytt, og lydbølgen skal gå etterpå. Må stå før «uiscale» under: det
# ønsket leses igjen ved hver ombygging, og satte størrelsen rett tilbake (to ombygginger på 0,1 s, 25. desember)
page SCREEN Display; sleep 3; adb shell input tap 604 294
                                     shot 29c-tekst-valgt-i-menyen 6
at --es show home;                   shot 29d-hjem-etter-tekstvalg 4
# Største tekst
at --ef uiscale 1.3 --es show home; sleep 5
at --es show menu;                   shot 28n-showroom-storst-meny 4
page JOYSTICK 'Car buttons';         shot 28o-showroom-storst-bilknapper 3
page JOYSTICK Pointer;               shot 28p-showroom-storst-pekeren 3
page SCREEN Look;                    shot 28q-showroom-storst-utseende 3
at --es show home; at --es show drawer
                                     shot 28r-showroom-storst-oversikt 4
marked;                              shot 28s-showroom-storst-noe-er-feil 4
sleep 14
at --ef uiscale 1.0 --es show home; sleep 5
# Byttes i menyen: samme side skal stå der etterpå, i det andre utseendet
page SCREEN Look; sleep 3; adb shell input tap 278 300
                                     shot 29a-byttet-til-classic 6
at --es show home;                   shot 29b-classic-igjen 4
adb shell screencap -p /data/local/tmp/b.png; adb pull /data/local/tmp/b.png "$OUT/$SIM$TAG-29b-classic-igjen-2.png" > /dev/null

cp "$OUT/logcat-stream.txt" "$OUT/logcat-showroom.txt"     # det kontrollen av Showroom ser på
SHOWROOM_TIL=$(adb shell "date '+%m-%d %H:%M:%S'" | tr -d '\r'); sleep 2      # neste ombygging hører til minnemålingen

# Minnet: samme vei i begge utseender fra ny start. Tre målinger hver, den midterste gjelder
memory() {
  at --es look $1 --es show home; sleep 3
  adb shell am force-stop no.carlink.launcher; sleep 1
  at --es show home; sleep 8
  page JOYSTICK Pointer; for i in 1 2 3; do sleep 3; adb shell dumpsys meminfo no.carlink.launcher > "$OUT/minne-$1-meny-$i.txt"; done
  at --es show drawer; sleep 4; at --es show home; sleep 5
  for i in 1 2 3; do sleep 2; adb shell dumpsys meminfo no.carlink.launcher > "$OUT/minne-$1-$i.txt"; done
}
memory SHOWROOM; memory CLASSIC
pss() { grep -hm1 "TOTAL PSS\|^ *TOTAL " "$1" | grep -oE '[0-9]+' | head -1; }
{
  echo "Minne, Classic og Showroom (PSS i kB, samme vei fra ny start):"
  for l in CLASSIC SHOWROOM; do
    mid() { for i in 1 2 3; do pss "$OUT/minne-$l$1-$i.txt"; done | sort -n | sed -n 2p; }
    # Midterste måling med menyen åpen, delt opp (Androids «App Summary»)
    part() { for i in 1 2 3; do grep -m1 "^ *$1:" "$OUT/minne-$l-meny-$i.txt" | grep -oE '[0-9]+' | head -1; done | sort -n | sed -n 2p; }
    echo "  $l: hjemme etterpå $(mid ""), med menyen åpen $(mid -meny) (grafikk $(part Graphics), native $(part "Native Heap"), java $(part "Java Heap"), kode $(part Code))"
    echo "       hver måling med menyen åpen: $(for i in 1 2 3; do pss "$OUT/minne-$l-meny-$i.txt"; done | paste -sd' ')"
  done
} > "$OUT/minne-utseende.txt"

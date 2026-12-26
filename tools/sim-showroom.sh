# Hentes inn av simulate.sh, etter alle stegene i Classic (som er uendret): utseendet «Showroom» på bilskjermen (1920x720).
# Bilder: 27 = siden der utseendet velges, 28 = Showroom, 29 = tilbake i Classic, 34 = den nye menyen i Classic. Så minnet med hvert utseende, likt målt.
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
# Valgene for en innstilling: slider (Snap to buttons, Strong) som går tilbake selv etter 2 s, og linjer (Button sound) der Tilbake ikke
# endrer noe. (Ikke lysstyrken: den bruker root, som emulatoren ikke har)
page JOYSTICK Pointer; sleep 3
adb shell input tap 490 340;         shot 28t-showroom-valg-slider 2
adb shell input tap 1576 365;        shot 28u-showroom-valg-slider-valgt 1
sleep 4
adb shell input tap 490 580;         shot 28v-showroom-valg-linjer 2
back;                                shot 28w-showroom-valg-tilbake 2
# Et annet navn i linjen øverst, og en samtale mens valgene er åpne: menyen skal være i orden etterpå
adb shell input tap 727 39;          shot 28x-showroom-linjen-bytter 2
page JOYSTICK Pointer; sleep 3; adb shell input tap 490 340; sleep 2
at --es phonedemo ring;              shot 28y-showroom-valg-samtale 3
at --es phonedemo none;              shot 28z-showroom-valg-etter-samtale 2
back; sleep 1                        # valgene står der fortsatt: Tilbake lukker dem
page JOYSTICK 'Car buttons';         shot 28h-showroom-bilknapper 3
adb shell input swipe 1200 600 1200 200 600
                                     shot 28i-showroom-bilknapper-rullet 2
at --es show home
# Det under musa vokser og lyser. Tilbake med musa i ro: det som da står under den, skal også lyse
at --ez mousedemo true --ei snap 1 --ei dotx 610 --ei doty 330 --es show menu --es menupage JOYSTICK --es menusub Pointer
                                     shot 28j-showroom-mus-rad 4
back;                                shot 28j-showroom-mus-i-ro-etter-tilbake 2
at --es show home
at --ei dotx 1 --ei doty 1 --es show drawer
                                     shot 28k-showroom-oversikt 4
marked;                              shot 28l-showroom-noe-er-feil 4
adb shell input tap 260 250;         shot 28m-showroom-noe-er-feil-skilt 1
sleep 14
# Hjemmeskjermen: mørkt og lyst cover, hvert valg, uten cover, uten musikk og på pause
home() { at "$@" --es show home; }
plain() { home --ei coverdim 30 --ei iconcolour 0 --ei iconback 0 --ei signpos 0 --ei signsize 2 --ei topstatus 1 --ei topstyle 0 --es song dark; }
plain;                               shot 30a-hjem-morkt 3
home --ei coverdim 0;                shot 30b-hjem-morkt-0 1
home --ei coverdim 100;              shot 30c-hjem-morkt-100 1
home --ei coverdim 30 --es song light; shot 30d-hjem-lyst 3
home --ei coverdim 0;                shot 30e-hjem-lyst-0 1
home --ei coverdim 100;              shot 30f-hjem-lyst-100 1
home --ei coverdim 0 --ei iconcolour 1 --ei iconback 1 --ei topstyle 1 --ei topstatus 2
                                     shot 30g-hjem-lyst-hvite-ikoner-kant 1
home --ei coverdim 30 --ei iconcolour 0 --ei iconback 0 --ei topstyle 0 --ei topstatus 0
                                     shot 30h-hjem-liten-status 1
for p in 1 2 3; do home --ei topstatus 1 --ei signpos $p --ei signsize 2; shot 30i-hjem-skilt-$p 1; done
home --ei signpos 0 --ei signsize 5; shot 30j-hjem-stort-skilt 1
at --es show nav;                    shot 30k-hjem-pilboks-stort-skilt 2
plain; at --es show nav;             shot 30l-hjem-pilboks 3
home --es song pause;                shot 30m-hjem-pause 2
home --es song nocover;              shot 30n-hjem-uten-cover 6
home --es song none;                 shot 30o-hjem-uten-musikk 5
# Vinduene, over mørkt og lyst cover
windows() { # <bokstav først i navnet>
  at --es show calls;                      shot $1a-telefon 2
  at --es show contacts --es t9 527;       shot $1b-kontakter 2
  at --es show messages;                   shot $1c-meldinger 2
  at --es show notifs;                     shot $1d-notifikasjoner 2
  home; adb shell am start -W -n "$L" --ez demo true --es phonedemo ring --es show home $EXTRA > /dev/null
                                           shot $1e-samtale 2
  home; sleep 1; adb shell am start -W -n "$L" --ez demo true --es phonedemo message --es show home $EXTRA > /dev/null
                                           shot $1f-meldingskort 3
  sleep 6; home --ez mousedemo true --ei doordemo 80
                                           shot $1g-dorer 3
  home --ei doordemo 0
}
plain; windows 31
home --ei doordemo 136 --ez doorrev true;  shot 31h-dor-rygging 3
home --ei doordemo 0 --ez doorrev false --es song light
at --es show calls;                        shot 31i-telefon-lyst 2
at --ez phonefull true --es show calls;    shot 31j-telefon-hel 2
at --es show contacts --es t9 527;         shot 31k-kontakter-hel 2
at --es show messages;                     shot 31l-meldinger-hel 2
at --es show notifs;                       shot 31m-notifikasjoner-hel 2
home --ez phonefull false; at --ez phonewindow true --es show home
                                           shot 31n-telefonkort-over-app 4
adb shell input tap 20 700; sleep 1
at --es show recents;                      shot 31o-nylige-apper 3
plain
# Tekststørrelsen velges i menyen (Large): hjemmeskjermen bygges på nytt, og lydbølgen skal gå etterpå. Må stå før «uiscale» under: det
# ønsket leses igjen ved hver ombygging, og satte størrelsen rett tilbake (to ombygginger på 0,1 s, 25. desember)
page SCREEN Display; sleep 3; adb shell input tap 490 209; sleep 2; adb shell input tap 1150 400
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
plain;                               shot 32a-storst-hjem 3
home --ei signpos 0 --ei signsize 5 --ei topstatus 2 --es song light; at --es show nav
                                     shot 32b-storst-hjem-alt-stort 3
home --ei signsize 2 --ei signpos 3; shot 32c-storst-hjem-skilt-3 2
plain; windows 33
at --es show recents;                shot 33h-nylige-apper 3
plain
at --ef uiscale 1.0 --es show home; sleep 5
# Byttes i menyen: samme side skal stå der etterpå, i det andre utseendet
page SCREEN Look; sleep 3; adb shell input tap 490 209; sleep 2; adb shell input tap 338 373
                                     shot 29a-byttet-til-classic 6
at --es show home;                   shot 29b-classic-igjen 4
adb shell screencap -p /data/local/tmp/b.png; adb pull /data/local/tmp/b.png "$OUT/$SIM$TAG-29b-classic-igjen-2.png" > /dev/null
# Samtalevinduet bygges av musetjenesten, som ikke startes på nytt: det skal også være tilbake i Classic
at --es phonedemo ring --es show home; shot 29e-classic-samtale 3
at --es show home; sleep 1

cp "$OUT/logcat-stream.txt" "$OUT/logcat-showroom.txt"     # det kontrollen av Showroom ser på
SHOWROOM_TIL=$(adb shell "date '+%m-%d %H:%M:%S'" | tr -d '\r'); sleep 2      # neste ombygging hører til minnemålingen

# Den nye menyen i Classic (Theme → Classic, new menu): mot høyre, og tilbake samme vei
at --es look CLASSIC --ei menustyle 1 --es show home; sleep 5
at --es show menu;                   shot 34a-classic-ny-meny 4
adb shell input tap 504 297;         shot 34b-classic-ny-joystick 2
adb shell input tap 740 185;         shot 34c-classic-ny-pekeren 2
back; sleep 1; back;                 shot 34d-classic-ny-tilbake 2
adb shell 'input tap 504 297; input tap 504 297'
                                     shot 34e-classic-ny-to-raske 2
back; sleep 1; back; sleep 1
# Valgene: velg, og gå rett til en annen innstilling før menyen går tilbake selv. Da skal den bli stående der
page JOYSTICK Pointer; sleep 3
adb shell input tap 819 300;         shot 34f-classic-ny-valg-slider 2
adb shell 'input tap 705 315; input tap 236 362'
                                     shot 34g-classic-ny-valg-linjer 4
back;                                shot 34h-classic-ny-valg-tilbake 2
adb shell input tap 819 300; sleep 2
at --es phonedemo ring;              shot 34i-classic-ny-valg-samtale 3
at --es phonedemo none;              shot 34j-classic-ny-valg-etter-samtale 2
back; sleep 1
# Musa i ro mens siden byttes under den, med Snap to buttons av
at --ez mousedemo true --ei snap 0 --ei dotx 504 --ei doty 297 --es show menu --es menupage JOYSTICK --es menusub Pointer
                                     shot 34o-classic-ny-mus-rad 4
back;                                shot 34p-classic-ny-mus-i-ro-etter-tilbake 2
# Rulling med musa over kolonnen til venstre
page JOYSTICK 'Car buttons'; sleep 3; adb shell input swipe 236 600 236 250 600
                                     shot 34k-classic-ny-rullet 2
at --es show home; at --ef uiscale 1.3 --es show home; sleep 5
at --es show menu;                   shot 34l-classic-ny-storst-meny 4
page SCREEN Brightness;              shot 34m-classic-ny-storst-lysstyrke 3
at --es show home; at --ef uiscale 1.0 --es show home; sleep 5
# Tilbake til den originale, valgt i menyen selv
page SCREEN Look; sleep 3; adb shell input tap 819 206; sleep 2; adb shell input tap 1002 248
                                     shot 34n-classic-original-igjen 6
# Ikonene øverst, valgt for seg: de frittstående i Classic og de runde i Showroom, i hver størrelse, med musa på ett av dem (Snap av og Light)
at --es show home; at --es look CLASSIC --ei menustyle 0 --ei icontype 1 --es show home; sleep 5
for m in 0 1; do for s in 0 1 2; do
  home --ei signpos 0 --ei iconsize $s --ez mousedemo true --ei snap $m --ei dotx 918 --ei doty 63; shot 35-classic-frittstaende-$s-snap-$m 4
  home --ei dotx 960 --ei doty 400; sleep 3
done; done
at --es look SHOWROOM --ei icontype 0 --es show home; sleep 5
for s in 0 1 2; do home --ei iconsize 0 --ei roundsize $s; shot 35-showroom-runde-$s 2; done
home --ei roundsize 0; at --es look CLASSIC --ei icontype -1 --es show home; sleep 5
cp "$OUT/logcat-stream.txt" "$OUT/logcat-classic-meny.txt"

# Bilens vei i økt 4 (26. desember, 17:11), med musa i gang på hver side: Learning, hjem, Settings, Screen, Look, Tilbake. Uten rettelsene, med
# hver av dem, og med begge (sjekk-plasser.sh). Musetjenesten starter på nytt hver gang: som i bilen har Android da ikke begynt å melde endringer
at --es look CLASSIC --ei menustyle 1 --ei snap 1 --es show home; at --ef uiscale 1.15 --es show home; sleep 5
walk() { at --es walk "$1" --ei stops 8; sleep 8; }      # 0,9 s + 8 stopp på 0,7 s
for m in "true true" "false true" "true false" "false false"; do
  adb shell settings put secure accessibility_enabled 0; adb shell settings delete secure enabled_accessibility_services > /dev/null; sleep 2
  adb shell settings put secure enabled_accessibility_services no.carlink.launcher/no.carlink.JoyMouseService
  adb shell settings put secure accessibility_enabled 1; sleep 4
  at --ez pageold ${m% *} --ez netoff ${m#* } --es show menu --es menupage JOYSTICK --es menusub Learning; sleep 2; walk Learning
  at --es show home; sleep 1; walk Home
  at --es show menu; sleep 2; walk Settings
  adb shell input tap 504 371; sleep 2; walk Screen
  adb shell input tap 740 623; sleep 2; walk Look
  [ "$m" = "true true" ] && shot 36-plasser-uten-rettelsene 1
  back; sleep 2; walk Back
  at --es show home; sleep 2; at --es show drawer; walk Apps        # rett etter at All apps er åpnet
done
shot 36-plasser-med-rettelsene 1
at --es show home; at --ef uiscale 1.0 --es show home; sleep 5
cp "$OUT/logcat-stream.txt" "$OUT/logcat-plasser.txt"
grep -a 'mouse: demo walk ' "$OUT/logcat-plasser.txt" | sed 's/^.*mouse: //' || true      # også rett i kjøringens logg, om den skulle bli avbrutt
# All apps i de tre temaene: den nye menyen i Classic har den samme siden som Showroom, den originale Classic sin egen
at --es show drawer;                 shot 37-alle-apper-classic-ny-meny 4
at --es show home; at --es look SHOWROOM --es show home; sleep 5
at --es show drawer;                 shot 37-alle-apper-showroom 4
at --es show home; at --es look CLASSIC --ei menustyle 0 --es show home; sleep 5
at --es show drawer;                 shot 37-alle-apper-classic 4
at --es show home

# Minnet: samme vei i begge utseender (med den nye menyen i Classic: NEW, og med den andre ikontypen: CLASSIC-FLOATING og SHOWROOM-ROUND) fra ny start. Tre målinger hver, den midterste gjelder
memory() {
  local look=${1%-*} style=0 type=-1
  case "$1" in NEW) look=CLASSIC; style=1;; *-FLOATING) type=1;; *-ROUND) type=0;; esac
  at --es look $look --ei menustyle $style --ei icontype $type --es show home; sleep 5
  adb shell am force-stop no.carlink.launcher; sleep 1
  at --es show home; sleep 8
  # I ro (musikken på pause, musa stille): ingenting skal tegnes på nytt
  at --es song pause --es show home; sleep 5; adb shell dumpsys gfxinfo no.carlink.launcher reset > /dev/null
  sleep 10; adb shell dumpsys gfxinfo no.carlink.launcher | grep -m1 "Total frames rendered" | grep -oE '[0-9]+' > "$OUT/ro-$1.txt"
  at --es song dark --es show home; sleep 1
  page JOYSTICK Pointer; for i in 1 2 3; do sleep 3; adb shell dumpsys meminfo no.carlink.launcher > "$OUT/minne-$1-meny-$i.txt"; done
  at --es show drawer; sleep 4
  for i in 1 2 3; do sleep 2; adb shell dumpsys meminfo no.carlink.launcher > "$OUT/minne-$1-apper-$i.txt"; done
  at --es show home; sleep 5
  for i in 1 2 3; do sleep 2; adb shell dumpsys meminfo no.carlink.launcher > "$OUT/minne-$1-$i.txt"; done
}
memory SHOWROOM; memory SHOWROOM-ROUND; memory CLASSIC-FLOATING; memory NEW; memory CLASSIC
pss() { grep -hm1 "TOTAL PSS\|^ *TOTAL " "$1" | grep -oE '[0-9]+' | head -1; }
{
  echo "Minne i hvert utseende, NEW = Classic med den nye menyen (PSS i kB, samme vei fra ny start):"
  for l in CLASSIC CLASSIC-FLOATING SHOWROOM SHOWROOM-ROUND NEW; do
    mid() { for i in 1 2 3; do pss "$OUT/minne-$l$1-$i.txt"; done | sort -n | sed -n 2p; }
    # Midterste måling med menyen åpen, delt opp (Androids «App Summary»)
    part() { for i in 1 2 3; do grep -m1 "^ *$1:" "$OUT/minne-$l-meny-$i.txt" | grep -oE '[0-9]+' | head -1; done | sort -n | sed -n 2p; }
    echo "  $l: hjemme etterpå $(mid ""), med menyen åpen $(mid -meny) (grafikk $(part Graphics), native $(part "Native Heap"), java $(part "Java Heap"), kode $(part Code))"
    echo "       med All apps åpen: $(mid -apper) (målingene: $(for i in 1 2 3; do pss "$OUT/minne-$l-apper-$i.txt"; done | paste -sd' '))"
    echo "       hver måling med menyen åpen: $(for i in 1 2 3; do pss "$OUT/minne-$l-meny-$i.txt"; done | paste -sd' ')"
  done
  echo "Bilder tegnet på 10 s i ro (musikk på pause, musa stille): Classic $(cat "$OUT/ro-CLASSIC.txt"), Showroom $(cat "$OUT/ro-SHOWROOM.txt"), ny meny i Classic $(cat "$OUT/ro-NEW.txt"), frittstående ikoner i Classic $(cat "$OUT/ro-CLASSIC-FLOATING.txt"), runde i Showroom $(cat "$OUT/ro-SHOWROOM-ROUND.txt")"
} > "$OUT/minne-utseende.txt"

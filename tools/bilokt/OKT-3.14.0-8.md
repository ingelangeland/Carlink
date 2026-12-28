# Bil-økt 8 for 3.14.0: `3.14.0-beta-samlet9`

Bygg: `bil-3140` f34f011 (0c350315…, 589 tester 0 feil, lint 0 feil, versionCode 434). På skjermen fra før: `samlet8`. Veien tilbake: `CarLink-beta-samlet8.apk` eller `CarLink-3.13.0-publisert.apk` med `install -r -d`, og «Music drop ratio while Navigation» på 79.
Bare det som er endret siden `samlet8`, prøves: myk demping når Google Maps snakker (2.72), og det den deler kode med: vakten (`StartGuard`, ryggekameraet) og spenningsleseren.

## Før (fra PC-en)
1. PC på hotspoten, koble til, lagre loggen, mål minne `for` med `bil-maal.sh`. Les også minne og prosessor for vakten:
   `p=$(pgrep -f no.carlink.StartGuard | head -1); dumpsys meminfo $p | grep TOTAL; cut -d' ' -f14,15 /proc/$p/stat`
2. Si fra at musa blir borte noen sekunder. Installer. Ikke force-stop. Vent på ny linje «mouse service connected» og «start guard active».

## Med eieren, én eller to ting om gangen
| # | Gjør | Skal skje | Loggen |
|---|---|---|---|
| 1 | Innstillingen fortsatt på **79**: start en rute | Musikken dempes som før, ikke dobbelt | `off (the car screen turns the music down itself: 79 of 100)` |
| 2 | Eieren setter **100**. Start en rute med flere setninger, to ganger | Mykt ned, jevnt mellom setningene, mykt opp | `on (…: 100 of 100)`, `music down`, `kept down`, én `music up`. Ingen opp mellom setninger under 1,5 s |
| 3 | Neste sang mens Maps snakker | Den nye sangen starter lavt | `kept down, new song` |
| 4 | R mens Maps snakker, så P. To ganger | Kameraet som før | ingen `start guard stopped`, REVERSE som vanlig |
| 5 | Én samtale | Som før | |
| 6 | Hvis det passer: Google Maps på alltid mørkt tema (2.71) | Eieren sier om starten hakker mindre | `maps-start.sh … felt` før og etter |

Les av: `ms after Maps took the sound` i hver `music down`. I prøven fra PC-en var første setning grei. Kommer musikken merkbart for sent ned, er det en feil.

## Etter
Minne og prosessor for vakten på nytt (samme kommando), hovedtallene med `bil-maal.sh`, 0 krasj. Lagre loggen.
Innstillingen blir stående på 100 bare hvis eieren godkjenner 2–5. Ellers tilbake til 79.

**Vet vi ikke ennå:** om `SETTING_MIXNAVI_SCALE` blir 100 når eieren setter 100 (antatt; ellers kan første setning bli udempet).

**Kjent, eieren har fått vite det:** på 100 dempes bare YouTube Music. Er alle valgene som holder vakten i gang av, dempes ingenting.

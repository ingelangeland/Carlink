# Bil-økt 1 for 3.15.0: `3.15.0-beta-stil1`

Bygg: `bil-3150` fdb7c34 (526dab8a…, 597 tester 0 feil, lint 0 feil, versionCode 436). Veien tilbake: `CarLink-3.14.0-publisert.apk` med `install -r -d`.
Bare det som er endret siden 3.14.0, prøves: telefon, meldinger, varsler og samtale i ny stil (2.62), og firkantet hjemskjerm (2.74).

## Før (fra PC-en)
1. PC på telefonens nett, koble til (adressen skifter; let etter port 7575), lagre loggen, mål minne med `vakt.sh` på hjemskjermen.
2. Mål jevnheten i 3.14.0 først, hvis den eller `samlet9` står der: `dumpsys gfxinfo no.carlink.launcher reset`, åpne og lukk telefon, meldinger og varsler 5 ganger hver, les av.
3. Si fra at musa blir borte noen sekunder. Installer. Ikke force-stop. Vent på ny linje «mouse service connected».

## Med eieren, én eller to ting om gangen
| # | Gjør | Skal skje |
|---|---|---|
| 1 | Se på hjemskjermen | Firkantet, også oppstartsbildet ved neste bilstart |
| 2 | Åpne telefonen, meldinger og varsler. Rull litt | Lett å lese, også i sol; ingenting hopper eller hakker |
| 3 | Trykk én gang på et navn, og så utenfor | Grønt telefonikon og «Press again to call»; det ringer ikke |
| 4 | Kontakter: tast et navn på tastaturet | Treffene merkes grønt; tallene går greit å treffe med musa |
| 5 | La noen ringe: se på «det ringer», svar, legg på | Kortet øverst på midten; skilt, pilboks og svingen fri; lyden som før |
| 6 | La noen sende en melding, først på hjemskjermen, så på kartsiden | Kortet øverst; svingen i Google Maps øverst til venstre er fri. «Open» åpner samtalen |
| 7 | Hjem og Meny på rattet/joysticken mens et vindu er åpent | Lukker det, som før |
| 8 | R mens telefonvinduet er åpent, så P | Ingenting over kameraet |
| 9 | «Phone menu size» på Full screen, åpne telefonen, og tilbake til Pop-up | Fyller skjermen; Pop-up som før |

## Målinger som avgjør
- Jevnhet: `dumpsys gfxinfo no.carlink.launcher` etter 5 åpninger av hvert vindu. Ikke dårligere enn før (andel trege bilder og 90 %-tiden).
- Minne: høyst +10 MB mens et vindu er åpent, tilbake etterpå. Måles likt før og etter, på hjemskjermen.
- 0 krasj i loggen.

## Avvik fra tegningen eieren skal få vite om
«‹» lukker vinduet. Uten siste anrop får favorittene hele bredden. Står skiltet eller pilboksen i veien, flyttes kortet litt til siden. Bokstavkulene beholder dagens farger per navn.

# Musikksiden med Google Maps i bilen

Prøveversjon `3.14.0-beta-musikkart`. Eieren bruker bare joystick-musa. Koordinatoren gir én eller to ting om gangen.

## Koordinatoren, fra PC-en (Git Bash)
- Måling, ca. 5 s, bare lesing: `adb -s <skjerm> shell sh -s <merke> < tools/musikkart/bil-maal.sh >> bilokt-resultat/musikkart.txt`
- Svar på flyt og minne: `bash tools/musikkart/kart-tall.sh bilokt-resultat/musikkart.txt`
- Svar på R, bil av/på og taster: `bash tools/musikkart/logg-svar.sh <carlink-logg> <fra hh:mm>`
- Ta vare på APK-en og innstillingene skjermen har nå.

- **Først av alt, før eieren prøver (2 min):** åpne kartsiden, og kjør `adb -s <skjerm> shell sh < tools/musikkart/tast-prove.sh`. Den skal svare
  «SVAR: tastene stoppes». Loggen skal vise `key window placed on the map's display …`, `key window has the keys` og `5 Tab/Enter from the car stopped before Maps`.
  Svarer den «virker ikke», er trykk i kartet ikke i orden, og eieren trenger ikke prøve det.

## Før installasjonen
| Nr. | Gjør | Hvorfor |
|---|---|---|
| F1 | Mål `for` på hjemskjermen | Minnet i dag |
| F2 | **Film R én gang fra hjemskjermen, uten feltet** | Det lilla glimtet (c): var det der fra før? |

## Eieren
| Nr. | Gjør (musa) | Godt nok | Loggen |
|---|---|---|---|
| M1 | Trykker på coveret | Kart og musikk som i tegningen, uten blink | `field opened`, `first picture … ms` |
| M2 | **Music** til den blir grå, så **Map** til den blir grå | Fire visninger, kartet starter ikke på nytt mellom de tre med kart. **Dekker Map/Music-knappene noen av Maps' egne knapper øverst til høyre i «bare kart»?** Se også etter med en rute i gang (M6) | `view: …`, `resized` |
| M3 | Songs og Favorites i alle tre størrelser, og ut igjen med Meny | Ett steg tilbake om gangen, siden blir stående | `back → one step in the music window` |
| M4 | Trykker på et sted i kartet, så Meny | Stedskortet lukkes. Meny når ingenting er åpent: hjemskjermen | `Maps was left with Back` |
| M5 | Sender et sted fra telefonappen, og ett med «Del» fra Google Maps: **a)** kartsiden framme **b)** hjemskjermen framme **c)** mens en rute går | Stedet kommer i kartet uten trykk på skjermen, og ruten er med. a: samme visning, b: bare kart | `share link from the phone: found`, `link-opened`, aldri `link-refused` |
| M5b | Trykker i Maps' søkefelt i kartet | Ventet: tastaturet kommer **ikke** (CarLink holder tastene). Steder sendes fra telefonen | – |
| M5c | Åpner Maps fra pilboksen, favorittene, All apps, app-veksleren og knappen på rattet/joysticken hvis den er satt | Alltid kartsiden, aldri vanlig Maps | `… : the map page` |
| M6 | Starter en kort rute i feltet, bytter visning, trykker Hjem | Ruten og stemmen fortsetter | `Maps put behind` |
| M7 | R i 5 s, så P. **Tre ganger**, den første **filmes** | Ikke noe lilla inn i R. Siden kommer rett tilbake, aldri vanlig Maps imellom | `before-camera CarLink has the focus`, `out of reverse → CarLink` |
| M7b | Med kartet framme: en samtale, legg på, så R og P med en gang etterpå. Så R først, og en samtale rett etter | Kameraet kommer som før, og kartsiden er tilbake begge ganger | `out of reverse → CarLink`, `after the phone` |
| M8 | Drar kartet i 15 s i visningen «bare kart», og i vanlig Maps. **Tre ganger hver**, annenhver gang | Kjennes likt | Mål `felt1`–`3` og `vanlig1`–`3` **mens** det dras |
| M9 | Slår bilen av i 30 s og på med **bare kart**, så **A**, så **B** framme | Samme visning kommer tilbake uten trykk. Noter hvor lenge vanlig Maps ses, om det ses. **Startbildet viser hjemskjermen: noter om det synes før kartet kommer** | `the map and the helper are closed`, `field opened`, `showing CarLink (the map page …)` |
| M9b | Det samme med **bare musikk**, og med **YouTube Music** framme | Hjemskjermen. Musikken starter som før | `next at the car start: the home screen` |
| M9d | Slår bilen av, sender et sted fra telefonen med en gang, venter 30 s og slår på | Skjermen forblir av. Stedet kommer i kartet når bilen er på, én gang | `kept until the car is on`, så `link-opened` én gang |
| M9c | Bil av med en **rute i gang** | Bare for å vite det: er ruten der etterpå, og hva viser Maps? | `arrow shown` etter starten? |
| M10 | Hjem. Vent 10 s | – | Mål `etter`: én skjerm, ingen hjelper |

Prøv også, når det er tid: ruller og to raske trykk over kartet · nytt navn på en spilleliste mens kartet vises (tastaturet skal gå til navnet) · en samtale mens siden står.

## Kravene
Etter R 3 av 3 · bil av/på 3 av 3 · 0 Tab/Enter inn i Maps · kameraet ikke senere enn i dag (494–561 ms) · høyst 40 MB mer etterpå · minst 80 % av bildene i vanlig Maps, snitt av tre.

## Ventet, ikke feil
- Magneten finner ikke knappene inne i kartet: Android 9 forteller den bare om hovedskjermen. Pekeren og trykkene skal likevel treffe.
- Vanlig Maps skal ikke ses ved bilstart. Loggen: `the screen's own start of Google Maps was stopped before it opened`. Slapp den fram: `early look`, og kartsiden etter ca. 0,5–1 s.
- Ruten er trolig borte etter bil av: 27. des. var rutevarselet fra Maps ikke der da CarLink startet igjen.
- Vanlig Maps åpnes hvis kartsiden ikke får i gang kartet. Loggen sier `normal Google Maps instead`.

## Tilbake
Installer APK-en fra før med `adb -s <skjerm> install -r -d <fil>`. Ingen lagrede data må ryddes: valget av visning ligger i en egen innstilling som eldre versjoner ikke leser.

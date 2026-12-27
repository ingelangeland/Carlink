# Musikksiden med Google Maps i bilen

Prøveversjon `3.14.0-beta-musikkart`. Eieren bruker bare joystick-musa. Koordinatoren gir én eller to ting om gangen.

## Koordinatoren, fra PC-en (Git Bash)
- Måling, ca. 5 s, bare lesing: `adb -s <skjerm> shell sh -s <merke> < tools/musikkart/bil-maal.sh >> bilokt-resultat/musikkart.txt`
- Svar på flyt og minne: `bash tools/musikkart/kart-tall.sh bilokt-resultat/musikkart.txt`
- Svar på R, bil av/på og taster: `bash tools/musikkart/logg-svar.sh <carlink-logg> <fra hh:mm>`
- Ta vare på APK-en og innstillingene skjermen har nå. Sjekk at CarLinks tastatur er valgt: med et annet stoppes ikke Tab og Enter (loggen sier fra).

## Før installasjonen
| Nr. | Gjør | Hvorfor |
|---|---|---|
| F1 | Mål `for` på hjemskjermen | Minnet i dag |
| F2 | **Film R én gang fra hjemskjermen, uten feltet** | Det lilla glimtet (c): var det der fra før? |

## Eieren
| Nr. | Gjør (musa) | Godt nok | Loggen |
|---|---|---|---|
| M1 | Trykker på coveret | Kart og musikk som i tegningen, uten blink | `field opened`, `first picture … ms` |
| M2 | **Music** til den blir grå, så **Map** til den blir grå | Fire visninger, kartet starter ikke på nytt mellom de tre med kart | `view: …`, `resized` |
| M3 | Songs og Favorites i alle tre størrelser, og ut igjen med Meny | Ett steg tilbake om gangen, siden blir stående | `back → one step in the music window` |
| M4 | Trykker på et sted i kartet, så Meny | Stedskortet lukkes. Meny når ingenting er åpent: hjemskjermen | `Maps was left with Back` |
| M5 | Trykker i Maps' søkefelt | Tastaturet kommer. Hvis ikke: Maps fra hjemskjermen i hele skjermen | – |
| M6 | Starter en kort rute i feltet, bytter visning, trykker Hjem | Ruten og stemmen fortsetter | `Maps put behind` |
| M7 | R i 5 s, så P. **Tre ganger**, den første **filmes** | Siden kommer rett tilbake, aldri vanlig Maps imellom | `out of reverse → CarLink` |
| M8 | Drar kartet i 15 s i visningen «bare kart», og i vanlig Maps. **Tre ganger hver**, annenhver gang | Kjennes likt | Mål `felt1`–`3` og `vanlig1`–`3` **mens** det dras |
| M9 | Åpner siden med kart, slår bilen av i 30 s og på. **Tre ganger** | Samme side med kartet kommer tilbake | `the map and the helper are closed`, `field opened` |
| M10 | Hjem. Vent 10 s | – | Mål `etter`: én skjerm, ingen hjelper |

Prøv også, når det er tid: ruller og to raske trykk over kartet · nytt navn på en spilleliste mens kartet vises (tastaturet skal gå til navnet) · en samtale mens siden står.

## Kravene
Etter R 3 av 3 · bil av/på 3 av 3 · 0 Tab/Enter inn i Maps · kameraet ikke senere enn i dag (494–561 ms) · høyst 40 MB mer etterpå · minst 80 % av bildene i vanlig Maps, snitt av tre.

## Ventet, ikke feil
- Magneten finner ikke knappene inne i kartet: Android 9 forteller den bare om hovedskjermen. Pekeren og trykkene skal likevel treffe.
- Vanlig Maps kan ligge foran etter en bilstart (d): skjermen starter det selv. Rettes i en egen endring.

## Tilbake
Installer APK-en fra før med `adb -s <skjerm> install -r -d <fil>`. Ingen lagrede data må ryddes: valget av visning ligger i en egen innstilling som eldre versjoner ikke leser.

# Bil-økt 4 for 3.14.0: bilstart, delte lenker, R med svart bakgrunn, avtalelista (kjørt 27. des. 21:15–21:32)

Bygg: `3.14.0-beta-samlet3` = `bil-3140` fba31d2 (`bil-musikk-kart` 544d362 + `bil-kalender-rull` 6cc523d). 552 tester, lint 0 feil; 3 tester feiler når rettelsene for bilstart og Hjem tas bort. APK `bilokt-resultat/CarLink-beta-samlet3.apk` (eafab466…, 434).
Godkjent før og ikke endret siden: visningene, trykk i kartet, statuslinja, månedsglidet. Prøves ikke på nytt, bare et kort blikk underveis.
Eieren bruker bare musa. Hent CarLink fram med HJEM-tasten. PC-en kan bytte Wi-Fi når bilen slås av: sjekk IPv4 (10.45.x) før adb.

**Fra PC-en først:** logg og innstillinger tas vare på, mål `for`. Installer, versjon og ny linje «mouse service connected». Systemloggen tas opp. Kartsiden fram, `tast-prove.sh` (15 s).

| Nr. | Eieren gjør | Godt nok |
|---|---|---|
| 1 | Bil av ett minutt og på, **tre ganger**: kart + musikk, bare kart, hjemskjermen | Samme side tilbake av seg selv, vanlig Maps ikke eller knapt synlig, musikken og telefonen kommer, musa virker. Loggen: `asking for CarLink's screen`, `CarLink's screen asked for … ms after the process started` |
| 2 | R og P to ganger fra kartsiden, den første filmes. Så to ganger fra hjemskjermen | Ikke noe lilla (bakgrunnsbildet er svart nå). Kameraet: START → Displayed med og uten kart |
| 3 | Deler fem steder/ruter fra telefonen | 5 av 5. Feiler en, står svarkode og grunn i loggen |
| 4 | Fra PC-en: Hjem mens kartsiden åpnes, vent 15 s | Hjemskjermen blir stående |
| 5 | Kalenderen: rulleknapp over avtalene, så over måneden; hold; øverst og nederst; trykk på en dag rett etter rulling | Bare det musa står over, ruller. Lista skifter aldri måned |

**Etterpå:** Hjem, vent 10 s, mål `etter`. Feiler start, musikk, mus eller kamera: utgitte 3.13.0 legges tilbake. Går alt bra, kan testversjonen bli stående til 3.14.0 er ute, hvis eieren vil.

## Resultat
**Alt virker, bortsett fra noen helt ferske delingslenker.** Rådata: `bilokt-resultat/okt13-3140-20261227/`.

| Hva | Resultat |
|---|---|
| Bil av og på | ✓ 3 av 3: vanlig Maps stoppet før den vistes, kartsiden først, musikken av seg selv. Tilfellet fra 18:18 (CarLink ikke i gang ved oppvåkning) kom ikke, så den delen er bare testet på PC-en |
| R og P | ✓ eieren: lilla «helt borte». Siden tilbake på 366–400 ms |
| Kameraet, START → bilde | med kart 399 og 395 ms, fra hjemskjermen 294, 320 og 321 ms: ca. 85 ms senere med kart. Eieren avgjør om det er greit |
| Delte steder og ruter | ✗ 3 av 10 feilet: Google svarte 404, trolig fordi lenken var helt fersk. Kartet bytter rute riktig (prøvd fra PC-en) |
| Hjem mens kartet åpnes | ✓ hjemskjermen blir stående |
| Avtalelista | ✓ eieren: «Ja, alt virker», 19 rullinger i loggen |
| Minne | 69 MB rett etter start, 131 MB etterpå. Ikke sammenlignbart; tidligere økter 106–119 før og 121–140 etter |

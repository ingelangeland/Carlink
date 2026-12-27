# Bil-økt for 3.13.0 (ikke kjørt)

Skjerm: `bilokt-resultat/CarLink-beta-samlet2.apk` (0b18f086d301360c…). Telefon: `CarLink-Sender-beta-samlet2.apk` (342a017c5f752f24…). `bil-3130`: skjermen acf9e05, telefonen ea8af43 (skjuler avslåtte avtaler), versionCode 430, 480 kjernetester, lint 0.
Turnus: `Turnus-beta-carlink.apk` (gren `carlink-rotasjon` 6c4132a). Jobben `bil-kalender` grønn (52106205133). Full test: 52111574894, grønn unntatt tunneltesten (veidata kunne ikke hentes, nettfeil i emulatoren).
Veien tilbake: 3.12.0 fra `siste` på begge (samme versionCode), Turnus 1.7 fra sin utgivelse.

## A. Hjemme på telefonen (eieren), før bilen
1. Legg inn CarLink-telefonfila og Turnus-fila over de gamle. Aldri avinstaller: da går turnusen tapt.
2. Åpne Turnus én gang, og se at turnusen er som før.
3. Åpne CarLink, og svar ja på spørsmålet om kalenderen (kommer bare når «Calls and messages» er på).

## B. I bilen, parkert
0. Fra PC-en: `pm list features | grep secondary` og Maps-versjonen. Mangler `android.software.activities_on_secondary_displays`, kan ikke Maps stå i musikksiden på den måten (2.26): si det til eieren, og prøv ikke mer der.
1. Lagre innstillinger og logg, installer skjermversjonen, «mouse service connected» som ny linje, start opptak.

| Nr. | Eieren gjør | Godt nok |
|---|---|---|
| K1 | Trykk på klokka | avtalene stemmer med telefonens kalender i dag og neste uke; jobb, reisedager og «days to» stemmer med Turnus-appen |
| K2 | Trykk på dager, neste måned, Today, Meny, åpne igjen, Hjem | Meny går tilbake, Hjem lukker; musa treffer dagene |
| K3 | Endre turnusen i Turnus-appen, se på skjermen, endre tilbake | skjermen følger innen noen sekunder. `calendar: rotation received` |
| K4 | Legg til en avtale på telefonen | den kommer innen ca. 15 s |
| K4b | Har eieren en avtale med svaret nei: se etter den | den vises ikke; andre vises. Loggen på telefonen: «declined left out» |
| K5 | Hotspot av i 20 s med kalenderen åpen, så på | turnusen står, avtalene borte, og kommer igjen |
| K6 | App-veksleren (hold Meny) | nytt utseende; åpne en app og lukke en app virker; minnetallene kommer |
| K7 | Lexus-systemet: Meny ett trykk, to trykk, hold; så to trykk på Hjem | Lexus reagerer selv, CarLink kommer aldri fram; Hjem tar tilbake. Hva gjør Lexus på to trykk og hold? |
| K7b | Velg «Messages» for hold på Legg på (Settings → Joystick → Car buttons). Hold i CarLink og over Maps, to ganger hver; ett trykk med meldingene åpne; hold med samtalene åpne; hold i R | åpner og lukker; Maps blir stående; ett trykk lukker; i R åpnes ingenting |
| K8 | Meny og Hjem ellers: ett, to og hold på hjemmeskjermen og i Maps | som før |
| K9 | Rygging to ganger, også med kalenderen åpen | kameraet kommer; kalenderen eller hjemmeskjermen er der etterpå |
| K10 | Bil av og på | start, musa, telefonen og musikken som før |

Fra PC-en: `calendar opened (… ms)`, lesetiden på telefonen («read in … ms»), minne før kalenderen åpnes og etter at den er lukket, og at loggen ikke har avtaletekst.

## Resultat
**Del A, 27. des.:** CarLink `samlet2` og Turnus-testfilen lagt over på telefonen, eieren: «Ja, alt er bra» (installert, turnusen som før). At kalenderen er tillatt, sees først i loggen i bilen.

(del B fylles ut)

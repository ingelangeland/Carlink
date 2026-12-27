# Bil-økt for 3.12.0

Testversjon: `bilokt-resultat/CarLink-beta-samlet3.apk` (`bil-3120` d75b31a, sha256 4b59097d5a5645e3…, versionCode 424). Full test 52092284054: alt grønt. 452 kjernetester, lint 0.
Veien tilbake: 3.11.1 (utgitt). Telefonen: 3.11.1 er nok. Parkert hele veien; én eller to ting om gangen til eieren.

## A. Fra PC-en først
1. Skjermen funnet (port 7575), 3.11.1 eller `samlet7` på den, lagre innstillingene. Si fra til eieren før installering: musa blir borte et øyeblikk. Ingen force-stop etterpå. «mouse service connected» som ny linje.
2. Start opptak av bilens meldinger (rå) og systemloggen.

## B. Bekreftes før noe annet (avgjør resten)
| Nr. | Eieren gjør | Leses i loggen | Godt nok |
|---|---|---|---|
| B1 | I P, bilen på: tråkk og slipp bremsen tre ganger | `51 8 0 10 …`: sjuende tall 81 / 80 | følger foten straks hver gang. Ellers: svart inn i R prøves IKKE, og slås av i koden |
| B2 | Hold Legg på i ca. 2 s, tre ganger, uten samtale | `hang-up: … raw …` | hva bilen sender under hold; slipp kommer hver gang; ingen «two presses» av ett hold |

## C. Eieren prøver
| Nr. | Hva | Godt nok |
|---|---|---|
| C1 | Svart inn i R, 5–6 ganger med foten på bremsen, så ut til P og D | intet glimt av fabrikkens bilde; `black before the camera … gone` under 0,8 s; kameraet ikke senere enn før (ca. 0,47 s fra signalet til vinduet); vanlig retur |
| C2 | Legg på: ett trykk, to raske | telefonmenyen som før; «What is wrong?» som før |
| C3 | Legg på – hold satt til f.eks. Music view: kort trykk, så hold | menyen ved kort trykk, Music view ved slipp etter hold; menyen blinker ikke |
| C4 | Magneten: Joystick → Pointer → Light up the nearest button på. Hjemmeskjermen, All apps, en menyside, så Maps | eieren avgjør. I Maps som før. Loggen: `light magnet: …` |
| C5 | App-veksleren åpen i 15 s | minnetallene kommer; ingen `ps` etter lukking |
| C6 | Bil av og på | musa, telefonen og musikken som før; `trip:`-linjer rett etter start |
| C7 | Bare hvis eieren vil: tom kø (han mister køen han har nå) | se PLAN 2.1æ. Kan ikke sikkert tømmes på kommando |

Fra PC-en imens: gfxinfo på hjemmeskjermen, 14 s med musikk og 14 s med musa over ikonene; minne.
Ikke prøvd uansett: hold i en ekte samtale (skal ikke gjøre noe), samtalevinduet og meldingskortet i en ekte samtale.

## Resultat, 27. des. 2026 kl. 11:47–12:00 (`samlet3`)
- **B1 bremsen: bestått.** 81 / 80 fulgte foten tre av tre ganger.
- **B2 hold:** bilen sender bare 1 ved trykk og 0 ved slipp, ingenting imellom. Fem hold på 3,3–4,9 s.
- **C1 svart inn i R: bestått, 6 av 6** (borte 508–548 ms etter signalet, bilens vindu 458–490 ms, som før). Retur 306–325 ms etter spaken. **Feil 11:49:36:** sikringen hentet kameraet unødvendig i 3,3 s fordi reverssignalet hang 4,8 s etter P. Rettes (`etter-rygging`, `bil-sikring`).
- **C2:** to trykk virket 11:55:45.
- **C3 hold: ikke bestått.** Eieren holdt 4,9 og 4,7 s, og 3-sekundersgrensen forkastet dem. Eieren: «det som ska skje må skje av seg selv når tiden er der». Rettes (`noe-er-feil`, `bil-leggpaa-2`): utføres etter 650 ms mens knappen holdes.
- **C4 magneten: eieren «liker den».** 27 trykk, 0 bom i økta; magneten avgjorde tre. Kjøring ikke prøvd. Står på.
- **C6 bilstart: loggen ser riktig ut** (musa 1,2 s før hjemmeskjermen var klar til bruk, telefon 7,7 s, musikk 4 s etter play). `trip:` kom ved neste start med riktige tall. Eieren har ikke sagt noe om den ennå.
- Ikke prøvd: C5 app-veksleren, C7 tom kø, Maps med magneten på (ikke nevnt av eieren).

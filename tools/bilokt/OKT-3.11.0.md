# Bil-økt 3.11.0 – sjekkliste (24. desember 2026)

Kjøres av koordinatoren; eieren gjør det som står i «Eier gjør». Parkert, motoren i gang, PC-en på telefonens hotspot. Ca. 50 min + kjøretur.
Telefonen beholder 3.10.0. Apper i `bilokt-resultat\`: `CarLink-beta-kartvindu.apk`, `CarLink-beta-showroom.apk` (3.11.0-beta-showroom, `bil-showroom`),
reserve uten Showroom: `CarLink-beta-samlet.apk` (`bil-3110` 79e2795),
`CarLink-3.10.0-publisert.apk` (veien tilbake). Alle har bygg 375: `adb install -r -d`.
**Eieren 25. des.: «vi teste allt utenom ting som har med samtale og sms».** Ingen ringer, ingen SMS sendes. Resten tas i rekkefølge.
**Eieren styrer med joysticken, ikke med fingrene** (25. des.): be aldri om fingerdrag eller to fingre. Det som kan gjøres fra PC-en, gjør koordinatoren; eieren får én ting om gangen.
Etter hver installering: ingen tvungen stopp, og se etter en **ny** linje «mouse service connected» før neste steg.

| # | Hva | Eier gjør | Godt nok |
|---|---|---|---|
| 0 | Finn skjermen, les versjon, ta vare på loggen (3.10.0) | sier «i bilen» | 3.10.0 på begge |
| 1 | Kartprøven: `tools/kartlab/SJEKKLISTE-KART.md` på `bil-kartvindu-lab`. Mangler skjermen egenskapen i punkt 0 der: hopp over | drar og zoomer i kartet | se lista |
| 2 | Installer `CarLink-beta-showroom.apk` | – | musa virker, versjonen er 3.11.0-beta-showroom, utseendet er Classic og helt som før |
| 3 | Pause huskes (2.1ø): pause, vent 15 s, CarLink startes på nytt | setter på pause | musikken er stille etterpå |
| 4 | Blink (2.18) i dørvinduet, og i telefonmenyen når den likevel åpnes i punkt 5. **Samtalevinduet: utelatt** | åpner og lukker en dør | ingen blink når de lukkes |
| 5 | «Noe er feil» (2.13): ti dobbelttrykk på Legg på, noen langsomme (ca. 0,6 s) | trykker, velger, lukker også med Meny | valget kommer hver gang; ett trykk virker som før |
| 6 | **Utelatt av eieren** (Legg på i en ekte samtale). Ikke prøvd i bil: si det før eieren svarer ja til versjonen | – | – |
| 7 | Magneten (1.17), parkert: Off → Glide 25 % → Nearest 25 %, ti trykk på hver | sier hva som føles best | roligere enn Fast response, ingen feil trykk |
| 8 | Bilstart (2.23): skjermens innstillinger åpne, bilen av i minst 2 min, på igjen | trykker **ingenting** etter start | hjemmeskjermen kommer selv, musa virker, musikken starter |
| 9 | Vanlig bilstart: CarLink foran, av i 2 min, på | ingenting | som før, ingen ekstra bytting |
| 10 | Bilstart med innstillingene åpne, rett i revers | setter i R med en gang | kameraet står i fred. Kjent: innstillingene kan ligge igjen etterpå |
| 11 | Les loggen: `screen on:`, `showing CarLink`, `smart magnet … cost`, `mark:`-linjer, `perf:`, feil fanget, minne mot 3.10.0 | – | 0 feil, ingen tall verre |
| 12 | Kjøretur med den magneten eieren valgte | kjører som vanlig, sender logg etterpå | treffer lettere, ingen feil trykk |

## Showroom (2.27), etter punkt 7, parkert (ca. 15 min)
Før S1 legger koordinatoren `menu-car.img` og `logo.img` fra `bilokt-resultat\showroom-bilder\` i appens `files/carviews/` (samme eier og rettigheter som
filene som ligger der; dørbildene røres ikke). Eieren skal **ikke** sende dem fra telefonen: 3.10.0 der ville erstattet dørbildet.

| # | Hva | Eier gjør | Godt nok |
|---|---|---|---|
| S1 | Settings → Screen → Look → Showroom | velger selv | samme side står der etterpå, lydbølgen går, bilen vises i menyen |
| S1b | **Tidlig, bilen parkert:** meldinger som kort og i full skjerm, ett trykk på en samtale, tre ganger. Bakgrunn: Android 14-emulatoren krasjet her, Android 9 gjorde det ikke | åpner, trykker, lukker | ingen omstart eller svart skjerm. Feiler det: bytt til Classic og ta vare på loggen; hjelper ikke det, legg inn `CarLink-beta-samlet.apk` |
| S2 | Menyen: Joystick → Pointer → tilbake, flere ganger, også to raske trykk | bruker joysticken | glir jevnt, ingen merkbar venting. Logg: `menu glide …`, «drawn in» og «late» |
| S3 | Hjemmeskjermen: musa over ikoner, favoritter og musikk-knapper | sier om det er lett å se og treffe | vokser, naboer står stille, ingen feil trykk |
| S4 | Magneten i Showroom med den måten eieren valgte i punkt 7 | ti trykk | like god som i Classic |
| S5 | Cover dimming 0 / 30 / 100, Icon colours, Icon background | velger det som er best | endres med en gang, lett å lese på lyst cover |
| S6 | Musikk av, eller sang uten cover | setter på en slik sang | logoen kommer etter ca. 3 s, coveret tilbake med neste sang |
| S7 | Telefonmenyen (ingen ringer): også **meldinger i full skjerm**, og ett trykk på en kontakt og en notifikasjon (valgt rad); så en dør, All apps, nylige apper | åpner og lukker | riktig stil, skiltet dempes ikke, ingen blink |
| S8 | Rett i revers med Showroom på | setter i R | kameraet alene, ingenting av CarLink oppå |
| S9 | Tilbake til Classic, og valgt utseende på igjen | velger | Classic som før. Punkt 8–12 kjøres med det eieren vil bruke |

- Samtalevinduet og meldingskortet i Showroom prøves ikke her (eierens valg). Si det før eieren svarer ja.
- Mål: minne og bilder i ro i begge utseender. Er noe dårlig i Showroom, kan 3.11.0 gå ut uten: bruk reserven.

## Kort økt 2: `3.11.0-beta-rettet` (5a1308a på `bil-3110-rett`), parkert, ca. 15 min + kjøretur
Bare det som er endret siden 0dcc0d1. Eieren bruker joysticken. Installer `CarLink-beta-rettet.apk` med `adb install -r -d`, ingen tvungen stopp, se etter ny linje
«mouse service connected». Bilbildene ligger der alt (kopi i `bilokt-resultat/okt-3110-20261225/carviews`).

| # | Hva | Eier gjør | Godt nok |
|---|---|---|---|
| R1 | Settings: bytt mellom Joystick, Screen og Updates, og mellom Pointer og Car buttons | trykker i linjen øverst | linjen står stille, bare innholdet byttes. Logg: `menu glide`, «late» |
| R2 | Menysidene (2.31): Display, Look, Brightness, Pointer | leser, åpner et par valg | ryddig, lett å se hva som er valgt |
| R3 | Slider: Brightness → Night level, prøv to nivåer på rad | velger, venter | lyset følger med, vinduet lukker seg etter ca. 2 s; Tilbake lukker straks |
| R4 | Ett trykk bytter: Car screen → Climate pop-up til den andre og tilbake | trykker to ganger, med pause mellom | teksten til høyre viser riktig hver gang (krever root, ikke prøvd på PC) |
| R5 | Ikonene øverst og All apps: musa over, trykk på kartet | holder musa over | vokser, den lille prikken synes, vanlig prikk igjen i Maps og i menyene. Er det røde tallet for stort? |
| R6 | «Noe er feil»: tre raske dobbelttrykk på Legg på, så ett enkelt | trykker | telefonmenyen vises ikke ved dobbelttrykk; ett trykk åpner den som før |
| R7 | Car pictures from the phone: velg **Cancel** | åpner, velger Cancel | spørsmålet kommer, bildene er der fortsatt |
| R8 | Revers mens et valgvindu er åpent | setter i R | kameraet alene, menyen er i orden etterpå |
| R9 | Én vanlig bilstart | av i 2 min, på | som før: hjemmeskjerm, musa, musikk |
| R10 | Kjøretur med magneten av | kjører, sender logg | ingen feil i loggen, ingen tall verre enn 3.10.0 |

**Resultat 25. des. 21:07–21:26:** R1–R4 og R6–R8 bestått (loggen `logg-r*.txt`). R5: ikonene vokser; eieren vil heller velge fast størrelse på pekeren (PLAN 2.32) og på ikonene (2.33). R9 bestått 21:28: hjemmeskjermen sto framme, telefon etter 6,7 s, musikk ca. 10 s etter hjemmeskjermen, musa klar, minne 123 MB hjemme. R10 (kjøretur) gjenstår.

## Bil-økt 3: `3.11.0-beta-menyer` (91b4dfb på `bil-menyer`), parkert, ca. 20 min + kjøretur
**Eieren 26. des.: menyene (2.37) skal være med i den vi tester.** Versjonen har alt fra abf683f og de nye menyene. Reserve uten menyene: `CarLink-beta-ferdig.apk` (abf683f).
Eieren bruker joysticken, én ting om gangen. Ta vare på loggen fra beta-rettet først. `CarLink-beta-menyer.apk` med `adb install -r -d`, ingen tvungen stopp, se etter ny linje
«mouse service connected». Bilbildene ligger på skjermen fra før (kopi i `bilokt-resultat/okt-3110-20261225/carviews`).

| # | Hva | Eier gjør | Godt nok |
|---|---|---|---|
| N1 | Showroom: Joystick → Pointer → tilbake, to ganger, og bytt i linjen øverst | trykker | glir jevnt som i økt 2, og svarer med en gang også første gang Pointer åpnes. Logg: `menu glide`, «late», og «drawn in» for Pointer (simuleringen: 97–127 ms første gang, 12–15 før) |
| N2 | Showroom: Brightness → Night brightness, velg to nivåer, vent. Så Evening dimming curve, og Meny-knappen uten å velge | velger, venter | valgene glir inn nedenfra, lyset følger, menyen går tilbake selv etter ca. 2 s; Meny går ett hakk tilbake uten å endre |
| N3 | Showroom: Car buttons, rull med rulleknappen (også holdt inne) og med joysticken | ruller ned og opp | raden under synes svakt og toner inn, linjen øverst går ut og kommer igjen, ingen feil trykk |
| N4 | Revers mens Night brightness er åpen | setter i R | kameraet alene, menyen står på siden etterpå |
| N5 | Look → Theme: Classic, så Menu style: New | velger | hjemmeskjermen som før, menyen åpner mot høyre med bilen ved siden av. Er bilen skarp nok? |
| N6 | Classic New: Screen → Brightness → Night brightness, så rett til Daytime brightness i kolonnen til venstre, og tilbake helt ut | trykker | alt glir mot høyre og samme vei tilbake, riktig rad treffes |
| N7 | Menu style: Original og New igjen, så det utseendet eieren vil ha | velger | Original er som før. Logg: minne i hvert utseende |
| F1 | Pointer size: Small, Medium, Large | velger, går over ikoner, favoritter og en menyrad | Small er helt fylt og lik overalt. Medium og Large vokser ikke; liten hvit prikk over ikonene øverst. Følger coverfargen ved ny sang |
| F2 | Look → Top icon size: Normal, Large, Extra large (Showroom) | velger den som er best | endres med en gang, ikonene står på samme sted, lette å treffe |
| F3 | Messages: åpne tre ganger, flytt musa med en gang, trykk på en samtale langt nede | åpner, flytter, ruller | musa stopper ikke, ingen tomme rader. Logg: `messages: built in` under 50 ms (før 111–289) |
| F4 | Klokka, en favoritt og play: skli over i vanlig fart, noen ganger | sklir over | vokser én gang per tur. Ikon øverst og menyrader kan fortsatt vokse to ganger |
| F5 | Brightness: Morning brightening curve har fire valg; se over navnene i menyene | leser, velger om ønsket | alt er lett å forstå, ingenting mangler |
| F6 | Én vanlig bilstart | av i 2 min, på | som før: hjemmeskjerm, musa, musikk |
| R10 | Kjøretur, så Settings → Updates → Send log to Claude | kjører som vanlig | ingen feil i loggen, ingen tall verre enn 3.10.0 |

Er noe galt med menyene, kan 3.11.0 gå ut uten dem: legg inn reserven og prøv F1–F6 der.

Ikke prøvd i bil når dette er gjort: samtalevinduet, meldingskortet, Legg på i en ekte samtale. Si det før eieren svarer ja.

**Resultat 26. des. 13:05–13:42:** N1–N6, F1, F3 (59 og 19 ms) og F6 bestått. F2 og lyset under musa: feil, rettet i PLAN 2.38. N7 (minne), F4, F5 og R10 gjenstår.

## Bil-økt 4: `3.11.0-beta-samlet4` (150df9e på `bil-3110-samlet`), parkert, ca. 15 min + kjøretur
Menyrettingene (2.38), raskere tilbake etter rygging (2.39) og svart stripe over støyen (2.40). Ta vare på loggen først. `CarLink-beta-samlet4.apk` med `adb install -r -d`, ingen
tvungen stopp, se etter ny linje «mouse service connected». Eieren bruker joysticken, én ting om gangen. Reserve: `CarLink-beta-menyer.apk`.
**Rygging: bilen står stille, fot på bremsen, fritt rundt bilen, se i speilene.** Mangler kamerabildet én gang: stopp, legg inn reserven, og 2.39 tas ut.

| # | Hva | Eier gjør | Godt nok |
|---|---|---|---|
| K1 | R i 5 s, så P. Så det samme med en meny åpen, og fra Maps | setter i R og P | CarLink (eller Maps) kommer raskere, det som sto framme står der igjen. Logg: «out of reverse by the car's own signals», «is showing … ms after» |
| K2 | **R → P → R raskt, ti ganger** | skifter, ser på kameraet | levende kamera hver gang i R. Logg: «opening the camera», «camera in front … ms», ingen «not in front» |
| K3 | R → N → D → R med bremsen inne, og bli i R i 10 s | skifter | kameraet står |
| K4 | Ett trykk på Hjem i R, og en dør åpnet i R | trykker, åpner en dør | kameraet står, hjemmeskjermen kommer etterpå, dørstripen synes |
| K5 | Stripen øverst | ser på bildet i R og på CarLink etterpå | svart i R, bildet like jevnt som før, ingen svart kant etterpå |
| M1 | Theme: Classic, Classic med ny meny, Showroom | velger alle tre | én liste, riktig utseende |
| M2 | Top icons: Round og Floating, i det temaet eieren vil bruke. Floating: Normal, Large, Extra large | går rett hjem etter hvert valg, holder musa på et ikon | ikonet vokser tydelig i alle tre |
| M3 | Inn i menyen og tilbake uten å flytte musa, og rull med musa i ro | trykker, ruller | det under prikken lyser og vokser |
| M4 | Telefonnavnet på hovedsiden i innstillingene | ser på det | helt til høyre, på linje med Settings |
| M5 | Klokka, en favoritt og play: skli over i vanlig fart (F4), og se over navnene (F5) | sklir over, leser | vokser én gang, alt er lett å forstå |
| M6 | Én vanlig bilstart | av i 2 min, på | hjemmeskjerm, musa, musikk |
| R10 | Kjøretur, så Settings → Updates → Send log to Claude | kjører som vanlig | ingen feil i loggen, ingen tall verre enn 3.10.0 |

**Resultat 26. des. 16:51–17:12:** K1–K3, K5, M1 og M2 bestått. K4: dør bestått; Hjem i R går til bilens skjerm og blir som nå, Meny i R rettes i 2.42. M3 feilet (rettet i 2.38). M4–M6 og R10 gjenstår.

## Bil-økt 5: `3.11.0-beta-samlet6` (2dadf56 på `bil-3110-samlet`, sha256 08acbec6…), parkert, ca. 10 min + kjøretur
Loggen først. `CarLink-beta-samlet6.apk` med `adb install -r -d`, ingen tvungen stopp, se etter «mouse service connected». Reserve: `CarLink-beta-samlet4.apk`.

| # | Hva | Eier gjør | Godt nok |
|---|---|---|---|
| L1 | **Lys og zoom i menyene**, bilens vei fra økt 4: Joystick → Learning, Hjem, Settings → Screen → Look, Tilbake | flytter musa rolig over valgene på hver side | alt lyser og vokser hver gang. Loggen: ingen «had old places (wrong …)» |
| L2 | All apps i Classic, new menu | åpner, går over ikonene, ruller, åpner en app, Hjem | lik Showroom, ikonene vokser |
| L3 | Top icons | velger i lista | listen åpnes, valget slår inn |
| L4 | Telefonnavnet i Settings | ser på det | helt til høyre, på linje med Settings |
| L5 | F4 (bare i Showroom i denne utgaven) og F5 fra økt 3 | sklir over klokka, en favoritt og play; leser navnene | vokser én gang; lett å forstå |
| L6 | Én rygging: R i 5 s, så P | skifter | som i økt 4 |
| L7 | Én vanlig bilstart | av i 2 min, på | hjemmeskjerm, musa, musikk |
| R10 | Kjøretur, så Settings → Updates → Send log to Claude | kjører som vanlig | ingen feil i loggen, ingen tall verre enn 3.10.0. Se også etter «no buttons known» (2.46) |

**Resultat 26. des. 21:09–21:28:** L1–L7 bestått. L1: én linje «(still, wrong)» 21:10:27 på Screen, riktig knapp funnet, eieren merket ingenting; ses nærmere på. L2 virker, men tegnes for tregt (2.47). L6: tilbake 1,15 s etter spaken. L7: musa 1,4 s etter at skjermen var i gang, telefonen 8,1 s, musikken ca. 13 s. Gjenstår: ny måling av All apps, 2.48, 2.49, og R10 med den endelige utgaven.

## Bil-økt 6: `3.11.0-beta-samlet7` (6a14bcf på `bil-3110-samlet`, sha256 6c6aaef2…), parkert, foten på bremsen, ca. 10 min + kjøretur
Loggen først. `adb install -r -d`, ingen tvungen stopp, se etter «mouse service connected». Reserve: `CarLink-beta-samlet6.apk`.

| # | Hva | Eier gjør | Godt nok |
|---|---|---|---|
| N1 | Ut av R | R i 5 s, så P. Ti ganger, også R→D | tilbake ca. 0,3 s etter spaken, det svarte borte innen ca. 0,6 s, ikke noe blink av Lexus-menyene |
| N2 | **R → P → R så raskt som mulig** | ti ganger | levende kamera HVER gang. Svart eller manglende kamera én gang = stopp, tilbake til samlet6 |
| N3 | Meny i R | ett trykk, to trykk, hold | kameraet står. Hjem er som før |
| N4 | R med åpen dør, og R fra Maps | én gang hver | stripe som før; tilbake til Maps. Blink kan synes her |
| N5 | All apps | åpner, lar stikka være 20 s mens PC-en ruller, så musa over ikonene i 15 s (`rull.sh`) | median under 17 ms og høyst 5 % på 34 ms eller mer. Er rullingen ikke god nok: `appsway` 1 og 2 |
| N6 | Knappevalg | Joystick → Car buttons → en knapp, «An app …», Tilbake | samme utseende som Theme, ett hakk tilbake om gangen |
| N7 | Zoom i Classic, new menu | klokka, en favoritt, forrige/play/neste | vokser én gang per tur, ser ellers ut som før |
| R10 | Kjøretur, så Send log to Claude | kjører som vanlig | ingen «SAFETY» uten grunn, ingen tall verre enn 3.10.0 |

**Resultat 26. des. 23:27–23:38:** N1–N3 og N5–N7 bestått, og N4 med dør. Ikke prøvd: N4 fra Maps, og «An app …» i N6 (sett i simuleringen). Gjenstår: R10.

## Merknader
- Si til eieren før punkt 7: i simuleringen ga **Glide flere feil trykk når det rister** (3,9 per 100, dagens mus 2,3), **Nearest ingen**. Velges under kjøring bare når bilen står.
- Punkt 8: skjermens klokke hopper ca. 3 min tilbake ved start. Bruk CarLinks egne tellere, ikke klokkeslettene. Ta hele systemloggen straks etterpå.
- Punkt 8 er første prøve med ekte bilmelding: emulatoren hopper over det kravet.
- Tilbake: `CarLink-3.10.0-publisert.apk`. Ut først når eieren har sagt ja til denne versjonen.

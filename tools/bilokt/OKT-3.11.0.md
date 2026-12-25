# Bil-økt 3.11.0 – sjekkliste (24. desember 2026)

Kjøres av koordinatoren; eieren gjør det som står i «Eier gjør». Parkert, motoren i gang, PC-en på telefonens hotspot. Ca. 35 min + kjøretur.
Telefonen beholder 3.10.0. Apper i `bilokt-resultat\`: `CarLink-beta-kartvindu.apk`, `CarLink-beta-samlet.apk` (3.11.0-beta-samlet, `bil-3110` 79e2795),
`CarLink-3.10.0-publisert.apk` (veien tilbake). Alle har bygg 375: `adb install -r -d`.
**Eieren 25. des.: «vi teste allt utenom ting som har med samtale og sms».** Ingen ringer, ingen SMS sendes. Resten tas i rekkefølge.
Etter hver installering: ingen tvungen stopp, og se etter en **ny** linje «mouse service connected» før neste steg.

| # | Hva | Eier gjør | Godt nok |
|---|---|---|---|
| 0 | Finn skjermen, les versjon, ta vare på loggen (3.10.0) | sier «i bilen» | 3.10.0 på begge |
| 1 | Kartprøven: `tools/kartlab/SJEKKLISTE-KART.md` på `bil-kartvindu-lab`. Mangler skjermen egenskapen i punkt 0 der: hopp over | drar og zoomer i kartet | se lista |
| 2 | Installer `CarLink-beta-samlet.apk` | – | musa virker, versjonen er 3.11.0-beta-samlet |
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

- Si til eieren før punkt 7: i simuleringen ga **Glide flere feil trykk når det rister** (3,9 per 100, dagens mus 2,3), **Nearest ingen**. Velges under kjøring bare når bilen står.
- Punkt 8: skjermens klokke hopper ca. 3 min tilbake ved start. Bruk CarLinks egne tellere, ikke klokkeslettene. Ta hele systemloggen straks etterpå.
- Punkt 8 er første prøve med ekte bilmelding: emulatoren hopper over det kravet.
- Tilbake: `CarLink-3.10.0-publisert.apk`. Ut først når eieren har sagt ja til denne versjonen.

# Status nå – leses først, skrives på nytt hver gang noe endrer seg

Høyst én side. Ingen historikk her: detaljene står i PLAN.md (den ene lista), bakgrunnen i HANDOVER.md.
**Sist oppdatert:** 25. des. 2026.

## Ute hos eieren
3.10.0 (bygg 375), lagt ut 23. des. På bilskjermen fra 24. des. 09:49, loggen uten feil. **Bil-økt 25. des., parkert del ferdig 18:25.** 3.11.0-beta-showroom ligger på skjermen med Showroom valgt og magneten av. Godkjent: pause, dørvindu, «Noe er feil», Showroom, revers, tre bilstarter (2.23 bevist). Ikke godkjent: magneten (1.17, nytt forslag klart). **Pågår:** rettingsrunden 2.30 er levert og godtatt (aa4bf76, bare på PC-en). Menysidene etter forslag C (2.31), større ikoner og liten prikk er også levert og godtatt: `bil-3110-rett` 5a1308a, alt grønt (51836969008). **Bil-økt 2 25. des. 21:07–21:30: R1–R4 og R6–R9 bestått**, versjonen ligger på skjermen. **Pågår:** valg av størrelse på pekeren og ikonene (2.32, 2.33), morgenkurver og parvis rekkefølge i menyene (2.34), pause når Meldinger åpnes og klokka som vokser flere ganger (2.35) hos `showroom-1-meny`. **Gjenstår:** kjøretur med logg (R10), så eierens ja. Versjonen på skjermen: `bilokt-resultat/CarLink-beta-rettet.apk` (3.11.0-beta-rettet, bygg 375, sha256 cdb3ecf8…, 336 tester, lint 0), punkt R1–R10 i `tools/bilokt/OKT-3.11.0.md`. **Etter 3.11.0:** magneten «lys, ikke dra» (1.17), eieren sa ja 25. des.; bare på CarLinks hjemmeskjerm og menyer, med av/på under Joystick → Pointer; `smart-magnet` får START når 3.11.0 er ute. **Neste:** kjøretur med logg, ny testversjon, så ja til utgivelse.

## Neste: 3.11.0 – innholdet er bestemt («vi holder planen du har lagt»)
| # | Del | PLAN | Gren | Status |
|---|---|---|---|---|
| 1 | Pause huskes, blink i tre vinduer, skjermstørrelsen ved start | 2.1ø, 2.18, 2.24 | `bil-3110-smaa` f5846d6 | ☑ grønn |
| 2 | Kartprøven, egen testapp, flettes aldri | 2.26 | `bil-kartvindu-lab` 49d2396 | ☑ klar for bilen |
| 3 | «Noe er feil» | 2.13 | `bil-noe-er-feil` 90b33f3 | ☑ godtatt |
| 4 | Smart magnet: Off / Glide / Nearest + styrke | 1.17 | `bil-magnet-app` (bygger på 3) | ☑ godtatt b81c074, alt grønt (51469636070), bildene sett |
| 5 | Hjemmeskjermen kommer selv ved bilstart | 2.23 | `bil-hjem-start` 79e2795 | ☑ godtatt 24. des., alt grønt (51541071958). Ekte bilmelding prøves først i bilen |
| 6 | Rulleknappene stopper ved raske trykk | 1.16 | – | ☑ var alt rettet og ute i 3.10.0 |
| 7 | Sette sammen, alle tester, testversjon | – | `bil-3110` 79e2795 (1 + 3 + 4 + 5) | ☑ 295 tester, lint 0, alle simuleringer grønne. `bilokt-resultat/CarLink-beta-samlet.apk` = 3.11.0-beta-samlet |
| 8 | Showroom inn i testversjonen (eier 25. des.): 1 meny/All apps/«What is wrong?» → 2 hjemmeskjermen → 3 vinduene | 2.27 | `bil-showroom` fra `bil-3110` | ☑ **klar for bilen: `bilokt-resultat/CarLink-beta-showroom.apk` (0dcc0d1, 317 tester, lint 0).** Kjøring 51810126768: alt grønt på Android 9, 240dpi, telefon og avspilling. 160dpi med Android 14 stopper ved meldinger; eieren 25. des.: bilen har Android 9, så det holder ikke noe tilbake (PLAN 2.29). Bilens egen grafikk er ikke prøvd: meldinger tas tidlig i bilen. Fasit: `UTSEENDE-SHOWROOM.md` |
| 9 | Bil-økt → eierens ja → ut | – | – | ☐ **neste, når eieren sier «i bilen»**: `tools/bilokt/OKT-3.11.0.md` (Showroom-punktene S1–S9 er med). Bilbildet og logoen: `bilokt-resultat/showroom-bilder/`. Reserve uten Showroom: `CarLink-beta-samlet.apk` |

Ikke med: musikksiden med kart (2.26, tegning låst: `musikk-knapper-6.png`), den bygges etter kartprøven i bilen.
Nye ønsker føres i PLAN til versjonen etter. Nytt utseende «Showroom» (2.27) er tegnet og låst: `UTSEENDE-SHOWROOM.md`. Småfeil på dagens hjemmeskjerm: 2.28.

## Prøves i bilen med 3.11.0
Hele rekkefølgen står i `tools/bilokt/OKT-3.11.0.md` (kartprøven først). Telefonen beholder 3.10.0.
Veien tilbake: `bilokt-resultat/CarLink-3.10.0-publisert.apk`.

## Venter på eieren
Bil-økt når det passer («i bilen»): alt på lista **unntatt samtale og SMS** (eier 25. des.). Samtalevinduet og Legg på i samtale står da som ikke prøvd i bil.

## Må ikke glemmes
- Målet med magneten er å treffe med blikket på veien, og den skal være roligere enn Fast response. Off = dagens mus, helt likt.
- Med risting i simuleringen har Glide flere feil trykk enn dagens mus, Nearest ingen. Si det til eieren før bil-økta.
- Systemloggen i «Noe er feil» er ikke med; den lages sammen med 2.14.
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (PLAN 1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

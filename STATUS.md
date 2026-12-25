# Status nå – leses først, skrives på nytt hver gang noe endrer seg

Høyst én side. Ingen historikk her: detaljene står i PLAN.md (den ene lista), bakgrunnen i HANDOVER.md.
**Sist oppdatert:** 24. des. 2026, natt.

## Ute hos eieren
3.10.0 (bygg 375), lagt ut 23. des. Ikke bekreftet installert. Når eieren sier det: les loggen, bekreft i HANDOVER.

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
| 8 | Bil-økt → eierens ja → ut | – | – | ☐ **neste**: `tools/bilokt/OKT-3.11.0.md` |

Ikke med: musikksiden med kart (2.26, tegning låst: `musikk-knapper-6.png`), den bygges etter kartprøven i bilen.
Nye ønsker føres i PLAN til versjonen etter. Nytt utseende (2.27) er ferdig valgt (D7), ikke bygget.

## Prøves i bilen med 3.11.0
Hele rekkefølgen står i `tools/bilokt/OKT-3.11.0.md` (kartprøven først). Telefonen beholder 3.10.0.
Veien tilbake: `bilokt-resultat/CarLink-3.10.0-publisert.apk`.

## Venter på eieren
Bil-økt når det passer («i bilen»). Nytt utseende (2.27): **D7 er låst av eieren 25. des.** Telefon, notifikasjoner og meldinger tegnes om til midtstilte vinduer som i dag (D7b), og hjemmeskjermen får D7-look med samme layout (D7h); begge er valgt av eieren (bilder `D7j-*`). Demping med glider og alle dagens valg er tegnet; venter på ja til navn («Classic»/«Showroom») og standard 30 %. Gjenstår: menyen med største tekst, nylige apper. Fire småfeil på dagens hjemmeskjerm: PLAN 2.28. Bilbildet lastes opp fra telefonen som dørbildene, aldri i repoet. Det blir et valg under Screen ved siden av dagens layout, og bygges etter de andre punktene på lista.

## Må ikke glemmes
- Målet med magneten er å treffe med blikket på veien, og den skal være roligere enn Fast response. Off = dagens mus, helt likt.
- Med risting i simuleringen har Glide flere feil trykk enn dagens mus, Nearest ingen. Si det til eieren før bil-økta.
- Systemloggen i «Noe er feil» er ikke med; den lages sammen med 2.14.
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (PLAN 1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

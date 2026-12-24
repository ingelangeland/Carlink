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
| 5 | Hjemmeskjermen kommer selv ved bilstart | 2.23 | `bil-hjem-start` (bygger på 4) | ◐ b315b54 feilet i Android 9-simuleringen (51471808937): pekerens eget lag ble tatt for appen foran. Rettes, én runde igjen. Godkjenningen er trukket til den er grønn |
| 6 | Rulleknappene stopper ved raske trykk | 1.16 | – | ☑ var alt rettet og ute i 3.10.0 |
| 7 | Sette sammen, alle tester på nytt, testversjon | – | `bil-3110` (bare lokalt ennå) | ◐ slått sammen uten kollisjon, 286 tester og lint grønne på PC-en; pushes når 5 er grønn |
| 8 | Bil-økt → eierens ja → ut | – | – | ☐ |

Ikke med: musikksiden med kart (2.26, tegning låst: `musikk-knapper-6.png`), den bygges etter kartprøven i bilen.
Nye ønsker føres i PLAN til versjonen etter.

## Prøves i bilen med 3.11.0
Kartprøven først (`tools/kartlab/SJEKKLISTE-KART.md` på grenen) · pausen huskes etter omstart · ingen blink i samtale, telefon og
dører · ti dobbelttrykk på Legg på · begge magnetene, først parkert · hjemmeskjermen etter bilstart.
Veien tilbake: `bilokt-resultat/CarLink-3.10.0-publisert.apk`.

## Venter på eieren
Ingenting nå.

## Må ikke glemmes
- Målet med magneten er å treffe med blikket på veien, og den skal være roligere enn Fast response. Off = dagens mus, helt likt.
- Med risting i simuleringen har Glide flere feil trykk enn dagens mus, Nearest ingen. Si det til eieren før bil-økta.
- Systemloggen i «Noe er feil» er ikke med; den lages sammen med 2.14.
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (PLAN 1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

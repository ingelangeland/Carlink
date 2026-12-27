# Status nå – leses først, skrives på nytt hver gang noe endrer seg

Høyst én side. Ingen historikk her: detaljene står i PLAN.md (den ene lista), bakgrunnen i HANDOVER.md.
**Sist oppdatert:** 27. des. 2026.

## Ute hos eieren
- **Utgitt 27. des.:** 3.11.0 (58d37a6, bygg 422) og 3.11.1 (f5dc248, kjøring 52025525597). 3.11.1 = 3.11.0 pluss tidsgrensen på det svarte dekket.
- Kjøring 52025525597 (utgitt 3.11.1) står som rød: bare opplastingen av bildene fra bil-android9 og bil-240dpi ble avvist av GitHub (for mange filer på kort tid). Ingen feilfiler fantes, og samme app var grønn i 52021607493. Rettet i `bil-3120` (kontrollen kjører uansett), blir med i neste push.
- **På bilskjermen:** testversjonen `samlet7` (samme app som 3.11.0). Telefonen: 3.10.0. Eieren er bedt om å vente og ta 3.11.1 på begge.
- **Ikke prøvd i bilen:** kjøring (eieren: «vi skipper kjøretur»), tilbake til Maps etter R, bilstart med akkurat denne, samtalevinduet, meldingskortet, Hang up i en ekte samtale. Se etter dette, «SAFETY» og «no buttons known» (2.46) i neste logg.
- **Veien tilbake:** `bilokt-resultat/CarLink-3.10.0-publisert.apk`.

## Neste (eierens rekkefølge, 27. des.)
0. Korte ned CLAUDE.md (4.8): vis eieren hva som slås sammen før noe endres.
1. **3.12.0:** svart inn i R (2.51, ferdig på PC, cc12a62 på `bil-rygging-3`, skal leses), Legg på-knappen: valg for to trykk og hold (2.45), magneten «lys, ikke dra» (1.17, `smart-magnet`), spillelister og tom kø, minne (2.6, 3.3) og animasjoner (2.7, 2.50), småfeil (2.28), oppsummering per tur (2.15).
2. **3.13.0:** musikksiden med Maps (2.26, tegning låst) for seg selv.
3. Deretter: bilsignaler, paringskode, nøkkelrotasjon trinn 2, SIM/4G, ZLink, rydding i lab-grener (spør først). Til slutt FINAL (3.1) når eieren sier det.
På vent: fartsskiltet (2.12, viser riktig der eieren bor), stemmestyring, HP-maskinen.

## 3.12.0 i gang (eieren 27. des.: «start på 3.12.0»)
**Alle delene er bygget, lest og slått sammen:** `bil-3120` 78f0f8c, bare lokalt i koordinatorens klone (2.51, 2.45, 2.28, 2.50, 2.1æ, 2.6, 2.15, 1.17 med menyvalg, CI-rettingen). 452 tester, lint 0. Testversjon: `bilokt-resultat/CarLink-beta-samlet2.apk` (sha 5c59098b…; appen er lik 78f0f8c).
Lab 52084749227 av `bil-hjemplass`: 34 bilder sett, ingenting dekker noe annet, 1 bilde tegnet på 10 s i ro. Rød bare fordi sjekken regnet manglende root på emulatoren som feil; rettet og prøvd mot god og dårlig logg.
Igjen før bilen:
1. Lab 52086182024 (`bil-312-lab`, flettes aldri): de to endrede testjobbene alene.
2. Er den grønn: push `bil-3120`, én full test, bildene ses (også `12l-meny-peker` med magnetvalget).
3. Kort sammendrag og testversjon til eieren.
I bilen først: bremsen slippes og tråkkes i P (opptak), Legg på holdes 2 s tre ganger; så svart inn i R og resten. Måleskript `maal-ro.sh` (4 min, bare lesing).
Koordinatoren: forslag til kortere CLAUDE.md (4.8), vises eieren først.

## Venter på eieren
- Oppdatere skjerm og telefon til 3.11.1, og sende en logg etter en vanlig tur.

## Må ikke glemmes
- Magneten er skjult i 3.11.0. Den nye (1.17) flytter aldri prikken, og gjelder bare CarLinks hjemmeskjerm og menyer.
- Systemloggen i «Noe er feil» er ikke med; den lages sammen med 2.14.
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

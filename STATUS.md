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
**Klar for bilen:** `bil-3120` d75b31a, `bilokt-resultat/CarLink-beta-samlet3.apk` (sha 4b59097d…), 452 tester, lint 0. **Full test 52092284054: alle åtte jobber grønne**, bildene sett, minnet som i 3.11.1, 0 bilder tegnet i ro. Første fulle test (52088032370) var rød fordi magnetvalget flyttet radene skriptet trykker på; rettet.
Neste: bil-økt etter `tools/bilokt/OKT-3.12.0.md` når eieren sier «i bilen». Bremsen (B1) og hold (B2) først. Så eierens ja, VERSION 3.12.0, flett til `main`, gi ut.
Måleskriptet `maal-ro.sh` fra `raskere-oppstart` ble ikke funnet på PC-en; be om det, eller mål med gfxinfo som i okt6.
Koordinatoren: forslag til kortere CLAUDE.md (4.8), vises eieren først.

## Venter på eieren
- Oppdatere skjerm og telefon til 3.11.1, og sende en logg etter en vanlig tur.

## Må ikke glemmes
- Magneten er skjult i 3.11.0. Den nye (1.17) flytter aldri prikken, og gjelder bare CarLinks hjemmeskjerm og menyer.
- Systemloggen i «Noe er feil» er ikke med; den lages sammen med 2.14.
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

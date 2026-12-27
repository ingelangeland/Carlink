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
2. **3.13.0:** musikksiden med Maps (2.26, tegning låst) for seg selv. Eieren 27. des.: kalender ved trykk på klokka (2.52) skal også med. App-veksleren i ny stil i Classic, new menu (2.53): ja, til `showroom-1-meny` når 3.12.0 er satt sammen. Kalenderen: måned, avtaler og turnus; tegnet av `nytt-utseende` og vist eieren 27. des. (`bilokt-resultat/forslag/kalender/samlebilde-forslag-1.png` og `-2.png`), eieren valgte forslag 1. App-veksleren (2.53) og kalenderen (2.52) bygges av `showroom-1-meny` på `bil-kalender` fra 67c9a25.
3. Deretter: Meny virker normalt i Lexus-systemet (2.54, eieren 27. des.), musikken når Maps snakker (2.22), bilsignaler, paringskode, nøkkelrotasjon trinn 2, SIM/4G, ZLink, rydding i lab-grener (spør først). Til slutt FINAL (3.1) når eieren sier det.
På vent: fartsskiltet (2.12, viser riktig der eieren bor), stemmestyring, HP-maskinen.

## 3.12.0 i gang (eieren 27. des.: «start på 3.12.0»)
**Bil-økt 7 kjørt 27. des. 11:47–12:00 med `CarLink-beta-samlet3.apk`** (`bil-3120` d75b31a, full test 52092284054 grønn, 452 tester). Resultat i `tools/bilokt/OKT-3.12.0.md`. Versjonen ligger i bilen, magneten på.
Bestått: bremsen, svart inn i R, magneten («liker den»), to trykk, bilstart, turoppsummeringen. To ting rettes før utgivelse:
- ☑ `noe-er-feil` (b8b5899): hold på Legg på skjer av seg selv etter 650 ms. Lest og tatt inn i `bil-3120` lokalt, ikke prøvd i bilen.
- ☑ `etter-rygging` (945d177): sikringen venter mens foten står på bremsen. Avspilling 20.–27. des.: unødvendig kamera 5 → 0. Lest og tatt inn. **Eieren godtok ulempen 27. des.:** faller R-meldingen bort med foten på bremsen, kommer kameraet etter ca. 2–4 s (før 1,8 s), i verste fall 8 s.
Begge ligger i `bil-3120` 67c9a25. `bilokt-resultat/CarLink-beta-samlet4.apk`: 455 tester, lint 0. Full test 52100377169 går.
Turnus-chatten (`local_584d96a8-da6d-4c4c-839c-b42f0b1fe67d`) har laget deling av rotasjonen til 3.13.0 (6c4132a, lest, lokalt); ingen utgivelse uten eierens ja.
Så: les, slå sammen, bygg, én full test, kort bil-prøve av de to, eierens ja, VERSION 3.12.0, gi ut.
Når 3.12.0 er ute: bytt CLAUDE.md med `bilokt-resultat/forslag/CLAUDE-kortere.md` (4.8, eierens ja 27. des.). Er CLAUDE.md endret imens, tas endringen med.

## Venter på eieren
- Oppdatere skjerm og telefon til 3.11.1, og sende en logg etter en vanlig tur.

## Må ikke glemmes
- Magneten er skjult i 3.11.0. Den nye (1.17) flytter aldri prikken, og gjelder bare CarLinks hjemmeskjerm og menyer.
- Systemloggen i «Noe er feil» er ikke med; den lages sammen med 2.14.
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

# Status nå – leses først, skrives på nytt hver gang noe endrer seg

Høyst én side. Ingen historikk her: detaljene står i PLAN.md (den ene lista), bakgrunnen i HANDOVER.md.
**Sist oppdatert:** 27. des. 2026.

## Ute hos eieren
- **Utgitt 27. des.:** 3.11.0 (58d37a6, bygg 422) og 3.11.1 (f5dc248, kjøring 52025525597). 3.11.1 = 3.11.0 pluss tidsgrensen på det svarte dekket.
- Kjøring 52025525597 (utgitt 3.11.1) står som rød: bare opplastingen av bildene fra bil-android9 og bil-240dpi ble avvist av GitHub (for mange filer på kort tid). Ingen feilfiler fantes, og samme app var grønn i 52021607493. Rettet i `bil-3120` (kontrollen kjører uansett), blir med i neste push.
- **På bilskjermen:** testversjonen `samlet3` (3.12.0-beta), magneten på. Telefonen: sist kjent 3.10.0; 3.11.1 er ute.
- **Ikke prøvd i bilen:** kjøring (eieren: «vi skipper kjøretur»), tilbake til Maps etter R, bilstart med akkurat denne, samtalevinduet, meldingskortet, Hang up i en ekte samtale. Se etter dette, «SAFETY» og «no buttons known» (2.46) i neste logg.
- **Veien tilbake:** `bilokt-resultat/CarLink-3.10.0-publisert.apk`.

## Neste (eierens rekkefølge, 27. des.)
1. **3.12.0:** ferdig bygget og testet, venter på kort bil-prøve (se under). Så CLAUDE.md byttes (4.8).
2. **3.13.0:** musikksiden med Maps (2.26, tegning låst) for seg selv. Eieren 27. des.: kalender ved trykk på klokka (2.52) skal også med. App-veksleren i ny stil i Classic, new menu (2.53): ja, til `showroom-1-meny` når 3.12.0 er satt sammen. Kalenderen: måned, avtaler og turnus; tegnet av `nytt-utseende` og vist eieren 27. des. (`bilokt-resultat/forslag/kalender/samlebilde-forslag-1.png` og `-2.png`), eieren valgte forslag 1. App-veksleren (2.53) og kalenderen (2.52) bygges av `showroom-1-meny` på `bil-kalender` fra 67c9a25.
3. Også til 3.13.0: Meny i fred i Lexus-systemet (2.54, bekreftet i bilen) og slipp uten trykk blir ikke hold (2.55); gis til `etter-rygging`, som har JoyMouseService. Deretter: musikken når Maps snakker (2.22), bilsignaler, paringskode, nøkkelrotasjon trinn 2, SIM/4G, ZLink, rydding i lab-grener (spør først). Til slutt FINAL (3.1) når eieren sier det.
På vent: fartsskiltet (2.12, viser riktig der eieren bor), stemmestyring, HP-maskinen.

## 3.12.0 i gang (eieren 27. des.: «start på 3.12.0»)
**Bil-økt 7 kjørt 27. des. 11:47–12:00 med `CarLink-beta-samlet3.apk`** (`bil-3120` d75b31a, full test 52092284054 grønn, 452 tester). Resultat i `tools/bilokt/OKT-3.12.0.md`. Versjonen ligger i bilen, magneten på.
Bestått: bremsen, svart inn i R, magneten («liker den»), to trykk, bilstart, turoppsummeringen. To ting rettes før utgivelse:
- ☑ `noe-er-feil` (b8b5899): hold på Legg på skjer av seg selv etter 650 ms. Lest og tatt inn i `bil-3120` lokalt, ikke prøvd i bilen.
- ☑ `etter-rygging` (945d177): sikringen venter mens foten står på bremsen. Avspilling 20.–27. des.: unødvendig kamera 5 → 0. Lest og tatt inn. **Eieren godtok ulempen 27. des.:** faller R-meldingen bort med foten på bremsen, kommer kameraet etter ca. 2–4 s (før 1,8 s), i verste fall 8 s.
Begge ligger i `bil-3120` 67c9a25. **Klar for bilen:** `bilokt-resultat/CarLink-beta-samlet4.apk` (sha ff39b5d0078d999d…), 455 tester, lint 0, **full test 52100377169: alle åtte jobber grønne**, minnet som før.
Turnus-chatten (`local_584d96a8-da6d-4c4c-839c-b42f0b1fe67d`) har laget deling av rotasjonen til 3.13.0 (6c4132a, lest, lokalt); ingen utgivelse uten eierens ja.
**Kort økt 2 kjørt 27. des. 12:56: alt bestått** (hold på Legg på, ti turer i R uten unødvendig kamera). `samlet4` ligger på skjermen. Neste: eierens ja til utgivelse, VERSION 3.12.0, flett til `main`, gi ut.
Når 3.12.0 er ute: bytt CLAUDE.md med `bilokt-resultat/forslag/CLAUDE-kortere.md` (4.8, eierens ja 27. des.). Er CLAUDE.md endret imens, tas endringen med.

## Venter på eieren
- Oppdatere skjerm og telefon til 3.11.1, og sende en logg etter en vanlig tur.

## Må ikke glemmes
- Magneten er skjult i 3.11.0. Den nye (1.17) flytter aldri prikken, og gjelder bare CarLinks hjemmeskjerm og menyer.
- Systemloggen i «Noe er feil» er ikke med; den lages sammen med 2.14.
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

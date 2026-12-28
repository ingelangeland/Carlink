# Status nå – leses først, skrives på nytt hver gang noe endrer seg

Høyst én side. Ingen historikk her: detaljene står i PLAN.md (den ene lista), bakgrunnen i HANDOVER.md.
**Sist oppdatert:** 28. des. 2026.

## Ute hos eieren
- **Utgitt 27. des.: 3.13.0** (cd16741, versionCode 434, kjøring 52117725938). Filene er kontrollert. Hele kjøringen er grønn, også tunneltesten.
- **På skjermen:** `3.14.0-beta-samlet9` (`bil-3140` f34f011, lagt inn 28. des. 10:45), godkjent av eieren. «Music drop ratio» står på **79** (eier 28. des.: «den står på 79 nå og det fungerer fint»): da demper skjermen, og CarLinks myke demping er ikke i bruk. På 100 tar CarLink over. Ikke mas om dette; ta det opp hvis eieren nevner hopp mellom setningene. Veien tilbake: utgitte 3.13.0. **På telefonen:** `3.13.0-beta-samlet2` til eieren oppdaterer. Magneten på, hold på Legg på = Messages. Telefonen har Turnus-testfilen (`Turnus-beta-carlink.apk`, 1.7/8).
- **Ikke prøvd i bilen:** kjøring, tilbake til Maps etter R, en ekte samtale, meldingskortet, tom kø, en avslått avtale. Se etter dette, «SAFETY», «never sent the press» (2.55) og «no buttons known» (2.46) i neste logg.
- **Veien tilbake:** `bilokt-resultat/CarLink-3.12.0-publisert.apk`.

## Neste
- **Turnus 1.8 er gitt ut 27. des. kl. 20 (norsk tid)** (2356d21, versionCode 9, b0cfa173…). Filen er kontrollert: samme signatur (3fd0eb3a…), `no.turnus.app.rotation` med, ingen nye tillatelser. Eieren må oppdatere Turnus på telefonen; oppdatering fra testfilen er ikke prøvd.
- **3.14.0 startet 27. des. (eier: «start»):**
  - Musikksiden med Maps (2.26): **prøvd i bilen 27. des.**: grunnlaget virker, fem ting må løses (`tools/bilokt/OKT-3.14.0.md`). **Eieren sa ja til å bygge siden;** `kartvindu` har fått START (gren `bil-musikk-kart` fra defbaea). **Prøvd i bilen 27. des. kl. 17: seks feil sendt tilbake (`tools/bilokt/OKT-3.14.0-2.md`).** **Rettet i 8d3f290 og lest;** samlet med kalenderen i `3.14.0-beta-samlet2` (`bil-3140` 4099346). **Prøvd 27. des. kl. 18 (`tools/bilokt/OKT-3.14.0-3.md`):** trykk, statuslinje og steder virker; bilstart, Hjem under åpning og delingslenker er rettet i 544d362 (527 tester) og lest, ikke prøvd i bilen. Samlet i `3.14.0-beta-samlet3` (`bil-3140` fba31d2). **Prøvd 27. des. kl. 21 (`tools/bilokt/OKT-3.14.0-4.md`): alt virker, bortsett fra helt ferske delingslenker (404): rettet i 395589a (535 tester), lest, ikke prøvd i bilen.** `samlet3` står på skjermen (eier: «Ja, la den stå»). Skjermen har 3.13.0. Androids bakgrunnsbilde på skjermen er gjort svart 27. des. 18:27 (eierens ja), mot det lilla glimtet i R; prøves med neste testversjon. Tilbake: `bilokt-resultat/bakgrunnsbilde/`.
  - Musikken når Maps snakker (2.22): filteret er prøvd i bilen og godkjent («Bedre, den er god»). **Bygget inn i 3b74c2b og prøvd i bilen med `samlet8`.** Hoppet mellom setningene (2.72): myk demping fra CarLink, 12 dB, er prøvd fra PC-en og godkjent («helt perfekt!»). Bygget inn i f34f011, lest og godtatt. **`3.14.0-beta-samlet9` er klar** (0c350315…, 589 tester 0 feil, lint 0 feil, `tools/bilokt/OKT-3.14.0-8.md`) **og godkjent i bilen 28. des. 10:55.** `bil-3140` er pushet for full simulering. Så eierens ja og utgivelse.
  - Rulleknappene i kalenderen (2.58): START sendt til `showroom-1-meny` (gren `bil-kalender-rull`). **Godkjent i bilen.** Måneden glir nå sideveis: da20087, **godkjent i bilen**. Avtalene og måneden ruller hver for seg (6cc523d), **godkjent i bilen**.
  - Runde hjørner på hjemskjermen i show-temaene, uten kant og uten å krympe (2.61): laget i 00db28c. Musikk/kart som fyller skjermen (2.64): laget i cc1093e. **Prøvd i bilen 27. des. kl. 23:33 (`tools/bilokt/OKT-3.14.0-5.md`): hjørner, full bredde (rettet i 4d272bf), trykk, 9 av 9 delte lenker og bilstart i orden.**
  - **Stopper 3.14.0:** R igjen rett etter P kan gi Lexus-menyene i 1,6 s (én av åtte). Rettet i `bil-rask-revers` (4de63c0 og 9597cf8, lest og godtatt). **`3.14.0-beta-samlet6` er bygget 28. des.** og erstattet av `samlet7` samme natt; aldri lagt inn på skjermen. Med i `samlet6` også: svingpila midt i boksen når avstanden mangler (2.67, `pilboks`, `bil-pil-midt`).
  - Utkast til telefon, meldinger og varsler i samme stil (2.62): **eieren valgte kombo 3 B**; ferdig tegnet og beskrevet (`BYGG-kombo-3-B.md`). Bygges etter 3.14.0.
  - Telefonappen i Showroom-stil med ryddigere menyer (2.63): **eieren valgte forslag 1, fire faner**; klar til bygging etter 3.14.0.
  - Ny størrelsesstyring og navn på spillelista på kart/musikk-siden (2.68, 2.69): eieren valgte løsning 3 (28. des.); laget i daebb96, lest og godtatt; navnet på lista venter på en måling. **Prøvd i bilen 28. des. 00:58–01:22: knapper, pil og 14 av 14 rygginger i orden** med **`3.14.0-beta-samlet7`** (bygget 28. des., `bil-3140` daebb96, 576 tester 0 feil, lint 0 feil, f4b7f04c…; `tools/bilokt/OKT-3.14.0-6.md`), så push og full simulering. **3.14.0 venter på 2.68** (eier: «ja vent på dem»); knappene skal aldri flytte seg.
  - **Google Maps raskere ved rutestart (2.71) er prioritet** (eier 28. des.): målt 28. des.: vanlig Google Maps stopper like lenge som kartsiden. Fem tiltak står klare, ingen er prøvd; første er alltid mørkt tema. **3.14.0 venter ikke på dette** (eier: «Nei, gi ut først»).
  - **Rekkefølge etter 3.14.0 (eier 28. des.: «ja»):** 3.15.0 = varsler, telefon, meldinger og samtalevindu i ny stil (2.62) først, så telefonappen (2.63).
  - Telefonens tastatur skriver på skjermen (2.59): ønsket av eieren, etter musikksiden. Sammen med CarLink-tastaturet på skjermen (2.60): eieren får ikke skrevet i tekstfelt; gjenskapes i neste bil-økt.
  - Forstørret under samtalevinduet (2.56): levert og godkjent (`bil-under-vindu` defbaea, også i min klon), tas med når 3.14.0 samles.

## Deretter
Bilsignaler, paringskode, nøkkelrotasjon trinn 2, SIM/4G, ZLink, rydding i lab-grener (spør først). Til slutt FINAL (3.1) når eieren sier det.
På vent: fartsskiltet (2.12), talestyring, HP-maskinen. Droppet: AHD-kamera.

## Venter på eieren
- Ja eller nei til at køen i YouTube Music erstattes for målingen (2.69).
- Oppdatere telefonen til 3.13.0. En logg etter en vanlig tur.

## Må ikke glemmes
- Systemloggen i «Noe er feil» er ikke med; den lages sammen med 2.14.
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

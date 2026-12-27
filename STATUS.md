# Status nå – leses først, skrives på nytt hver gang noe endrer seg

Høyst én side. Ingen historikk her: detaljene står i PLAN.md (den ene lista), bakgrunnen i HANDOVER.md.
**Sist oppdatert:** 27. des. 2026.

## Ute hos eieren
- **Utgitt 27. des.: 3.12.0** (7173101, versionCode 430, kjøring 52105759084). Filene er kontrollert. Hele kjøringen er grønn.
- **På bilskjermen:** testversjonen `samlet4` (samme app som 3.12.0), magneten på. Telefonen: sist kjent 3.10.0. Eieren er bedt om å oppdatere begge.
- **Ikke prøvd i bilen:** kjøring, tilbake til Maps etter R, en ekte samtale, meldingskortet, tom kø. Se etter dette, «SAFETY» og «no buttons known» (2.46) i neste logg.
- **Veien tilbake:** `bilokt-resultat/CarLink-3.11.1-publisert.apk`.

## 3.13.0 i gang
- **App-veksleren (2.53) og kalenderen (2.52):** `showroom-1-meny`, `bil-kalender` (7419eb4, dcc00d3, 205ae4a). Lest og godkjent av koordinatoren. Prøven på `bil-kalender-lab` ble grønn.
- **Turnus-delen:** Turnus-chatten `local_584d96a8-da6d-4c4c-839c-b42f0b1fe67d`, `carlink-rotasjon` 6c4132a, lest, lokalt. Prøves mot CarLink på eierens telefon før utgivelse; ingen utgivelse uten eierens ja. Appen må åpnes én gang etterpå.
- **Meny i fred i Lexus-systemet (2.54) og slipp uten trykk er ikke hold (2.55):** levert, lest og godkjent (281df74, cded8a2).
- **Samlet i `bil-3130` d85ad95, pushet:** Meny-rettingene, app-veksleren, kalenderen, rettet hjelpetekst. 471 tester, lint 0, skjerm og telefon bygget (`samlet1`). Jobben `bil-kalender` alene: grønn (52106205133), 26 bilder sett. **Full test 52107394991 går.** Så bil-økt etter `tools/bilokt/OKT-3.13.0.md`. Turnus-testfilen er klar (`Turnus-beta-carlink.apk`, cb23ab85…, 1.7/8, samme signatur som utgitt).
- **Avslåtte avtaler skjules** (eierens ja): ea8af43, lest, lagt på `bil-3130` lokalt (pushes når full test er ferdig). Ny telefonfil `CarLink-Sender-beta-samlet2.apk` (342a017c…) gjelder i stedet for `samlet1`; skjermfila er fortsatt `samlet1`.
- **«Messages» på Legg på (2.57, eierens ja):** `noe-er-feil`, `bil-leggpaa-sms` fra d85ad95. Avventer rapport; krever ny skjermfil.
- **Musikksiden med Maps (2.26):** tegning låst, prøven er klar for bil-økt, bygges først etterpå (`kartvindu`).
Så: les, slå sammen, én full test, bil-prøve, eierens ja.

## Deretter
Musikken når Maps snakker (2.22, foreslått undersøkt til 3.13.0), bilsignaler, paringskode, nøkkelrotasjon trinn 2, SIM/4G, ZLink, rydding i lab-grener (spør først). Til slutt FINAL (3.1) når eieren sier det.
På vent: fartsskiltet (2.12), talestyring, HP-maskinen. Droppet: AHD-kamera.

## Venter på eieren
- Oppdatere skjerm og telefon til 3.12.0, og sende en logg etter en vanlig tur.

## Må ikke glemmes
- Systemloggen i «Noe er feil» er ikke med; den lages sammen med 2.14.
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

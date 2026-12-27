# Status nå – leses først, skrives på nytt hver gang noe endrer seg

Høyst én side. Ingen historikk her: detaljene står i PLAN.md (den ene lista), bakgrunnen i HANDOVER.md.
**Sist oppdatert:** 27. des. 2026.

## Ute hos eieren
- **Utgitt 27. des.: 3.12.0** (7173101, versionCode 430, kjøring 52105759084). Filene er kontrollert. Hele kjøringen er grønn.
- **På bilskjermen:** testversjonen `samlet4` (samme app som 3.12.0), magneten på. Telefonen: `3.13.0-beta-samlet2` og Turnus-testfilen, lagt inn av eieren 27. des.
- **Ikke prøvd i bilen:** kjøring, tilbake til Maps etter R, en ekte samtale, meldingskortet, tom kø. Se etter dette, «SAFETY» og «no buttons known» (2.46) i neste logg.
- **Veien tilbake:** `bilokt-resultat/CarLink-3.11.1-publisert.apk`.

## 3.13.0 i gang
- **App-veksleren (2.53) og kalenderen (2.52):** `showroom-1-meny`, `bil-kalender` (7419eb4, dcc00d3, 205ae4a). Lest og godkjent av koordinatoren. Prøven på `bil-kalender-lab` ble grønn.
- **Turnus-delen:** Turnus-chatten `local_584d96a8-da6d-4c4c-839c-b42f0b1fe67d`, `carlink-rotasjon` 6c4132a, lest, lokalt. Prøves mot CarLink på eierens telefon før utgivelse; ingen utgivelse uten eierens ja. Appen må åpnes én gang etterpå.
- **Meny i fred i Lexus-systemet (2.54) og slipp uten trykk er ikke hold (2.55):** levert, lest og godkjent (281df74, cded8a2).
- **Alt samlet i `bil-3130` acf9e05, pushet:** Meny-rettingene, app-veksleren, kalenderen, avslåtte avtaler skjult, «Messages» på Legg på (2.57). 480 tester, lint 0. Første full test (d85ad95, 52107394991) helt grønn. Full test av acf9e05 (52111574894): alt grønt unntatt tunneltesten i `bil-android9`. Årsak: veidataene kunne ikke hentes i emulatoren («Connection reset by peer» 13:02), så tunnelen var ukjent. Veikoden er ikke endret, og testen var grønn i 52107394991: nettfeil, holder ikke noe igjen. **Klar for bil-økt.**
- **Filer til prøven:** skjerm `CarLink-beta-samlet2.apk` (0b18f086…), telefon `CarLink-Sender-beta-samlet2.apk` (342a017c…), `Turnus-beta-carlink.apk` (cb23ab85…). Telefondelen av testen er grønn, og begge telefonfilene ligger på eierens Google Disk (27. des.): lagt inn av eieren samme dag («Ja, alt er bra»), turnusen som før (del A i `tools/bilokt/OKT-3.13.0.md`); bilen når alt er grønt.
- **Musikksiden med Maps (2.26):** tegning låst, prøven er klar for bil-økt, bygges først etterpå (`kartvindu`).
Så: les, slå sammen, én full test, bil-prøve, eierens ja.

## Deretter
Musikken når Maps snakker (2.22, foreslått undersøkt til 3.13.0), bilsignaler, paringskode, nøkkelrotasjon trinn 2, SIM/4G, ZLink, rydding i lab-grener (spør først). Til slutt FINAL (3.1) når eieren sier det.
På vent: fartsskiltet (2.12), talestyring, HP-maskinen. Droppet: AHD-kamera.

## Venter på eieren
- Bil-økt for 3.13.0 når full test er grønn. En logg etter en vanlig tur.

## Må ikke glemmes
- Systemloggen i «Noe er feil» er ikke med; den lages sammen med 2.14.
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

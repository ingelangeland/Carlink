# Status nå – leses først, skrives på nytt hver gang noe endrer seg

Høyst én side. Ingen historikk her: detaljene står i PLAN.md (den ene lista), bakgrunnen i HANDOVER.md.
**Sist oppdatert:** 27. des. 2026.

## Ute hos eieren
- **Utgitt 27. des.: 3.13.0** (cd16741, versionCode 434, kjøring 52117725938). Filene er kontrollert. Simuleringene i kjøringen gikk da dette ble skrevet; se spesielt tunneltesten.
- **På skjermen og telefonen:** `3.13.0-beta-samlet2` til eieren oppdaterer. Magneten på, hold på Legg på = Messages. Telefonen har Turnus-testfilen (`Turnus-beta-carlink.apk`, 1.7/8).
- **Ikke prøvd i bilen:** kjøring, tilbake til Maps etter R, en ekte samtale, meldingskortet, tom kø, en avslått avtale. Se etter dette, «SAFETY», «never sent the press» (2.55) og «no buttons known» (2.46) i neste logg.
- **Veien tilbake:** `bilokt-resultat/CarLink-3.12.0-publisert.apk`.

## Neste
- **Turnus-appen:** `carlink-rotasjon` 6c4132a, virker mot CarLink på eierens telefon og i bilen. Gis ut av Turnus-chatten `local_584d96a8-da6d-4c4c-839c-b42f0b1fe67d` (må ha høyere versjon enn 1.7) bare etter eierens ja.
- **3.14.0, ikke startet:** musikksiden med Maps (2.26, `kartvindu`): tegning låst, skjermen har det som trengs, prøven bygges på nytt fra 3.13.0 og kjøres i bilen før noe bygges. Musikken når Maps snakker (2.22), foreslått undersøkt samtidig. Forstørret under samtalevinduet (2.56) og andre småting i utseendet.

## Deretter
Bilsignaler, paringskode, nøkkelrotasjon trinn 2, SIM/4G, ZLink, rydding i lab-grener (spør først). Til slutt FINAL (3.1) når eieren sier det.
På vent: fartsskiltet (2.12), talestyring, HP-maskinen. Droppet: AHD-kamera.

## Venter på eieren
- Oppdatere skjerm og telefon til 3.13.0. Ja til å gi ut Turnus. En logg etter en vanlig tur.

## Må ikke glemmes
- Systemloggen i «Noe er feil» er ikke med; den lages sammen med 2.14.
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

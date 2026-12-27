# Status nå – leses først, skrives på nytt hver gang noe endrer seg

Høyst én side. Ingen historikk her: detaljene står i PLAN.md (den ene lista), bakgrunnen i HANDOVER.md.
**Sist oppdatert:** 27. des. 2026.

## Ute hos eieren
- **Utgitt 27. des.: 3.13.0** (cd16741, versionCode 434, kjøring 52117725938). Filene er kontrollert. Hele kjøringen er grønn, også tunneltesten.
- **På skjermen:** utgitte 3.13.0 (lagt inn 27. des. 15:46). **På telefonen:** `3.13.0-beta-samlet2` til eieren oppdaterer. Magneten på, hold på Legg på = Messages. Telefonen har Turnus-testfilen (`Turnus-beta-carlink.apk`, 1.7/8).
- **Ikke prøvd i bilen:** kjøring, tilbake til Maps etter R, en ekte samtale, meldingskortet, tom kø, en avslått avtale. Se etter dette, «SAFETY», «never sent the press» (2.55) og «no buttons known» (2.46) i neste logg.
- **Veien tilbake:** `bilokt-resultat/CarLink-3.12.0-publisert.apk`.

## Neste
- **Turnus 1.8:** eieren sa ja 27. des. Gis ut av Turnus-chatten `local_584d96a8-da6d-4c4c-839c-b42f0b1fe67d`. Alt er klart, men chatten vil ha eierens ja direkte hos seg før den gir ut. Så kontrolleres filen.
- **3.14.0 startet 27. des. (eier: «start»):**
  - Musikksiden med Maps (2.26): **prøvd i bilen 27. des.**: grunnlaget virker, fem ting må løses (`tools/bilokt/OKT-3.14.0.md`). **Eieren sa ja til å bygge siden;** `kartvindu` har fått START (gren `bil-musikk-kart` fra defbaea). **Levert og godkjent for bilen: 25b4b82 (507 tester, ikke pushet).** Bil-økt etter `tools/bilokt/OKT-3.14.0-2.md`, i ett bygg med kalenderen, før push. Med i bygget (eier 27. des.): ved bilstart kommer kartvisningen tilbake hvis den sto framme ved bil av, ellers hjemmeskjermen; vanlig Maps skal ikke vises, bare CarLinks kartside.
  - Musikken når Maps snakker (2.22): `raskere-oppstart` har levert: prøve av skjermens eget filter i bilen (setprop i minnet) krever eierens ja; beviset er sjekket.
  - Rulleknappene i kalenderen (2.58): START sendt til `showroom-1-meny` (gren `bil-kalender-rull`). **Levert og godkjent (6e74165).** Begge samlet i `bil-3140` 1c24efa = `3.14.0-beta-samlet`, **klar for bilen**, ikke pushet.
  - Telefonens tastatur skriver på skjermen (2.59): ønsket av eieren, etter musikksiden. Sammen med CarLink-tastaturet på skjermen (2.60): eieren får ikke skrevet i tekstfelt; gjenskapes i neste bil-økt.
  - Forstørret under samtalevinduet (2.56): levert og godkjent (`bil-under-vindu` defbaea, også i min klon), tas med når 3.14.0 samles.

## Deretter
Bilsignaler, paringskode, nøkkelrotasjon trinn 2, SIM/4G, ZLink, rydding i lab-grener (spør først). Til slutt FINAL (3.1) når eieren sier det.
På vent: fartsskiltet (2.12), talestyring, HP-maskinen. Droppet: AHD-kamera.

## Venter på eieren
- Ja eller nei til skjermens lydfilter (2.22): «ja til filteret».
- Oppdatere telefonen til 3.13.0. En logg etter en vanlig tur.

## Må ikke glemmes
- Systemloggen i «Noe er feil» er ikke med; den lages sammen med 2.14.
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

# Status nå – leses først, skrives på nytt hver gang noe endrer seg

Høyst én side. Ingen historikk her: detaljene står i PLAN.md (den ene lista), bakgrunnen i HANDOVER.md.
**Sist oppdatert:** 28. des. 2026.

## Ute hos eieren
- **Utgitt 28. des. kl. 14:19: 3.15.0** (a0c5b38, versionCode 439, kjøring 52302485543). Filene er kontrollert: samme signatur (530e00b3…), ingen nye tillatelser; bilskjerm 9f8870bf…, telefon f1aab9ff…, Diagnose 76159547…. Grenen (52296751047) var helt grønn; hovedgrenens egen også.
- **På skjermen:** `3.15.0-beta-stil6`, samme kode som 3.15.0; tilbys oppdatering selv. «Music drop ratio» sto på 100 ved siste avlesning (28. des. 12:51): da demper CarLink; under 100 demper skjermen. Eieren velger selv, ikke mas. Maps-stemmen står på 33 av 40.
- **På telefonen:** sist kjent `3.13.0-beta-samlet2`, til eieren oppdaterer. Turnus-testfilen (1.7/8) til Turnus 1.8 (utgitt 27. des.) er lagt inn; oppdatering fra testfilen er ikke prøvd.
- **Se etter i neste kjørelogg:** kartet som roterer etter R (2.70), «never reported» (2.65), «SAFETY», «never sent the press» (2.55), «no buttons known» (2.46), meldingskortet, tom kø, en avslått avtale.
- **Veien tilbake:** `bilokt-resultat/CarLink-3.14.0-publisert.apk` med `install -r -d`.

## Neste
- **Telefonappen med fire faner (2.63):** ferdig bygget og lest, gren `bil-telefonapp` (367c867, ikke pushet; kopi i `bilokt-resultat/lokale-grener/`). Testversjon `3.16.0-beta-fane1` på Google Disk. Etter eierens ja: `VERSION` 3.16.0, push én gang, full simulering, ja, utgivelse.
- **Google Maps raskere ved rutestart (2.71) er prioritet:** vanlig Google Maps stopper like lenge som kartsiden. Fem tiltak klare (`musikkart/MAPS-BILPLAN.md`), ingen prøvd. Første er alltid mørkt tema; måles i mørket.
- **Ruten tilbake etter bil av/på (2.66),** bare hvis eieren navigerte.
- **Navnet på spillelista (2.69):** venter på en måling som erstatter køen i YouTube Music.
- **CarLink-tastaturet på skjermen (2.60) tas før telefonens tastatur (2.59)** (eier 28. des.: «vi kan vente med denne og se hvordan tastaturet på skjermen blir først»). 2.59 er på vent til 2.60 er prøvd.

## Deretter
Bilsignaler, paringskode, nøkkelrotasjon trinn 2, SIM/4G, ZLink, rydding i lab-grener (spør først). Til slutt FINAL (3.1) når eieren sier det.
På vent: fartsskiltet (2.12), talestyring, HP-maskinen. Droppet: AHD-kamera.

## Venter på eieren
- Prøve telefonappen `CarLink-Sender-beta-fane1.apk` (2.63) på telefonen og i bilen.
- Neste gang skjermen er på (ca. 15 min, trenger ikke eieren selv): målingen av køen i YouTube Music (2.69). Eier: «ja til YTM».
- Oppdatere skjermen og telefonen til 3.15.0, og Turnus til 1.8. En logg etter en vanlig tur, gjerne i mørket: den nye stilen er ikke sett da.

## Må ikke glemmes
- Systemloggen i «Noe er feil» er ikke med; den lages sammen med 2.14.
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

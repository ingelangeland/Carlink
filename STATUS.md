# Status nå – leses først, skrives på nytt hver gang noe endrer seg

Høyst én side. Ingen historikk her: detaljene står i PLAN.md (den ene lista), bakgrunnen i HANDOVER.md.
**Sist oppdatert:** 28. des. 2026.

## Ute hos eieren
- **Utgitt 28. des.: 3.14.0** (ef98467, versionCode 436, kjøring 52276246105). Filene er kontrollert: samme signatur som 3.13.0 (530e00b3…), ingen nye tillatelser på skjermen; bilskjerm 6958ea00…, telefon 462117d7…, Diagnose d12f7b24…. Simuleringen av grenen (52270755145) var helt grønn; i utgivelsens egen kjøring ble `bil-avspilling` rød, de sju andre grønne: feil i testskriptet, ikke i appen (2.75), rettes med neste push.
- **På skjermen:** `3.14.0-beta-samlet9`, samme kode som 3.14.0; tilbys oppdatering selv. «Music drop ratio» står på **79** etter eierens valg («den står på 79 nå og det fungerer fint»): da demper skjermen, og CarLinks myke demping er ikke i bruk. 100 = CarLink demper. Ikke mas om dette; ta det opp hvis eieren nevner hopp mellom setningene. Maps-stemmen står på 33 av 40.
- **På telefonen:** sist kjent `3.13.0-beta-samlet2`, til eieren oppdaterer. Turnus-testfilen (1.7/8) til Turnus 1.8 (utgitt 27. des.) er lagt inn; oppdatering fra testfilen er ikke prøvd.
- **Se etter i neste kjørelogg:** kartet som roterer etter R (2.70), «never reported» (2.65), «SAFETY», «never sent the press» (2.55), «no buttons known» (2.46), meldingskortet, tom kø, en avslått avtale.
- **Veien tilbake:** `bilokt-resultat/CarLink-3.13.0-publisert.apk` med `install -r -d`, og «Music drop ratio» på 79.

## Neste
- **3.15.0 (eier 28. des.: «ja» til rekkefølgen):** varsler, telefon, meldinger og samtalevindu i ny stil (2.62, kombo 3 B, `bilokt-resultat/forslag/telefon-varsler/BYGG-kombo-3-B.md`). Så telefonappen med fire faner (2.63, forslag 1). Grenen `bil-3150` finnes, så langt bare med firkantet hjemskjerm (2.74); **2.62 startet 28. des. (eier: «start»)** hos `showroom-1-meny`: ferdig (72dae4c, 91bf723, fdb7c34), lest, sammenlignet med tegningen og godtatt; samlet i `bil-3150` (bunt i `lokale-grener/`). **`3.15.0-beta-stil1` er klar** (526dab8a…, 597 tester 0 feil), prøvd i bilen 28. des. kl. 12:50; tre feil funnet og rettet der (lysende felt, treg musa, rader som ikke lyste). **`3.15.0-beta-stil6` (7db774f, 4c626368…) ligger på skjermen**, **godkjent av eieren i bilen** («Begge var fine»: Messages og Full screen): `tools/bilokt/OKT-3.15.0.md`. Samlet som 3.15.0 (8866962, `bil-3150`), full simulering 52296751047 helt grønn (bygg + 8, også avspillingen på første forsøk). **Venter på eierens ja til utgivelse.** Avspillingstesten (2.75) er rettet (b351397, `bil-fast-avspilling`), lab 52288391210 grønn to ganger; hentes inn i `bil-3150` før push. 2.63 er ikke startet.
- **Google Maps raskere ved rutestart (2.71) er prioritet:** vanlig Google Maps stopper like lenge som kartsiden. Fem tiltak klare (`musikkart/MAPS-BILPLAN.md`), ingen prøvd. Første er alltid mørkt tema; måles i mørket.
- **Ruten tilbake etter bil av/på (2.66),** bare hvis eieren navigerte.
- **Navnet på spillelista (2.69):** venter på en måling som erstatter køen i YouTube Music.
- **CarLink-tastaturet på skjermen (2.60) tas før telefonens tastatur (2.59)** (eier 28. des.: «vi kan vente med denne og se hvordan tastaturet på skjermen blir først»). 2.59 er på vent til 2.60 er prøvd.

## Deretter
Bilsignaler, paringskode, nøkkelrotasjon trinn 2, SIM/4G, ZLink, rydding i lab-grener (spør først). Til slutt FINAL (3.1) når eieren sier det.
På vent: fartsskiltet (2.12), talestyring, HP-maskinen. Droppet: AHD-kamera.

## Venter på eieren
- Neste gang skjermen er på (ca. 15 min, trenger ikke eieren selv): målingen av køen i YouTube Music (2.69). Eier: «ja til YTM».
- Oppdatere skjermen og telefonen til 3.14.0, og Turnus til 1.8. En logg etter en vanlig tur.

## Må ikke glemmes
- Systemloggen i «Noe er feil» er ikke med; den lages sammen med 2.14.
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

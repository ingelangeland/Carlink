# Status nå – leses først, skrives på nytt hver gang noe endrer seg

Høyst én side. Ingen historikk her: detaljene står i PLAN.md (den ene lista), bakgrunnen i HANDOVER.md.
**Sist oppdatert:** 29. des. 2026.

## Ute hos eieren
- **Utgitt 29. des.: 3.18.0** (1acafa9, versjonskode 451, kjøring 52554519025): farge i innstillingene, rent GPS-bytte, kameraet holder seg borte i D, kartretningen etter R, jevnere mus i menyen. Filene er kontrollert: samme signatur (530e00b3…), tillatelser som 3.17.0. Simuleringene på samme kode var grønne på grenen (52411177459); på `main` også alle åtte (musetesten kjørt om igjen: emulatoren hang før CarLink var installert). **Eieren sa ja uten å ha prøvd de tre siste rettingene i bilen.**
- **På skjermen:** `3.18.0-beta-farger` til eieren oppdaterer. **På telefonen:** sist kjent `3.13.0-beta-samlet2`. «Music drop ratio»: eieren velger selv, ikke mas.
- **Se etter i neste kjørelogg:** «SAFETY» og «direction to the map» (2.79, 2.70), «menu standing still» (2.80), «never reported» (2.65), «never sent the press» (2.55), «no buttons known» (2.46).
- **Veien tilbake:** `bilokt-resultat/CarLink-3.17.0-publisert.apk` og `CarLink-Sender-3.17.0-publisert.apk` (lavere versjonskode: spør eieren først).

## Neste
- **3.19.0:** farten på prosessoren i «System»-ruten (2.84) og blinket i innstillingene (2.85), bygget og lest, testversjon `CarLink-beta-fart.apk` klar, full test av `bil-3190` (5d4bb3b, kjøring 53011693546) grønn i alle 8 simuleringene 31. des.; venter på bil-økt og eierens ja. Prøves i samme bil-økt som rettingene i 3.18.0. Ellers bestemmer eieren: SIM/4G og ZLink, «Send log» (2.77), eller FINAL.

## Neste bil-økt (samles, ingen hast)
1. **Kameraet og retningen (2.79, 2.70):** to rygginger med sving, R → D og litt kjøring fremover, med kartsiden framme. Kameraet skal ikke komme igjen, ingen Lexus-meny, kartet riktig etter ca. 1 s.
2. **Musa i innstillingene (2.80):** gå over valgene på et par sider. Les «menu standing still» i loggen.
3. Samtale mens tastaturet er oppe, hvis noen kan ringe.
4. Hakkene i joysticken (2.81, bare lytte): ett halvt minutt over valgene i Lexus-menyen under opptak.
5. App-veksleren («System»): temperatur og «Speed» etter noen minutter og etter ca. en halvtime (2.84). Check for updates i innstillingene: raden skal ikke blinke (2.85).
6. SIM/4G og ZLink, bare hvis det er tid: undersøkes på skjermen.

## Deretter
SIM/4G og ZLink (undersøkes på skjermen), gå gjennom de 29 grenene som ikke er flettet (45 flettede slettet 29. des. på eierens ja, liste i `bilokt-resultat/slettede-grener-20261229.txt`; spør før flere slettes). Nøkkelrotasjonen er ferdig (trinn 2 gjort 9. des., kontrollert i 3.16.0). Til slutt FINAL (3.1) når eieren sier det; instruksen er klar i `FINAL.md`.
På vent: fartsskiltet (2.12), talestyring, HP-maskinen. Droppet: AHD-kamera, telefonens tastatur på skjermen (2.59). 2.71 Google Maps ved rutestart («maps er ok slik det er», 28. des.).

## Venter på eieren
- Oppdatere skjermen og telefonen til 3.18.0, og Turnus til 1.8. En logg etter en vanlig tur, gjerne i mørket: den nye stilen er ikke sett da.

## Må ikke glemmes
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

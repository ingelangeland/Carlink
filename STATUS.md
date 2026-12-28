# Status nå – leses først, skrives på nytt hver gang noe endrer seg

Høyst én side. Ingen historikk her: detaljene står i PLAN.md (den ene lista), bakgrunnen i HANDOVER.md.
**Sist oppdatert:** 28. des. 2026.

## Ute hos eieren
- **Utgitt 28. des. kveld: 3.17.0** (bd86078, versjonskode 448, kjøring 52367115353): tastaturet på skjermen, navnet på spillelista, ruten tilbake etter bil av/på. Filene er kontrollert: samme signatur (530e00b3…), tillatelser som 3.16.0. Før den: 3.16.0 (5cecde0, 445).
- **På skjermen:** `3.17.0-beta-samlet2` (samme kode som 3.17.0), til eieren oppdaterer. «Music drop ratio» sto på 100 ved siste avlesning (28. des. 12:51): da demper CarLink; under 100 demper skjermen. Eieren velger selv, ikke mas. Maps-stemmen står på 33 av 40.
- **På telefonen:** sist kjent `3.13.0-beta-samlet2`, til eieren oppdaterer. Turnus-testfilen (1.7/8) til Turnus 1.8 (utgitt 27. des.) er lagt inn; oppdatering fra testfilen er ikke prøvd.
- **Se etter i neste kjørelogg:** kartet som roterer etter R (2.70), «never reported» (2.65), «SAFETY», «never sent the press» (2.55), «no buttons known» (2.46), meldingskortet, tom kø, en avslått avtale.
- **Veien tilbake:** `bilokt-resultat/CarLink-3.16.0-publisert.apk` og `CarLink-Sender-3.16.0-publisert.apk` med `install -r -d`.

## Neste
- **Neste versjon, 3.18.0** (gren `bil-3180`): farge i innstillingene (2.78) + rent GPS-bytte (2.70). Begge lest og slått sammen. Testversjon `3.18.0-beta-farger` er klar (744 tester, 0 feil), **full simulering helt grønn** (750b02e, 52380702594), menybevegelsen like jevn som i 3.17.0 der → **bil-økt 28. des. 22:15–22:28: fargene godkjent, GPS-byttet virker (0 egne posisjoner). Holdes tilbake: kameraet kom igjen i D og Lexus-menyen viste (2.79), og kartet fikk gammel retning i 5 s av samme grunn (2.70).** Rettes hos `etter-rygging` når eieren sier ja.
- **3.17.0 er prøvd i bilen 28. des. 20:02–20:18** (`3.17.0-beta-samlet2`, gren `bil-3170` 3514db5, full simulering grønn 52357190249). Virker: tastaturet 2.60, navnet på spillelista 2.69, ruten tilbake 2.66, systemloggen 2.14, ren avslutning 1.6. Bedre, ikke ferdig: kartet etter R 2.70. **Gitt ut 28. des. på eierens ja** (bd86078, versjonskode 448, kjøring 52367115353; signatur og tillatelser kontrollert). Vei tilbake: 3.16.0-kopiene i `bilokt-resultat/`.
- **2.70, neste steg:** skjermens egen GPS rapporterer samtidig med telefonens, annenhver posisjon, med feil retning i R. Eieren sa ja til rent bytte; **`kartvindu` bygger på `bil-gpsbytte`**.
- **2.78 Farge i bakgrunnen i innstillingene:** eieren har godkjent (startbildet som i dag med valgene hevet, undersidene med to farger, D). **`showroom-1-meny` bygger på `bil-menyfarge`.** Fasit `bilokt-resultat/innstillinger-utkast/ark-FASIT.png`. I bilen: bevegelsen når et valg trykkes, og fargene i mørket.

## Neste bil-økt (samles, ingen hast; `CarLink-beta-farger.apk`, opptak `bilokt-resultat/okt21-3180/opptak.sh`)
1. **Innstillingene (2.78),** helst i mørket: alle åtte valg på startbildet treffes, bevegelsen er jevn begge veier, fargene passer, ingen striper. Les `menu glide`, `menu opened in`, `menu colour`, `menu closed`.
2. **GPS-byttet og kartet etter R (2.70):** kjør fremover, rygg med sving, kjør videre; helst litt vanlig kjøring, gjerne tunnel. Ta skjermens systemlogg hele tiden, tell med `musikkart/gps-kilder.py`: skjermens egne posisjoner etter en overtakelse skal være 0.
3. Samtale mens tastaturet er oppe, hvis noen kan ringe.
4. SIM/4G og ZLink, bare hvis det er tid: undersøkes på skjermen.

## Deretter
SIM/4G og ZLink (undersøkes på skjermen), rydding i lab-grener (spør først). Nøkkelrotasjonen er ferdig (trinn 2 gjort 9. des., kontrollert i 3.16.0). Til slutt FINAL (3.1) når eieren sier det.
På vent: fartsskiltet (2.12), talestyring, HP-maskinen. Droppet: AHD-kamera, telefonens tastatur på skjermen (2.59). 2.71 Google Maps ved rutestart («maps er ok slik det er», 28. des.).

## Venter på eieren
- Oppdatere skjermen og telefonen til 3.17.0, og Turnus til 1.8. En logg etter en vanlig tur, gjerne i mørket: den nye stilen er ikke sett da.

## Må ikke glemmes
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

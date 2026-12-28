# Status nå – leses først, skrives på nytt hver gang noe endrer seg

Høyst én side. Ingen historikk her: detaljene står i PLAN.md (den ene lista), bakgrunnen i HANDOVER.md.
**Sist oppdatert:** 28. des. 2026.

## Ute hos eieren
- **Utgitt 28. des. kl. 17:25: 3.16.0** (5cecde0, versionCode 445, kjøring 52335338288): telefonappen med fire faner. Filene er kontrollert: samme signatur (530e00b3…), ingen nye tillatelser; bilskjerm c128e58e…, telefon 8dbe3208…, Diagnose 17b946d1…. Grenen (52327314004) var helt grønn; på hovedgrenen ble `bil-musevei` rød på en prøve med sikringen slått av (PLAN 1.18); det som går i bilen, var grønt der.
- **På skjermen:** `3.17.0-beta-tast3` (3.15.0 + tastaturprøven); tilbake: `CarLink-3.15.0-publisert.apk`. «Music drop ratio» sto på 100 ved siste avlesning (28. des. 12:51): da demper CarLink; under 100 demper skjermen. Eieren velger selv, ikke mas. Maps-stemmen står på 33 av 40.
- **På telefonen:** sist kjent `3.13.0-beta-samlet2`, til eieren oppdaterer. Turnus-testfilen (1.7/8) til Turnus 1.8 (utgitt 27. des.) er lagt inn; oppdatering fra testfilen er ikke prøvd.
- **Se etter i neste kjørelogg:** kartet som roterer etter R (2.70), «never reported» (2.65), «SAFETY», «never sent the press» (2.55), «no buttons known» (2.46), meldingskortet, tom kø, en avslått avtale.
- **Veien tilbake:** `bilokt-resultat/CarLink-3.15.0-publisert.apk` og `CarLink-Sender-3.15.0-publisert.apk` med `install -r -d`.

## Neste
- **Ruten tilbake etter bil av/på (2.66) → 3.17.0** (eier 28. des.), bare hvis eieren navigerte: løsningen er godkjent, `kartvindu` bygger den etter 2.69. Hviler på at Google Maps husker ruten selv (sett én gang).
- **Navnet på spillelista (2.69) → 3.17.0** (eier 28. des.): `kartvindu` bygger, gren `bil-listenavn` fra `main`. Bare lister startet fra Favorites. Slås sammen med `bil-tastatur` til én testversjon før bil-økten.
- **3.17.0 samler alt** (eier 28. des.: «Småting og ønsker skal være i samme test og bygg»): tastaturet 2.60 · spillelistenavn 2.69 · ruten 2.66 · systemloggen i «Noe er feil» · ren avslutning av hjelpeprogrammene (1.6) · 2.5 og 2.70 (forslag leses først). Lagt bort: 1.5, sammenslåingen i 1.6 og nye bilsignaler. Lokal samlegren `bil-3170`. Hver del er egen commit og tas ut hvis den ikke er god nok.
- **CarLink-tastaturet (2.60) → 3.17.0:** `smart-magnet`, gren `bil-tastatur` (ikke pushet). tast3 prøvd 28. des.: «fungerer greit» (Hjem, statuslinja, skrivefeltet og stilen). **tast4 er klar, ikke prøvd** (5cc34dd): Delete skal slette videre når ordet i arbeid er tomt. Ikke prøvd: rygging og samtale med tastaturet oppe. Deretter: eierens ja → flettes på `main`, full simulering, utgivelse.

## Neste bil-økt (samles; eieren kalles først når flere ting er klare)
1. **Tastaturet, tast4:** slette hele teksten med Delete i YouTube Music, Play og Chrome, også med langt trykk.
2. **Tastaturet oppe:** sett i revers (kameraet skal komme, tastaturet bort), og få en samtale.
3. **Kartet som roterer etter R (2.70):** kan prøves i samme rygging.
4. **Navnet på spillelista (2.69):** start en liste fra Favorites, bytt liste i YouTube Music, la en kort liste gå ut.
5. **Systemloggen i «Noe er feil»:** ett dobbelttrykk på Legg på mens musa brukes.
6. **Sist, bare én gang:** naviger, slå bilen av og på, og se at ruten fortsetter (2.66). Bilen skal av og på minst mulig (eier 28. des.).

## Deretter
SIM/4G og ZLink (undersøkes på skjermen), rydding i lab-grener (spør først). Nøkkelrotasjonen er ferdig (trinn 2 gjort 9. des., kontrollert i 3.16.0). Til slutt FINAL (3.1) når eieren sier det.
På vent: fartsskiltet (2.12), talestyring, HP-maskinen. Droppet: AHD-kamera, telefonens tastatur på skjermen (2.59). 2.71 Google Maps ved rutestart («maps er ok slik det er», 28. des.).

## Venter på eieren
- Oppdatere telefonen til 3.16.0 og Turnus til 1.8. **Skjermen oppdateres ikke før tastaturet er ferdig prøvd.** En logg etter en vanlig tur, gjerne i mørket: den nye stilen er ikke sett da.

## Må ikke glemmes
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

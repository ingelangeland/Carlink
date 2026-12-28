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
- **3.17.0 samler alt** (eier 28. des.: «Småting og ønsker skal være i samme test og bygg»), gren `bil-3170`: tastaturet 2.60 (tast4) · navnet på spillelista 2.69 · kartsiden tilbake etter bil av/på 2.66 (eieren trykker Start selv) · systemloggen i «Noe er feil» · ren avslutning 1.6 · kjøreretningen til Maps holdes i R og i ro 2.70 (f406259, lest og slått sammen; ny testversjon `samlet2`, ny simulering etterpå; første simulering uten 2.70 var helt grønn, 52347808102). Alt lest av koordinatoren. Testversjon `3.17.0-beta-samlet` er klar (690 tester, 0 feil). **Full simulering går før bil-økten,** så bilen brukes minst mulig → én bil-økt → eierens ja → utgivelse. Lagt bort: 1.5, sammenslåing i 1.6, nye bilsignaler; 2.5 til FINAL.

## Neste bil-økt (samles; `CarLink-beta-samlet2.apk`, opptak `bilokt-resultat/okt20-3170/opptak.sh`)
1. **Delete:** skriv to ord og slett alt, i YouTube Music, Play og Chrome. Prøv også langt trykk.
2. **Navnet på spillelista:** start en liste fra Favorites (navnet under artisten) · tilfeldig rekkefølge midt i · start en annen liste i YouTube Music (navnet bort).
3. **Noe er feil:** ett dobbelttrykk på Legg på mens musa brukes. Vi leser `marklog:` fra PC-en.
4. **Rygging og samtale med tastaturet oppe:** kameraet kommer, tastaturet bort. Rygg også med kartsiden framme, etter å ha kjørt fremover i minst 10 km/t: kartet skal stå riktig vei når det kommer tilbake (2.70).
5. **Sist, bare én gang av og på:** musikk fra Favorites, mål i Maps på kartsiden, Start, gå til hjemmeskjermen, bilen av 2–3 min, på, rør ingenting i 60 s. Kartsiden skal komme av seg selv; se om ruten står med Start. Skjermbilde fra PC-en før og etter.

## Deretter
SIM/4G og ZLink (undersøkes på skjermen), rydding i lab-grener (spør først). Nøkkelrotasjonen er ferdig (trinn 2 gjort 9. des., kontrollert i 3.16.0). Til slutt FINAL (3.1) når eieren sier det.
På vent: fartsskiltet (2.12), talestyring, HP-maskinen. Droppet: AHD-kamera, telefonens tastatur på skjermen (2.59). 2.71 Google Maps ved rutestart («maps er ok slik det er», 28. des.).

## Venter på eieren
- Oppdatere telefonen til 3.16.0 og Turnus til 1.8. **Skjermen oppdateres ikke før tastaturet er ferdig prøvd.** En logg etter en vanlig tur, gjerne i mørket: den nye stilen er ikke sett da.

## Må ikke glemmes
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

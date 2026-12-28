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
- **Google Maps raskere ved rutestart (2.71) er prioritet:** vanlig Google Maps stopper like lenge som kartsiden. Fargebyttet ved rutestart er en stor del av hakkingen (målt 28. des.: 0,5–0,7 mot 1,0–1,5 s stillstand). Åpent: mørkt kart også i oversikten.
- **Ruten tilbake etter bil av/på (2.66),** bare hvis eieren navigerte.
- **Navnet på spillelista (2.69):** målt 28. des.; kan lages trygt bare for lister startet fra Favorites.
- **CarLink-tastaturet (2.60) → 3.17.0:** `smart-magnet`, gren `bil-tastatur` (ikke pushet). tast3 prøvd 28. des.: «fungerer greit» (Hjem, statuslinja, skrivefeltet og stilen). **tast4 bygges:** Delete skal slette videre når ordet i arbeid er tomt. Ikke prøvd: rygging og samtale med tastaturet oppe. Deretter: eierens ja → flettes på `main`, full simulering, utgivelse. 2.59 (telefonens tastatur) etter det.

## Neste bil-økt (samles; eieren kalles først når flere ting er klare)
1. **Tastaturet, tast4:** slette hele teksten med Delete i YouTube Music, Play og Chrome, også med langt trykk.
2. **Tastaturet oppe:** sett i revers (kameraet skal komme, tastaturet bort), og få en samtale.
3. **Kartet som roterer etter R (2.70):** kan prøves i samme rygging.
4. **Ikke klart ennå, tas med hvis det blir ferdig:** mørkt Google Maps ved rutestart (2.71), ruten tilbake etter bil av/på (2.66), navnet på spillelista (2.69).

## Deretter
Bilsignaler, paringskode, nøkkelrotasjon trinn 2, SIM/4G, ZLink, rydding i lab-grener (spør først). Til slutt FINAL (3.1) når eieren sier det.
På vent: fartsskiltet (2.12), talestyring, HP-maskinen. Droppet: AHD-kamera.

## Venter på eieren
- Oppdatere telefonen til 3.16.0 og Turnus til 1.8. **Skjermen oppdateres ikke før tastaturet er ferdig prøvd.** En logg etter en vanlig tur, gjerne i mørket: den nye stilen er ikke sett da.

## Må ikke glemmes
- Systemloggen i «Noe er feil» er ikke med; den lages sammen med 2.14.
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

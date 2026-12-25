# Status nå – leses først, skrives på nytt hver gang noe endrer seg

Høyst én side. Ingen historikk her: detaljene står i PLAN.md (den ene lista), bakgrunnen i HANDOVER.md.
**Sist oppdatert:** 25. des. 2026, sent på kvelden.

## Ute hos eieren
- **Utgitt:** 3.10.0 (bygg 375), 23. des. Telefonen har denne.
- **På bilskjermen:** testversjonen 3.11.0-beta-rettet (`bilokt-resultat/CarLink-beta-rettet.apk`, `bil-3110-rett` 5a1308a, sha256 cdb3ecf8…), alt grønt i kjøring 51836969008.
  Bil-økt 2 25. des. 21:07–21:30: R1–R4 og R6–R9 bestått. Trygg å kjøre med.
- **Veien tilbake:** `bilokt-resultat/CarLink-3.10.0-publisert.apk`.

## Neste: 3.11.0
Siste runde er ferdig på PC-en hos `showroom-1-meny`: `bil-3110-rett` 4d0c38d, fire commits oppå 5a1308a, **ikke pushet**.
Koordinatoren har lest endringene og sett bildene 25. des., ingen feil funnet. 351 kjernetester, lint 0 feil, alle tre apper bygger.

| PLAN | Hva | Commit |
|---|---|---|
| 2.32, 2.33 | Fast størrelse på pekeren, tre størrelser på ikonene | 55bfbdd |
| 2.34 | Fire morgenkurver, par på samme rad | 522d2a6 |
| 2.35 | Meldinger åpner lettere, ting vokser færre ganger | c1a1788 |
| 2.36 | Nye navn på 59 valg | 4d0c38d |

1. ◐ Eieren har sett bildene: pekeren er grei, men Small skal være helt fylt uten hvitt punkt. `showroom-1-meny` lager det som en femte commit.
2. ☐ Les den, svar «PUSH» for den nøyaktige commiten, full simulering, se bildene fra Android 9.
3. ☐ Ny testversjon på skjermen, kort bilprøve av bare det nye (tabellen over), og kjøretur med logg (R10).
4. ☐ Eierens ja → VERSION 3.11.0, flett til `main`, gi ut. Si først hva som ikke er prøvd i bil: samtalevinduet, meldingskortet og Legg på i en ekte samtale.

## Venter på eieren
- Ingenting før 3.11.0 er klar for en ny bilprøve.
- Classic-menyen (2.37) tegnes på nytt hos `nytt-utseende`: samme tre som Showroom, men mot høyre og med de samme bevegelsene. Vises til eieren når den er klar. Bygges etter 3.11.0.

## Etter 3.11.0
Magneten «lys, ikke dra» (1.17, eieren sa ja; `smart-magnet` får START når 3.11.0 er ute), Classic-menyen (2.37), musikksiden med kart (2.26, tegning låst) og
oppsummering per tur (2.15). Deretter spillelister og tom kø, minne, animasjoner, bilsignaler, fartsskilt, paringskode, nøkkelrotasjon trinn 2, småfeil (2.28), FINAL (3.1).

## Må ikke glemmes
- Magneten er skjult i 3.11.0. Den nye flytter aldri prikken, og gjelder bare CarLinks hjemmeskjerm og menyer.
- Systemloggen i «Noe er feil» er ikke med; den lages sammen med 2.14.
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

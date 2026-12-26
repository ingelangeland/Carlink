# Status nå – leses først, skrives på nytt hver gang noe endrer seg

Høyst én side. Ingen historikk her: detaljene står i PLAN.md (den ene lista), bakgrunnen i HANDOVER.md.
**Sist oppdatert:** 26. des. 2026.

## Ute hos eieren
- **Utgitt:** 3.10.0 (bygg 375), 23. des. Telefonen har denne.
- **På bilskjermen siden 26. des. 13:05:** testversjonen 3.11.0-beta-menyer (`bil-menyer` 91b4dfb). Bil-økt 3 pågår: N1–N6 og F1 bestått, F3 målt 59 og 19 ms (før 111–289).
  Fire funn fra eieren skal rettes før utgivelse: PLAN 2.38. F6 bilstart: eieren sier som før, loggen bekrefter det (telefon etter 8,6 s, musikk ca. 13 s etter hjemmeskjermen, musa klar). Gjenstår: N7 minne, F4, F5, kjøretur (R10).
  Raskere tilbake etter rygging (PLAN 2.39) lages av `etter-rygging` (kameratesten i bilen bestått 26. des. 13:40). 2.38, 2.39 og 2.40 er slått sammen (eierens ja 26. des.): **`bil-3110-samlet` 150df9e**, 386 tester, lint 0. Full test 51958277327 av 78bfd2b var rød på to menysjekker (Snap = Off ga ikke lys, og en skriptfeil); rettet og lest. **Ny full test 51964559398: alle jobber grønne.** **Bil-økt 4 kjørt 26. des. 16:51–17:12:** rygging, svart stripe, ikoner og temaer bestått; `samlet4` ligger i bilen. **Lys og zoom i menyene feilet** (musa brukte gamle plasser, bevist). **Rettet og lest: `bil-3110-samlet` 907af97** (menylyset, Top icons som liste, All apps i ny Classic), 391 tester, lint 0, `CarLink-beta-samlet5.apk` (sha256 3eba312f…). Full test 51982327928: bygg, telefon og avspilling grønne, de to skjermtestene avbrutt av tidsgrensen på 30 min (skriptet ble lengre, ikke appen). Grensen er nå 45 min (80cbb9b, bare skript). **Full test 51986604667: rød, bare på museveien.** Bilfeilen er gjenskapt; med direkte lesing lyste 48 av 48 steder. At musa manglet knapper etter omstart er bevist å gjelde bare til stikka røres (lab 51992749476); appen endres ikke. Museveien er nå egen jobb. **Full test 51996676131 av 2dadf56: alle jobber grønne**, 0 feil på 10 800 steg på PC, bildene sett. **Bil-økt 5 kjørt 26. des. 21:09–21:28: alt bestått unntatt farten i All apps (2.47), som må rettes før utgivelse. 2.48 og 2.49 er med i samme runde hos `showroom-1-meny`.** **Ryggingen (2.41 og 2.42) er også med i 3.11.0 nå, hos `etter-rygging` på `bil-rygging-2`; slås sammen før full test.** **Alt er slått sammen (8fa8d48), 402 tester, lint 0, `CarLink-beta-samlet7.apk` (sha 6c6aaef2…). Full test 52013548976: alle jobber grønne** (museveien: bilfeilen gjenskapt uten rettelsene, 20 av 51 mørke; 0 av 51 med), minne og bilder i ro som før, bildene sett. **Bil-økt 6 bestått 26. des. 23:27–23:38.** Gjenstår: kjøretur med logg (R10) på `samlet7`, så eierens ja til utgivelse. 2.51 (svart dekke inn i R) lages til versjonen etter. Opprinnelig liste: (L1–L7, R10 i `tools/bilokt/OKT-3.11.0.md`) med `CarLink-beta-samlet6.apk`. Er den grønn: bildene ses, så bil-økt 5. Gjenstår i bilen: menylyset, telefonnavnet (M4), F4, F5, bilstart (M6), kjøretur med logg (R10).
- **Veien tilbake:** `bilokt-resultat/CarLink-3.10.0-publisert.apk`.

## Neste: 3.11.0
Siste runde er ferdig: `bil-3110-rett` abf683f, **alt grønt (51858503724)**, bildene fra Android 9 sett.
Koordinatoren har lest endringene og sett bildene 25. des., ingen feil funnet. 352 kjernetester, lint 0 feil, alle tre apper bygger.

| PLAN | Hva | Commit |
|---|---|---|
| 2.32, 2.33 | Fast størrelse på pekeren, tre størrelser på ikonene | 55bfbdd |
| 2.34 | Fire morgenkurver, par på samme rad | 522d2a6 |
| 2.35 | Meldinger åpner lettere, ting vokser færre ganger | c1a1788 |
| 2.36 | Nye navn på 59 valg | 4d0c38d |
| 2.32 | Small er helt fylt, uten hvitt punkt | abf683f |

1. ☑ Eieren har sett bildene. Pekeren er grei, og Small er rettet slik han ønsket.
2. ☑ Full simulering grønn. Testversjon: `bilokt-resultat/CarLink-beta-ferdig.apk` (3.11.0-beta-ferdig, bygg 375, sha256 1a043cdc2620…, 352 tester, lint 0).
3. ◐ **Eieren 26. des.: de nye menyene (2.37, `bil-menyer` 91b4dfb) skal være med i den vi tester.** Alt grønt (51868560835), bildene sett. **Brukes i bilen: `CarLink-beta-menyer.apk`** (3.11.0-beta-menyer, bygg 375, sha256 08ceb6548400…, 368 tester, lint 0). Reserve uten menyene: `CarLink-beta-ferdig.apk`. Åpent: første åpning av Pointer er tregere i simuleringen (2.37 b); les «drawn in» i bilen, første og andre gang. Lokalt hos `showroom-1-meny`: 6f6755f (samtalen i simuleringen), ikke pushet, ikke i testversjonen.
   Bil-økt 3 når eieren sier «i bilen»: N1–N7, F1–F6 i `tools/bilokt/OKT-3.11.0.md` (ca. 20 min), så kjøretur med logg (R10).
4. ☐ Eierens ja → VERSION 3.11.0, flett (`bil-menyer` hvis menyene er godkjent) til `main`, gi ut. Si først hva som ikke er prøvd i bil: samtalevinduet, meldingskortet og Legg på i en ekte samtale.

## Venter på eieren
- Bil-økt 3 når det passer («i bilen»).

## Etter 3.11.0
**Eieren 27. des. (natt): «kan vi ta med i Deretter: musikksiden med Maps, spillelister og tom kø, minne og animasjoner, fartsskiltet» – flyttet fram. Rekkefølge:**
- **3.12.0:** svart inn i R (2.51), Legg på-knappen (2.45), magneten «lys, ikke dra» (1.17), spillelister og tom kø, minne (2.6, 3.3) og animasjoner (2.7, 2.50), småfeil (2.28), oppsummering per tur (2.15).
- **3.13.0:** musikksiden med Maps (2.26) for seg selv.
- **Fartsskiltet (2.12)** venter på 2–3 steder fra eieren med klokkeslett og riktig grense; tas i den første av de to når de er kommet.

Legg på-knappen: valg for to trykk og hold (2.45).
Først: korte ned CLAUDE.md (PLAN 4.8, eieren sa ja; vis hva som slås sammen før noe endres).
Magneten «lys, ikke dra» (1.17, eieren sa ja; `smart-magnet` får START når 3.11.0 er ute), musikksiden med kart (2.26, tegning låst) og
oppsummering per tur (2.15). Deretter spillelister og tom kø, minne, animasjoner, bilsignaler, fartsskilt, paringskode, nøkkelrotasjon trinn 2, småfeil (2.28), FINAL (3.1).

## Må ikke glemmes
- Magneten er skjult i 3.11.0. Den nye flytter aldri prikken, og gjelder bare CarLinks hjemmeskjerm og menyer.
- Systemloggen i «Noe er feil» er ikke med; den lages sammen med 2.14.
- Åtte lint-feil i `core` alene (like på `main`) skal vurderes (1.17).
- Flettes aldri: grener som slutter på `-lab*`, `-maling`, `-maaling`, `-rod`, `-bilder`. Slettes bare etter eierens ja.

# Bil-økt 2 for 3.14.0: musikksiden med kartet, bilstart, kalenderen (kjørt 27. des. 17:03–17:26)

Bygg: `3.14.0-beta-samlet` = `bil-3140` 1c24efa (`bil-musikk-kart` 25b4b82 + `bil-kalender-rull` 6e74165), 518 tester, lint 0. APK `bilokt-resultat/CarLink-beta-samlet.apk` (20c5db71…, 434). Eieren bruker bare musa; én eller to ting om gangen.
Opplegg, krav og loggsvar: `bilokt-resultat/musikkart/` (`SJEKKLISTE.md` F1–M10, `bil-maal.sh`, `kart-tall.sh`, `logg-svar.sh`).

1. Fra PC-en: innstillinger og logg tas vare på, F1 (minne), **F2: film R fra hjemskjermen med 3.13.0** (lilla glimt uten kartet?).
2. Installer, sjekk versjon og ny linje «mouse service connected». Ingen tvangsstopp rett etter.
3. M1–M3 siden og de fire visningene · M4 trykk og Meny · M5 sted fra telefonen · M6 rute · M7 R tre ganger (første filmes) · M8 flyt.
4. M9 bil av og på: kart, A, B, så musikk og YouTube Music · M9c med rute · M9d sted rett etter bil av.
5. Kalenderen: 10 rulletrykk = 10 måneder, raskt og rolig · hold og slipp · 5 trykk på dager.
6. Tastaturet (2.60), bare for å finne feilen: musa i et tekstfelt i to–tre apper, systemloggen tas opp. Kommer tastaturet? Kommer bokstavene inn?
7. M10 og `logg-svar.sh`. Feiler noe som gjelder start, musikk, mus eller kamera: utgitte 3.13.0 legges tilbake.

## Resultat
**Kalenderen er godkjent. Kartsiden må ha en runde til.** Rådata: `bilokt-resultat/okt11-3140-20261227/`.

| Hva | Resultat |
|---|---|
| De fire visningene | ✓ eieren; første bilde 1,1–1,3 s |
| Trykk i kartet | ✗ Enter fra bilen når Maps og trykker på det Maps har markert; sperren i CarLink-tastaturet slår aldri til |
| Statuslinja | ✗ kommer over siden når Maps har fokus: fullskjermflagget mangler |
| Sted/rute fra telefonen | ✗ delingslenken går via Google Play-tjenester og åpner vanlig Maps, uten rute |
| R med kartsiden | ✓ siden tilbake på 448–472 ms, 2 av 2. ✗ lilla glimt ca. 0,1 s inn i R; ikke der uten kartet (filmet). Kameraet 582 og 656 ms |
| Bil av og på | ✓ samme side kom av seg selv. ✗ vanlig Maps først, i 5,6 s: skjermens SpdService starter den (bevist i logcat) |
| Kalenderen | ✓ eieren: «ja allt virket», 23 skift. Nytt ønske: måneden skal gli sideveis |
| Minne etterpå | 121 MB mot 119 før |

Ikke prøvd: rute i feltet, flyt (M8), M9 med de andre visningene, YouTube Music foran ved start, tastaturet (2.60).
17:25: utgitte 3.13.0 lagt tilbake på skjermen, musa koblet til.

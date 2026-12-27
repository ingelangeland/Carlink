# Bil-økt 3 for 3.14.0: seks rettelser på kartsiden, månedene glir (kjørt 27. des. 18:08–18:25)

Bygg: `3.14.0-beta-samlet2` = `bil-3140` 4099346 (`bil-musikk-kart` 8d3f290 + `bil-kalender-rull` da20087). 537 tester, lint 0 feil. APK `bilokt-resultat/CarLink-beta-samlet2.apk` (417c596d…, 434).
Verktøy og krav: `bilokt-resultat/musikkart/`. Eieren bruker bare musa; én eller to ting om gangen. Hent CarLink fram med HJEM-tasten, aldri `am start -n`. Koble adb til på nytt etter hver bilstart; alle adb-kommandoer med tidsgrense.

**Fra PC-en først (eieren trenger ikke gjøre noe):**
1. Logg og innstillinger tas vare på, mål `for`. Installer, sjekk versjon og ny linje «mouse service connected». Ingen tvangsstopp. Systemloggen tas opp.
2. Eieren åpner kartsiden (coveret). Kjør `tast-prove.sh` (25 s). **Svarer den «virker ikke»: ingen trykkprøve i kartet**, finn årsaken i loggen.
3. Skjermbilde: ingen statuslinje over siden.

**Eieren:**
| Nr. | Gjør | Godt nok |
|---|---|---|
| 1 | Trykker på et sted i kartet, lukker det med krysset, 5 ganger; så Meny | Hvert trykk treffer det pekeren står på |
| 2 | Deler et sted og en rute fra telefonen, med kartsiden framme og så fra hjemskjermen | Kommer i kartet, ruten er med, aldri vanlig Maps |
| 3 | R i 5 s, så P, tre ganger; den første filmes | Ikke noe lilla, siden tilbake |
| 4 | Bil av ett minutt og på, tre ganger: bare kart, kart + musikk, bare musikk | Samme side (den siste: hjemskjermen), aldri vanlig Maps |
| 5 | Drar kartet i 15 s | Kjennes jevnt; mål `felt1` |
| 6 | Kalenderen: rulleknapp, hold, piler, Today, trykk på en dag | Glir jevnt og riktig vei, riktig dag |

**Kameraet:** mål når kameravinduet er framme etter at det svarte ble bedt om, med og uten kartsiden, tre ganger hver. Før rettelsen: 867 og 660 ms med, 533 ms uten (én måling). «gone» i loggen viser ikke dette (686 ms også uten kart), så «kameraet kom senere» fra `logg-svar.sh` må sjekkes mot systemloggen. Er det senere med kartsiden: ikke godkjent.
**Etterpå:** Hjem, vent 10 s, mål `etter`, `logg-svar.sh`. Feiler start, musikk, mus eller kamera: utgitte 3.13.0 legges tilbake.
Ventet: tastaturet kommer ikke i Maps' eget søkefelt.

## Resultat
**Kalenderen med glidende måneder er godkjent. Trykk, statuslinje og steder på kartsiden virker. Bilstarten må rettes.** Rådata: `bilokt-resultat/okt12-3140-20261227/`.

| Hva | Resultat |
|---|---|
| Trykk og Meny i kartet | ✓ eieren; 26 av 26 taster stoppet, Meny slapp gjennom |
| Statuslinja | ✓ borte (skjermbilde) |
| Sted og rute fra telefonen | ✓ på kartsiden, ruten med. ✗ 2 av 5 lenker ble ikke forstått («DEAD» 18:11:58 og 18:13:11) |
| R, tre ganger | ✓ siden tilbake på 375–399 ms. ✗ «ørlite» lilla glimt, ett bilde i filmen. Selve kartet er svart ca. 0,4 s etterpå |
| Bil av og på, én gang | ✗ vanlig Maps ble stående, musikk og telefonkobling startet ikke. CarLink ga opp fordi appen foran var ukjent akkurat da |
| Hjem mens kartsiden åpnes | ✗ (fra PC-en) vanlig Maps kom 12 s senere |
| Kalenderen | ✓ eieren: «Ja, fint» |
| Minne | 106 → 140 MB (kravet: høyst 40 mer) |

Ikke prøvd: del fra hjemskjermen, flere bilstarter, flyt i kartet, kameraet uten kartsiden til sammenligning.
18:25: utgitte 3.13.0 lagt tilbake på skjermen, musa koblet til.

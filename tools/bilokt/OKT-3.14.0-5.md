# Bil-økt 5 for 3.14.0: runde hjørner, kartsiden i full størrelse, ferske delingslenker (kjørt 27. des. 23:33–23:53)

Bygg: `3.14.0-beta-samlet4` = `bil-3140` cc1093e (samlet3 + lenkene 395589a + hjørnene 00db28c + full størrelse cc1093e). 563 tester, lint 0 feil. APK `bilokt-resultat/CarLink-beta-samlet4.apk` (500a0cb8…, 434).
Godkjent før og ikke endret siden: bilstart, kalenderen, trykk og taster i kartet, Hjem mens kartet åpnes. De prøves ikke på nytt for seg.
Eieren bruker bare musa. Hent CarLink fram med HJEM-tasten. PC-en kan bytte Wi-Fi når bilen slås av: sjekk IPv4 (10.45.x) før adb.

**Fra PC-en først, før noe installeres:** loggen fra natta og morgenens bilstart med `samlet3` (kom CarLinks side, ble vanlig Maps stoppet, `asking for CarLink's screen`?). Innstillingene tas vare på, mål `for`. Installer, versjon og ny linje «mouse service connected».

| Nr. | Hva | Godt nok |
|---|---|---|
| 1 | Hjemskjermen: eieren ser på hjørnene, også med bilbilde som bakgrunn hvis det brukes | Runde hjørner, ingen kant, ingenting flyttet eller kuttet |
| 2 | Kartsiden: «Music» og «Map» gjennom alle fire visninger, skjermbilde av hver fra PC-en | Kartet fyller helt ut, stripen er der, ingenting fra Google Maps (søkefelt, «Google», målestokk, knapper) under et hjørne. Loggen: feltet 1920×720, 1256×720, 952×720, dpi 276 |
| 3 | Trykk i Google Maps helt ute ved kantene, i bare kart og kart stort | Treffer det musa står på |
| 4 | R og P én gang fra kartsiden, én gang fra hjemskjermen | Siden tilbake i samme størrelse, kameraet som før (ca. 400 og 310 ms) |
| 5 | Bil av ett minutt og på, én gang fra kartsiden | Startbildet og hjemskjermen/kartsiden med samme hjørner, ingen hopp |
| 6 | Del åtte steder og ruter fra telefonen, delt med en gang | 8 av 8. Loggen: antall forsøk og tid ved 404. Tar det over 3 s: «Getting the place from the phone…» |

**Etterpå:** Hjem, vent 10 s, mål `etter` (feltet er ca. 1 MB større). Feiler start, musikk, mus eller kamera: utgitte 3.13.0 legges tilbake.
Feiler bare kartsiden i full størrelse: ta ut cc1093e, resten kan gå videre.
Går alt bra: `bil-3140` pushes én gang, full simulering, eierens ja, utgivelse.

Kjent og ikke rettet: lista i Favorites slutter 16 punkter over kanten, så en rad kan se avkuttet ut (på lista over små utseendefeil).

## Resultat
**To feil funnet, resten virker.** Rådata: `bilokt-resultat/okt14-3140-20261227/`. Først `samlet4`, fra 23:43 `samlet5` (= `bil-3140` 4d272bf, 564 tester, 1202357f…).

| Hva | Resultat |
|---|---|
| Bilstart med `samlet3` etter to timer (23:32) | ✓ vanlig Maps stoppet, hjemskjermen først, musikken etter ca. 22 s |
| Hjørner på hjemskjermen | ✓ skjermbilde og eieren. Bilbilde bak ikke prøvd |
| Kartsiden i alle visninger | ✗ → ✓ Eieren: «maps har ikke avrundede hjørner på høgre side i full skjerm». Åpnet i 952 bredde ble alt kuttet ved 1904 (Android 9 lager lagene med det dobbelte av skjermens første mål). Rettet i 4d272bf, prøvd på nytt i `samlet5`: fyller til kanten. Koster 25–56 ms ved åpning |
| Trykk ved kantene | ✓ «Ja, de treffer» |
| R og P | ✗ én av åtte: R igjen 3 s etter P, mens bilen ennå var i revers (23:39:21): CarLink fikk aldri hendelsen om kameravinduet, og Lexus-menyene synte 1,6 s etter P. De sju andre riktige (300–350 ms tilbake). Rettes i `bil-rask-revers` |
| Delte steder og ruter | ✓ 9 av 9. Seks fikk 404 først og virket ved forsøk 2–3, senest etter 5,1 s |
| Bil av og på fra kartsiden | ✓ siden og musikken av seg selv. Men ruten som lå klar, var borte: bilskjermen lukker alle apper ved bil av |
| Minne | 127 MB før, 103 MB etter |

**Neste økt:** `samlet6` med ryggerettelsen: R–P–R på ca. 1 s, 10–15 ganger fra kartsiden, og vanlige R fra hjemskjermen, kartsiden og en annen app.

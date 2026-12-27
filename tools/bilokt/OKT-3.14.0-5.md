# Bil-økt 5 for 3.14.0: runde hjørner, kartsiden i full størrelse, ferske delingslenker (ikke kjørt)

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
(fylles ut)

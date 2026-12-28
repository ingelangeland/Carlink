# Bil-økt 6 for 3.14.0: `3.14.0-beta-samlet7`

Bygg: `bil-3140` daebb96, `bilokt-resultat/CarLink-beta-samlet7.apk` (f4b7f04c…, 576 tester 0 feil, lint 0 feil, versionCode 434). På skjermen fra før: `samlet5`. Veien tilbake: `CarLink-3.13.0-publisert.apk` med `install -r -d`.
Bare det som er endret siden `samlet5`, prøves: rygging (2.65), svingpila (2.67) og størrelsesknappene (2.68).

## Før (fra PC-en)
1. PC på hotspoten, koble til, lagre loggen, mål minne `for`.
2. Installer `samlet7`. Ikke force-stop. Vent på ny linje «mouse service connected».

## Med eieren, én eller to ting om gangen
| # | Gjør | Skal skje | Loggen |
|---|---|---|---|
| 1 | Kartsiden. Musa på **Music**, trykk til bare musikk. Musa på **Map**, trykk til bare kart | Knappene står stille; ingen av Googles knapper er dekket | `map: view:` ett steg per trykk |
| 2 | Fra kart stort: trykk raskt 3–4 ganger på **Map** | Stopper i bare kart, ingenting skjer i Google Maps | ingen ny `view:` etter MAP |
| 3 | Åpne **Songs** og **Favorites** i kart stort, og gå tilbake | Listene slutter over knappene | |
| 4 | Send en rute, vis den før Start, og start den. Dra litt i kartet under navigasjon | Skjermbilde av begge: ligger noen av Googles knapper under Music? | |
| 5 | Hjem mens ruten går | Pila midt i ruta uten avstand, til venstre med avstand | `nav: arrow shown` |
| 6 | Kartsiden framme, foten på bremsen: R i 3 s, P, R igjen innen ca. 1 s, 3 s, P. 10–15 ganger | Aldri Lexus-menyer; tilbake med en gang | bare turer med `the camera's window was never reported` beviser rettelsen |
| 7 | Vanlig R og P: 3 fra hjemskjermen, 3 fra kartsiden, 3 fra en annen app | Tilbake til det som sto der | ingen spørring når hendelsen kom |
| 8 | Til slutt, bare hvis eieren sier ja til at **køen i YouTube Music blir erstattet** (ca. 8 min): `bash bilokt-resultat/musikkart/koe-maal.sh 10.45.254.252:7575 15` (lest 28. des.: bare leser, aldri titler). a) lang liste, Neste 8 ganger · b) `merk`, kort liste (5–10 sanger) fra Favorites, Neste til 5 forbi slutten · c) `merk`, en annen liste | ingenting merkes | `koe-maal.sh svar`: navnet (2.69) kan bygges bare hvis radio etter lista skiller seg fra vanlig rulling |

## Etter
Hjem, vent 10 s, mål `etter` (høyst +40 MB), `mWakefulness` er vanlig, 0 krasj. Lagre loggen.
Godtatt: 1–3, 5 og 7 uten feil, og 6 uten Lexus-menyer. Kommer ikke linjen i 6, er rettelsen «sannsynlig», ikke bevist.
Dekker Music en av Googles knapper i 4: stopp og spør eieren før noe endres.

## Resultat
**Kjørt 28. des. 00:58–01:22 med `samlet7`. Alt som skulle prøves, er i orden.** Rådata: `bilokt-resultat/okt15-3140-20261228/`.

| Hva | Resultat |
|---|---|
| Størrelsesknappene | ✓ «Ja, alt virker». Ett steg per trykk i loggen |
| Dekker Music noe av Google Maps? | ✓ nei: rute framme, under navigasjon, og med «Re-center» framme. «Report» blir bredere og ligger 16 punkter unna |
| Svingpila | ✓ «allt fint». Uten avstand er bare eierens ord; på skjermbildet kl. 01:06 sto «0 m», og pila til venstre |
| R og P | ✓ 14 av 14 riktige, tilbake på 0,32–0,37 s. Én gikk rett tilbake til R (01:13:54). Linjen «never reported» kom ikke: rettelsen er **sannsynlig**, bevist bare på PC |
| Kartet roterer etter R (eier) | Google Maps settes på vent mens kameraet vises, og retter seg inn når det kommer tilbake. Bilen sto stille. Ikke prøvd under kjøring (2.70) |
| Lyden når Maps snakker (eier) | `setprop spd.filter.navi.audio.focus.message true`: YouTube Music får ikke lenger dempe-beskjeden, bare skjermen demper. «1» og app-navn virker ikke. «Bedre, den er god». Rygging i orden; samtalen 01:15:12–22 bruker ikke skjermens lydfokus i det hele tatt |
| Rutestart hakker (eier) | Google Maps klargjort på nytt med eierens ja (`cmd package compile -m speed-profile -f`, 64 s). Før (4 starter): 45–61 % sene bilder, 90 % innen 73–133 ms. Etter (3): 44–55 %, 53–65 ms. Eieren: «Hakker like mye». I fem sekunder bruker Maps ca. 2,5 av 8 kjerner, CarLink 0,03. Maps selv er tung; om kartfeltet gjør det verre enn vanlig Maps, er ikke målt (2.71) |
| Minne | 108 MB før, 120 MB etter. 0 krasj |
| Køen i YouTube Music (2.69) | ikke målt |

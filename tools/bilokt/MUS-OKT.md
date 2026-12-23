# Bil-økt: bli ferdig med alt som har med musa å gjøre

Bestemt av eieren 21. desember 2026: neste økt i bilen (om noen dager) skal gjøre musa ferdig. Etter økta: en ørliten ekstra
demping av «Fast response». Så går vi videre til neste steg i planen (nederst). Verktøy og regler som før: `SJEKKLISTE.md`
(tilkobling, opptak, ingen omstart uten ja, ingen `dumpsys` mot spd). Testversjoner bygges med byggnummeret til den versjonen
som er på skjermen, så de kan legges inn og tas ut igjen på sekunder.

## NESTE ØKT – bruk denne (laget 23. desember 2026)

**Testversjon:** `CarLink-beta-mouse2.apk` = `3.9.1-beta-mouse2` (gren `bil-mus2`): 3.9.0 + ferske fartsgrenser (`bil-veg`) + to rettelser i musa.
**Veien tilbake:** `CarLink-beta-tilbake.apk` = `3.9.0-beta-tilbake`, samme kode som 3.9.0. Begge har byggnummer 327 som 3.9.0. Er det lagt ut noe nyere
før økta: bygg begge på nytt. `CarLink-bilskjerm.apk` er 3.5.1 – ikke bruk den.

**23. des.:** `CarLink-beta-mouse3.apk` (= `mouse2` + læringen teller ikke trykk uten kjente knapper) og `CarLink-beta-mouseonly2.apk` (uten `bil-veg`) brukes i stedet for `mouse2` og
`mouseonly` hvis simuleringene av 1210cd1 er grønne før økta. Ikke bytt underveis.

Før start: PC-en på telefonens hotspot, bilen i P. Omtrent 55 min. Ett steg om gangen, eieren sier «ok».

| # | Hva | Eieren gjør | Claude leser | Ferdig når |
|---|---|---|---|---|
| 1 | **Kaldstart** med 3.9.0 (1.1), bilen har stått over natta | Slår på, bruker musa med en gang | «first live car signal», «car signal delay». Start **før** PC-en er med, loggen hentes etterpå | Virker innen ~5 s |
| 2 | **Opptak av en start** (1.2) | Tenning av, vent til skjermen er av, tenning på | Skjermens Wi-Fi er av ved start, så opptaket kan ikke gå fra PC-en: ta det ut av skjermens egen logg straks PC-en er tilkoblet igjen (`logcat -d -b main -v epoch,usec -s XCarBusLexusCar:D`) | Start-signalene er med; blir avspillingstest |
| 2b | **Mål 3.9.0 før `mouse2` legges inn**, og det samme på `mouse2` | Samme runde i 3 min begge ganger, musikken på pause, så hendene vekk i 30 s | Forsinkelse (snitt, største, sene per 1000 signaler), første signal, minne (median av 3), «caught», rykk. Etter første omstart: virker musa? Oppstarten (`maal-oppstart.sh`, a b b a) tas **til slutt**; prøv den med én måling først | Ingen tall dårligere. Er noe dårligere: `CarLink-beta-mouseonly.apk` (uten `bil-veg`) viser hvilken del det er |
| 3 | **Legge inn `mouse2`** | Bruker musa 2–3 min | «caught WARN», forsinkelse | Som før |
| 4 | **To raske Meny-trykk** (1.8) | I CarLinks innstillinger, i YouTube Music og i All apps, 5 ganger hver. Så ett og to rolige trykk på hjemmeskjermen, og hold | Begge er «→ Back» utenfor hjemmeskjermen | Likt hver gang; hjemmeskjermen som før |
| 5 | **Ut av YouTube Music med Meny rett etter rulling** (1.9) | Rull med knappene, trykk Meny innen 2 s, 5 ganger | «you left with Back … – staying in CarLink», ingen «→ back to …» | Blir i CarLink |
| 5b | **Fremprovosert hopp**, 3 ganger (viser sikkerhetsnettet, ikke bilens egen årsak) | I YouTube Music: ett trykk på en rulleknapp | CarLink åpnes fra PC-en innen 3 s; «came to front N ms after an arrow» og tilbake til YouTube Music. Bruk `grep -m1 … < <(adb logcat …)`, ikke et rør: røret venter på neste logglinje (målt 6,2 s mot 0,1 s) | 3 av 3, ellers «ikke testet» |
| 6 | **Rulleknappene** (1.9) | Ruller 30–40 ganger i YouTube Music, også raskt | «let the car's own system through», «car system shown … recent arrow=true», «came to front» uten Hjem/Tilbake | Ingen hopp |
| 7 | ~~Bom øverst til venstre (1.10)~~ | – | – | Droppet av eieren 23. des. |
| 8 | **Samtale og revers** (1.7) | En samtale med svar/legg på fra rattet, og revers | Samtalevindu, ryggekamera, musa etterpå | Som før |
| 9 | **Følelsen** (1.11) | Fast response av og på, dra, holde-rulling | Bom med og uten | Eierens ord |

Tas ikke i denne økta: sammenslåing av hjelpeprogrammene og felles lesing (1.5, 1.6) – det er neste punkt, minnebruken.
Etter økta: ørliten ekstra demping av Fast response (1.12).

---
# Tidligere plan (21.–22. desember, historikk)

## Forberedt før økta (på testgrener, ikke lagt ut)

| # | Hva | Gren | Status |
|---|---|---|---|
| F1 | Lesingen av bilsignalene som egen del (`CarBusReader`, R2e), avspillingen går nå gjennom den. `CarLink-beta-mouse.apk` | `bil-mus` | grønn på GitHub |
| S-A | Oppstart, bare måling: hva hver del av hjemmeskjermen koster og hvor jevne de første 5 s er. Ligger nå i 3.4.0: `CarLink-bilskjerm.apk` er A | `main` | grønn, lagt ut |
| S-B | Som S-A, og rutenettet i «All apps» bygges 3 s etter start, én rad om gangen (med en gang hvis du åpner det). `CarLink-beta-start.apk` | `bil-oppstart2` | grønn på GitHub (før 3.4.0 ble flettet inn) |

Alle testversjonene (`beta-mouse`, `beta-start`, `beta-wifi`, `beta-music`) er 3.4.0 + én endring, optimaliserte bygg (release) med byggnummer 302, som 3.4.0.
**Skjermen må derfor ha 3.4.0 først.** Navnet på skjermen (Settings → Updates → «Installed version») sier hva som er inne: `3.4.0-beta-music` osv., vanlig versjon uten «beta». `CarLink-bilskjerm.apk` = offisiell 3.4.0 (veien tilbake). Bruk ikke de gamle `start-a`/`test*`. **Sammenlign aldri et debug-bygg med et release-bygg** – debug er tregere i seg selv. Har skjermen en nyere versjon enn 302:
bygg på nytt med det nummeret (`GITHUB_RUN_NUMBER=… gradle :launcher:assembleRelease`).

## I bilen – i denne rekkefølgen

**Rekkefølgen, bestemt av eieren 22. des.** (nettjenesten som står fast, forstyrrer de andre målingene, så den tas før musa og oppstarten):
| Trinn | Hva | Merk |
|---|---|---|
| 1 | **Kald start med 3.4.0**, ingenting rørt: musa, hotspoten, Wi-Fi og musikken i samme start (mus-punkt 1, W1b/W2, N0) | Musikk på da bilen ble slått av sist. **Hent systemloggen straks PC-en er tilkoblet** – den dekker bare de siste minuttene |
| 2 | **Ryddesjekken** (R1), bare lesing | Før noe endres |
| 3 | **Musikken** (N0–N3) | Høyst ~20 min, så videre til musa |
| 4 | **Musa**, resten av lista | Skal bli ferdig i denne økta |
| 5 | **Wi-Fi** (W1–W3) | Hver start med hotspot teller også fra trinn 3 |
| 6 | **Oppstarten** (S1–S3) | Kan utsettes |

Dårlig tid: trinn 1–4, resten venter.

### Hva kan ryddes på skjermen? (eier 22. des.) – ~5 min, bare lesing
| # | Hva | Hvordan | Ferdig når |
|---|---|---|---|
| R1 | Sjekken, **før N1** (så databruk-historikken ses slik den er) | `sh tools/bilokt/rydde-sjekk.sh <adresse:7575>`, lagres i `bilokt-resultat\`. Leser bare | Vi vet hvor stor databruk-historikken er, hva som ligger av feilrapporter og hva som starter samtidig med CarLink |
| R2 | Kort liste til eieren: hva, gevinst, kan det angres | Ingenting slettes eller skrus av før eieren har sagt ja til akkurat den linja. Kopi til PC-en først. Aldri: systemdelen, `com.spd.*` | Eieren har svart på hver linje |

### Musikken i gang uten å vente på Androids nettjeneste (logg 22. des., 2.1d) – ~10 min
Skjermens nettjeneste står fast etter tilkobling mens den lagrer databruk-advarsler; «internett klart» kom 30 s etter at nettet virket.
Hver måling = tenning av, vent til skjermen er av, tenning på. Musikken må spille når bilen slås av. Mål **én** ting om gangen:
| # | Hva | Hvordan | Ferdig når |
|---|---|---|---|
| N0 | Som i dag (3.4.0) | 2 starter. `sh tools/bilokt/nett-advarsler.sh <adresse:7575> status` rett etterpå | Tid fra «Wi-Fi i bruk» til «Android godkjente», og når musikken spilte |
| N1 | Innstillingen: `… nett-advarsler.sh <adresse> av` på 3.4.0 | 2 starter. Selve advarslene kan fortsatt stå i loggen; det er **tiden** som teller | Kortere tid? Hvis ikke: `… paa` igjen |
| N2 | Testversjon `CarLink-beta-music.apk` (grenen `bil-nett`), innstillingen `paa` | 2 starter. Les «internet works after … s (CarLink's own check)» og når det spiller. Riktig sang/kø? | Musikken spiller før «internet ready», og køen er den samme |
| N3 | Begge sammen, hvis hver av dem hjalp | 2 starter | Best av alle, ingenting dårligere |

Trykk også pause rett etter at musikken har startet av seg selv: den skal **ikke** starte igjen.

### Musa
| # | Hva | Hvordan | Ferdig når |
|---|---|---|---|
| 1 | **Kald start** (bilen har stått av lenge) | Logg rett etter start: «first live car signal … s», «car signal delay …» (3.3.3), om «RaiseGeneralHandle» er borte fra «busiest tags» (3.3.2) | Musa virker innen ~5 s etter at CarLink er på skjermen |
| 2 | **Opptak av en kald start** | `opptak.sh` fra før tenningen slås på; brukes til en ny avspillingstest av starten | Opptaket har start-signalene |
| 3 | **Testversjon F1** (lesingen som egen del) | Legg inn, slå bilen av/på 2–3 ganger, bruk musa | Samme som 1, ingen «caught WARN», ingen forsinkelse som ikke var der før |
| 4 | **Batterilesingen** (`-T 1500` akkurat ved start) | Mål «first live car signal» med og uten at den venter til musa er i gang | Raskere start uten at batteritallet kommer senere enn ~20 s |
| 5 | **Én felles lesing av bilsignalene** for musa og startvakten (startvakten får pil/Hjem fra CarLink i stedet for å lese loggen selv) | Mål hvor fort startvakten får pilknappene; prøv rulleknappene mange ganger | Ingen «start guard let the car's own system through» etter en pil |
| 6 | **Hjelpeprogrammene slått sammen** (StartGuard + LightKeeper, ~160 MB) og ren avslutning (krasjen «guard-buttons» 15. des.) | Minne før/etter, lys og ryggekamera, Hjem, rulleknapper | Mindre minne, alt virker som før |
| 7 | **Resten av musa ut av den store fila**: bevegelse/magnet/trykk/dra (R2b-rest) og dører/revers/samtale (R2d-rest) | Avspillingen (35 reaksjoner + pekeren) + revers og samtale i bilen | Alt likt, revers og samtalevindu som før |
| 8 | **Følelsen**: Fast response, dra (starter etter 36/60 punkter), holde-rulling, Meny-ventetid 0,45 s | Eieren prøver, sier hva som føles feil | Eieren fornøyd |
| 9 | **Hopp til bilens system** etter rulleknapper | Les «let through»-linjene fra 3.3.3 mens eieren ruller | Årsak funnet, eller ingen hopp |
| 10 | **Bom**: «no buttons known» i YouTube Music (magneten ser ikke knappene der) | Museopptak i YT Music | Forklart / rettet |
| 11 | **Kappløp med to raske Meny-trykk** utenfor hjemmeskjermen: det andre kan åpne app-veksleren i stedet for «Tilbake» (avspillingen 21. des.) | To raske Meny-trykk i CarLinks innstillinger og i en app | Begge trykk gjør det samme hver gang |

### Wi-Fi: koble fortere til hotspoten (eier 21. des.) – ~10 min
Kjent fra loggene (uke 51): telefonens hotspot er klar **7,5–8,5 s etter bilens Bluetooth** (nesten likt hver gang). Fra hotspoten er
klar til tilkoblet: vanligvis 2–3 s, verst 6–7 s; selve påkoblingen er 1 s når alt går bra. Tap: søk bare hvert 2.–3. s, og avvist
første forsøk når hotspoten nettopp er startet (20. des. 17:28:01, kostet 1,2 s).
| # | Hva | Hvordan | Ferdig når |
|---|---|---|---|
| W1 | Hotspoten slås på av en rutine i **Modes and Routines** (eier 21. des.). Hvor ligger de 8 s? | Se på rutinen sammen med eieren: betingelsen (hvilken Bluetooth-tilkobling), rekkefølgen på handlingene, ventetid mellom dem, Wi-Fi av/på før hotspoten. **Skjermbilde sett 22. des.:** If = Bluetooth «LEXUS» tilkoblet; Then = 1) Mobile Hotspot på, 2) Wi-Fi av; ved slutt går begge tilbake. Ingen ventetid, hotspoten er alt først. Prøv derfor: a) som nå, b) uten «Wi-Fi off» (slås Wi-Fi av midt i påslaget?), c) hotspoten slått på for hånd (hvor lang tid tar selve påslaget?) – 3 ganger hver, og sett rutinen tilbake etterpå. Eier 22. des.: for hånd kommer hotspoten «mer eller mindre umiddelbart» → trolig er rutinen treg. Se da i «If»-lista på telefonen etter en betingelse som kan starte tidligere, helst et varsel fra en app (CarLink vet om bilen med en gang). CarLink kan trolig ikke slå på hotspoten selv: Androids funksjon (API 36, `TetheringManager`) krever en rettighet vanlige apper ikke får – dokumentasjonen var ikke entydig, ikke prøvd. Undersøk om rutinen kan starte på noe som skjer tidligere enn at Bluetooth er helt tilkoblet (ikke bekreftet at det finnes). Se «hotspot switching on» i telefonens logg: venter den før den slår på, eller tar selve påslaget tid? | Vi vet hvor de 8 s ligger, og om innstillingen kan endres |
| W1b | **Rutine på varsel** (3.4.0, eierens skjermbilde 22. des.: «Notification received» med ord finnes) | Telefonappen: Setup → «Hotspot faster (Samsung)» på. To rutiner: ordet «CarLink hotspot on» → hotspot på, Wi-Fi av; «CarLink hotspot off» → hotspot av, Wi-Fi på. Den gamle Bluetooth-rutinen slås av (ikke slettes). **Prøvd hjemme 22. des.: «Try: hotspot on» slår på hotspoten «med en gang»** (stille varsel virker), og eieren melder at det fungerer etter spørsmål om «off». Så 5 ganger med bilen | Telefonens logg: «asked the phone's routine» → «hotspot ready» klart under 8 s, og hotspoten går av når bilen er borte – hver gang. Ellers: gammel rutine på igjen, valget av |
| W2 | Måle dagens måte | Hotspot og bilens Wi-Fi av og på 5 ganger; les «wifi: connected … s after the hotspot was on» og «how it went» | Median og verste |
| W3 | Testversjon `CarLink-beta-wifi.apk` (grenen `bil-wifi2`: tre korte søk på rad, stopper i det hotspoten er sett) | Som W2, 5 ganger, annenhver gang med W2 | Går videre bare hvis medianen er bedre og ingen forsøk er dårligere |

### Oppstarten – kort punkt helt til slutt (~6 min)
| # | Hva | Hvordan | Ferdig når |
|---|---|---|---|
| S1 | Måle før og etter | `sh tools/bilokt/maal-oppstart.sh 3 …bilskjerm.apk …beta-start.apk …beta-start.apk …bilskjerm.apk` (a b b a = rettferdig; CarLink startes på nytt 12 ganger, ~15 s hver). Eieren rører ikke skjermen | Median for begge: første bilde, trege bilder, verste, tapt tid |
| S2 | Avgjøre | B går videre bare hvis den er bedre og ingenting er dårligere. «parts»-linja viser hva som er tyngst av resten | Tall skrevet i HANDOVER |
| S3 | «All apps» åpnet innen 3 s etter start, og senere | Eieren åpner med to Meny-trykk | Alle appene vises med en gang begge ganger |

**Etter økta:** ørliten ekstra demping av Fast response (forutsigelsen 55 % → ~50 %, testet på opptaket som før).

## Neste steg i planen etter musa

1. **Raskere oppstart** av hjemmeskjermen (det første sekundet: 0,2 + 0,25 s + tunge første bilder) – måles i bilen.
2. **Ferske fartsgrenser** (eier 21. desember 2026): hver gang bilen kjører inn i en rute (~2×2 km), spør CarLink NVDB i bakgrunnen
   om noe er endret i ruta siden den ble hentet, og henter den på nytt bare da (i dag: først etter 30 dager). Den lagrede brukes
   med en gang; uten nett som før. Først: bekrefte at NVDB API v4 kan svare på «endret etter dato X» for et område.
3. **Resten av «feil som forsvinner uten spor»** (R1, ~300 steder) – litt hver runde, bare logging.
4. **Telefon–skjerm-koblingen delt opp** (R5, `LinkService` ~1400 linjer) – med en avspillingstest av meldingene mellom telefon og skjerm først.
5. **Paringskode** for koblingen (R6).
6. Mindre: app-vekslerens minneliste lettere, animasjonene på hjemmeskjermen (tegnetråden ~15–20 % hele tiden).
7. **Senere (eier):** SIM/4G (fysisk sjekk av kortet). Åpent spørsmål: skal nye versjoner vente på simuleringene (+~15 min)?

# CarLink – samlet plan (alt som skal gjøres eller sjekkes)

Eier, 21. desember 2026: «alle disse trinnene må du holde kontroll på, slik at vi ikke misser noe som er verdt å se på – ingen feil».
Dette er **den ene lista**. Claude leser den ved hver økt (CLAUDE.md), oppdaterer status når noe er gjort eller funnet, og legger til
nye punkter her i stedet for å la dem stå bare i en logg. Detaljer og bakgrunn står i HANDOVER.md (logg), REVIEW-3.0.md
(gjennomgangen), TESTING.md (reglene) og `tools/bilokt/MUS-OKT.md` (mus-økta og oppstarten).

**Regler for hvert punkt:** samme oppførsel med mindre eieren har sagt ja til en endring · testgren først, ut bare når alt er grønt ·
tester (enhetstester + avspilling av ekte bilsignaler) · logglinje så virkningen kan ses · én endring per område per runde · måle før og etter.
**Eier, 21. desember 2026:** planen følges så lenge hvert punkt er innenfor reglene under – hvert punkt sjekkes mot dem før det startes. Hver endring skal være beste praksis og **aldri et skritt tilbake** på noen av punktene i lista (ytelse,
stabilitet, robusthet, oppførsel). Måles før og etter; blir et tall dårligere, går ikke endringen ut.
Og hver endring skal ha **en tydelig fordel over det som finnes**, etter beste kjente praksis i app- og programmeringsmiljøet: bedre
ytelse, bedre stabilitet eller bedre robusthet – og ingen feil i koden. Endringer uten en slik fordel gjøres ikke. Fordelen skrives
ned (i HANDOVER) og vises med måling eller test.

Status: ☐ ikke startet · ◐ i gang / forberedt · ☑ ferdig · ⏸ venter på eieren

## 1. Musa – i neste bil-økt (eier: «bli ferdig med alt som har med mus å gjøre»)
| # | Punkt | Status |
|---|---|---|
| 1.1 | Kald start: musa skal virke innen ~5 s (3.3.2 demper loggstøy, 3.3.3 måler forsinkelsen) – les «first live car signal» / «car signal delay». 22. des. 11:16 etter ~10 t: første signal 1,1 s etter at lesingen startet, 0 av 299 forsinket; eieren: «mus fungerte med en gang» | ◐ én god kaldstart, bekreftes på en til |
| 1.2 | Opptak av en kald start → ny avspillingstest for starten | ☐ bil |
| 1.3 | Lesingen av bilsignalene som egen del (`CarBusReader`, R2e) – testversjon `CarLink-beta-mouse.apk` | ◐ grønn på GitHub, prøves i bil |
| 1.4 | Batterilesingen (`-T 1500` ved start) – senere/kortere | ☐ bil |
| 1.5 | Én felles lesing av bilsignalene for musa og startvakten | ☐ bil |
| 1.6 | Slå sammen startvakten + lysholderen (~160 MB), ren avslutning (krasj «guard-buttons» 15. des.) | ☐ bil |
| 1.7 | Resten av musa ut av den store fila: bevegelse/magnet/trykk/dra (R2b-rest), dører/revers/samtale (R2d-rest) – hver del med en skrevet fordel: ny test, en feil som ikke kan spre seg, **eller ryddighet som gjør koden lettere å holde feilfri og å forbedre videre** (eier 21. des.: ryddighet som er en fordel passer med regelen). Alltid samme oppførsel, vist med avspillingen | ☐ |
| 1.8 | Kappløp: to raske Meny-trykk utenfor hjemmeskjermen gir ulikt resultat (funnet i avspillingen 21. des.) | ☐ bil |
| 1.9 | Hopp til bilens system etter rulleknapper – les «start guard let … through» (3.3.3) | ☐ bil |
| 1.10 | Bom i YouTube Music («no buttons known» – magneten ser ikke knappene) | ☐ bil |
| 1.11 | Følelsen: Fast response, dra (36/60 punkter), holde-rulling, Meny-ventetid 0,45 s | ☐ bil |
| 1.12 | **Etter økta:** ørliten ekstra demping av Fast response (55 % → ~50 %), testet på opptaket | ☐ |
| 1.13 | Musa står i `OPTIMIZED.md` som «fully optimised» fra 11. des. – men eieren melder treg start: ta den ut, og inn igjen når 1.1–1.11 er gjort | ⏸ eier |

## 2. Etter musa – i denne rekkefølgen
| # | Punkt | Status |
|---|---|---|
| 2.1 | **Raskere oppstart** av hjemmeskjermen (første sekund: 0,23 + 0,25 s + tunge første bilder). Forberedt 21. des. (eier: «start med forberedelsene», bil-økt 22. des.): måling i loggen, `maal-oppstart.sh`, og første rettelse (rutenettet i «All apps» bygges etter starten). Måles i bilen, S1–S3 i MUS-OKT | ◐ prøves i bil |
| 2.1b | Resten av det første bildet: skjermtråden venter ~180 ms på grafikkbrikken (oppsett 44 ms, ikoner 42 ms, bilder 66 ms) – se på det når S-A har vist delene | ☐ |
| 2.1c | **Wi-Fi fortere på hotspoten** (eier 21. des.): måling fra hotspoten er klar til tilkoblet, og testversjon med tettere søk. Etterpå: la læringen (`WifiLearn`) måle fra hotspoten er klar, ikke totaltiden – den styres av telefonens 8 s, så alle måtene ser like ut (15,3–17,1 s) . 3.4.0: varsel som starter Samsungs hotspot-rutine med en gang (valg, av som standard) – den største delen av ventetiden; virker i bilen (22. des. 00:23 og 00:26): hotspoten klar 1,6 s etter Bluetooth, før ~8 s | ◐ prøves i bil (W1–W3) |
| 2.1d | **Musikken venter på internett: årsak bevist 22. des.** Gamle Wi-Fi-tellinger hoper seg opp i skjermens kjerne (nytt wlan0-nummer hver gang Wi-Fi slås på) til nettjenesten står fast 15–60 s. Omstart av skjermen tømte lista: musikk etter 11 s, nettet godkjent på 0,1 s. **Fast løsning gjenstår:** CarLink rydder bort linjene for wlan0-numre som ikke finnes lenger, eller omstart av og til. `beta-music` legges til side så lenge (behandler bare symptomet); innstillingen hjalp lite og er satt tilbake . **Sletting prøvd i bilen 22. des. 13:20 (eieren sa ja): 155 linjer borte uten feil**, nettet godkjent på 0,1–0,2 s to ganger etterpå. Bygget inn i CarLink (`WifiCounters`, gren `bil-rydde`, `3.5.0-beta-cleanup`); **prøvd i bilen 22. des. 13:51–13:56: ryddet ved alle tre starter, 0 advarsler etterpå.** **Lagt ut i 3.5.1.** Gjenstår: se i en logg rundt 5. januar 2027 at skjermen holder seg rask uten omstart | ◐ følges i loggene |
| 2.1g | **Rydde på skjermen**: sjekket 22. des. God plass (103 av 108 GB ledig). 1674 tomme feilrapporter, 250 MB YouTube- og 190 MB YouTube Music-mellomlager; ikke årsak til noe. Det som betyr noe, er 2.1d | ✔ sjekket |
| 2.1h | **Hotspoten etter et kort stopp** (telefonlogg 22. des. 12:46–12:50): vanlige starter 0,5–0,8 s etter Bluetooth, men etter stopp på 40–45 s tok det 12,1 s, 4,5 s og én gang kom den ikke på 56 s. Forslag i telefonappen: vent ~90 s med «av»-signalet, og send «på» en gang til hvis hotspoten ikke har begynt å slå seg på | ◐ laget i `bil-hotspot` / `3.4.0-beta-hotspot` (telefonappen), prøvd i bilen 22. des. 13:05–13:11: 3 korte stopp → skjermen tilkoblet på 3,6–4,1 s, musikk etter ca. 10–11 s; langt stopp → «av» etter 90 s, «på» virket. Nytt forsøk på «på» ble ikke bruk for, altså ikke prøvd i bilen. **Lagt ut i 3.5.0** |
| 2.1i | **Bakgrunnen dimmer ved sangbytte** (eier 22. des.): det uskarpe bildet ble opptil 25 % mørkere midt i overgangen, og kunne bytte to ganger når tittelen kom før coveret. Rettet i `bil-rydde` / `3.5.0-beta-cleanup`, samme tempo som før. Prøvd av eieren 22. des. («Alt virket», over 20 sangbytter). Lagt ut i 3.5.1 | ✔ |
| 2.1j | **Musikken starter pålitelig** (eier 22. des. kl. 14:46: ingen musikk, tom kø). Loggen: YouTube Music hentet køen og spilte 2 s, men CarLink hadde åpnet appen etter 5 s, og den nullstilte seg (trolig årsak). Å vente med å starte den til nettet er klart, er droppet: køen ble hentet fint uten. Testversjon `3.5.1-beta-music` (gren `bil-musikk`): appen får være i fred så lenge den selv sier at den laster (`PlayerState`), og ved tom kø bes den om den siste sangen **Prøvd 22. des. 15:06 og 15:11: spilte 6 og 4 s etter første play, ca. 20 s etter at skjermen kom; den første ville blitt åpnet for tidlig med gammel kode.** Tre stopp til (15:20–15:27): 4, 2 og 6 s etter play. **«Siste sang» ved tom kø virker ikke:** YouTube Music svarer ERROR på `playFromSearch`, og `MEDIA_PLAY_FROM_SEARCH` åpnet bare appen uten å spille. Tas ut før utlegging; mulig erstatning: en fast spilleliste eieren velger (lenke), ikke prøvd | ◐ i `3.5.2-beta-final` |
| 2.1k | **Klokka riktig med en gang ved start** (eier 22. des.): klokka står mens bilen er parkert (47 min bak kl. 14:46), men skjermens egen teller går. `ClockSync.atStart` regner ut tiden; etter en full omstart ventes det på nettet/telefonen som før. Samme testversjon **Prøvd to ganger: klokka sto 194 og 186 s bak, stilt med en gang; telleren avvek 0,09 og 0,01 s fra telefonen.** Gjenstår: legge ut | ◐ legges ut |
| 2.1l | **6 s fra Wi-Fi er klart til telefonen svarer** (22. des. 14:46, forbindelse etter 15,2 s; ellers samme dag 4 s): finn ut hvorfor, trengs telefonens logg fra samme tid | ◐ trolig forklart av 2.1å |
| 2.1å | **Skjermens egen Bluetooth forstyrrer Wi-Fi-tilkoblingen** (funnet 22. des. kveld). Skjermen har én paret telefon den prøver å koble til i ~7 av hvert 17. s, uten å lykkes. 23 tilkoblinger med Bluetooth-logg, tid fra hotspoten er funnet og Android kobler til, til telefonen svarer: 16 utenfor forsøkene 0,7–1,8 s; de fire trege (4,6 / 5,3 / 7,6 / 5,5 s) skjedde alle under et forsøk, og 14:46 og 13:21 ble ferdige idet forsøket ga seg. 21:37 og 21:52 var like, men mangler Bluetooth-logg. **Prøve i bilen (ingen kode):** Bluetooth av på skjermen, tre starter, sammenlign «how it went». Hjelper det: eieren fjerner paringen på skjermen. Ikke gjør det for eieren uten ja til akkurat det. Eier 22. des.: bruker ikke Bluetooth på skjermen til noe, så den kan stå av for godt. **Logg 22:41, fire starter:** 1,2 / 1,7 / 3,0 / ca. 1,0 s, ingen av de lange (4,6–7,6 s). Bluetooth er sikkert av i start 4 og holdt seg av etter omstart; systemloggen dekker ikke start 1–3, og innstillingene ble åpnet først etter start 1. Start 3 (22:37:58) brukte 1,9 s fra adresse til telefonen svarte. Lovende, men for få starter til å være bevis: følg med i de neste loggene | ◐ Bluetooth av, følges i loggene |
| 2.1m | **Tettere søk etter hotspoten** (W2/W3, `bil-okt2`): tilkoblet etter 16,1 / 7,6 / 7,1 s, mot 16,5 / 16,2 s før. Regnet fra hotspoten var på: 8,2 / 1,6 / 1,9 s mot 8,5 / 8,7 s. Den trege brukte måten «ask at once», som ber Android koble til før hotspoten er sett og da stopper de raske søkene. Forslag: tett søk + alltid «ask when seen» (slutt på å bytte på fire måter). Få målinger; telefonens hotspot var også raskere klar de to siste gangene Eieren sa ja 22. des.; gjort i gren `bil-352` (de to måtene som ba blindt, er fjernet) | ◐ i `3.5.2-beta-final` |
| 2.1n | **Coveret forsvinner av og til brått ved sangbytte** (eier 22. des.). Funnet i koden, ikke målt i bilen: kom et nytt cover under den forrige overgangen (1,1 s), overtok det laget der det gamle fortsatt var på vei ut. Nå gjøres overgangen ferdig (fort, 0,35 s) før den neste begynner. Gren `bil-360`, `3.6.0-beta-cover` Eieren 22. des. 15:48: «Alt virket» **15:50: likevel noe rart i byttet.** Skjermopptak viste det gamle coveret krympet med hard kant (trolig fra det forrige varselet) og bakgrunnen som skinte gjennom. Rettet i `3.6.0-beta-cover3`; opptak av fire bytter er rent | ☑ lagt ut i 3.7.0 22. des. |
| 2.1o | **Velge når skjermen dimmes** (eier 22. des.): «Start to dim before sunset» og «Full light after sunrise» (0–120 min, 0 = som før), Settings → Screen → Brightness. Regnes ut i `core/Twilight.kt` med tester. Samme gren Eieren 22. des. 15:48: «Alt virket» | ☑ lagt ut i 3.7.0 22. des. |
| 2.1p | **Raske trykk på «neste» gikk tapt** (eier 22. des., logg kl. 16:02): musikkappen melder pause mens neste sang lastes, og da ble «neste» til «start musikken». Nå gjelder den regelen først når musikken har stått stille i 10 s (`core/MediaCommand.kt`, tester). Gren `bil-370`, `3.7.0-beta-music`; seks raske trykk ga seks nye sanger Eieren 22. des.: «Alt virket» | ☑ lagt ut i 3.7.0 22. des. |
| 2.1q | **Spole i musikkvinduet** (eier 22. des.): dra eller trykk på linja. Musikk fra telefonen krever også ny telefonapp – ikke prøvd. Samme gren Eieren 22. des.: «Alt virket» | ☑ lagt ut i 3.7.0 22. des. |
| 2.1r | **Ny lydbølge «Song line»** etter eierens opptak fra telefonen: gjennomsiktige bakker i farger fra coveret over den spilte delen av sangen, uten lysende knapp. Settings → Sound wave, eller trykk på bølgen. Samme gren Eieren 22. des.: «Alt virket» | ☑ lagt ut i 3.7.0 22. des. |
| 2.1s | **Spillelister i musikkvinduet** (eier 22. des.): knapp «Favorites» øverst til høyre åpner en oversikt. Uten Google-konto: lister legges til med «Del» i YouTube Music (skjermen: CarLink, telefonen: Send to car), «Liked music» er med fra start. Startes med `playFromUri` i bakgrunnen (målt 2,0 s), ellers åpnes lista skjult. Private lister gir ikke navn/bilde: langt trykk → Rename. Gren `bil-380`, `3.8.0-beta-favorites`. Deling fra telefonen er ikke prøvd | ☑ lagt ut i 3.8.0 22. des. |
| 2.1t | **Ingen fremdriftslinje under sang og artist når «Song line» er valgt** (eier 22. des.). Samme gren | ☑ lagt ut i 3.8.0 22. des. |
| 2.1u | **Musikkvinduet lett å treffe under kjøring** (eier 22. des.): store knapper (hele hjørnet virker) og store lister; ingen snarvei på hjemmeskjermen, ingen Google-pålogging. **«Songs»** til venstre for «Favorites» viser sangene i lista som spilles, trykk = hopp til sangen (YouTube Music deler bare de nærmeste, 25 sett; hoppet er ikke prøvd). **Videoer** har egen side: lister delt fra YouTube havner der, langt trykk → Move to Videos/Music. **Tilbake** går ett steg om gangen (prøvd på skjermen). `3.8.0-beta-favorites3`, gren `bil-380` | ☑ lagt ut i 3.8.0 22. des. |
| 2.1v | **Avspillingstesten ga falsk alarm** for 3.7.0 22. des. («CarLink startet på nytt», pid «4576 5141» → «4576»): et hjelpeprogram som startes, heter et øyeblikk det samme. Rettet i `tools/replay.sh` i `bil-380`. 3.7.0 venter på grønn omkjøring | ☑ lagt ut i 3.8.0 22. des. |
| 2.1w | **Cover i sanglista** (eier 22. des.): YouTube Music sender en lenke til coveret for hver sang i køen (målt), så alle sanger får bilde. Bare de som vises hentes, i 120×120, og lagres (høyst rundt 300 filer). Lister uten bilde får coveret til første sang ved neste start (eier: virker). 129 tester, rulling median 8 ms per bilde. `3.9.0-beta-covers`, gren `bil-390` | ☑ lagt ut i 3.9.0 22. des. |
| 2.1x | **Hele lista i Songs**: YouTube Music deler bare 25 sanger av køen (målt to ganger). Først: eieren ser om det kommer nye når den siste i lista velges. Ellers YouTube Data API med gratis nøkkel (offentlige/ikke oppførte lister, uten innlogging). Eier 22. des.: «vi venter» | ☐ neste økt, sammen med 2.1y |
| 2.1y | **Neste økt (eier 22. des.):** 1) gå gjennom loggen etter første kjøretur med 3.9.0 (listene beholdt, musikk ved oppstart, spoling, rask neste). 2) Tilgang til spillelistene hos Google, «så lenge det vil gi tilgang til alle spillelistene i YTM». **Avklar først, før noe lages:** nøkkel alene gir bare innholdet i offentlige/ikke oppførte lister; egne lister (også private) krever at eieren godkjenner lesetilgang (kode på skjermen, godkjennes på telefonen); lagrede lister fra andre og YouTube Musics egne kommer trolig ikke med. Sjekk Googles dokumentasjon, også hvor lenge godkjenningen varer. Nøkler aldri i repoet (offentlig) | ☐ neste økt |
| 2.1z | **SMS kommer ikke på skjermen når de mottas** (eier 22. des., logg 22:02). «message received (…, SMS)» finnes ikke i loggene som er sjekket, Messenger virker (21:40:15). Ved tilkobling 21:52:31 fant telefonen ingen nye i `content://sms`; siste var 11:16. Trolig årsak: meldingene er RCS («chat») eller MMS, som ikke lagres der, og `PhoneShare.posted` går aldri videre til varselet når READ_SMS er gitt – uten å logge det. Forslag: hvis lageret ikke har meldingen etter varselet, bruk teksten i varselet (som for Messenger), knytt til kontakten, unngå dobbelt, og logg hvilken vei som ble brukt. Bare telefonappen . Bekreftet av eieren: meldingen 21:40 sto i en «chat»-samtale (RCS). Rettet i gren `bil-391`, telefonapp `3.9.1-beta-sms` (133 tester) – ligger på eierens Google Disk. Se i loggen: «messages sent to the screen from the notification». Logg 22:41: en melding kl. 22:31:57 gikk denne veien og ble tatt imot av skjermen 22:31:59 (én ny; den andre som ble sendt samtidig, regnet ikke skjermen som ny mottatt, trolig en sendt melding). Eieren har ikke prøvd selv ennå. Alle simuleringer av `bil-391` grønne | ◐ eieren prøver, så 3.9.1 på ja |
| 2.1e | **Tullet etter oppdateringen 22. des. 00:25** (musa borte ~75 s, musikklytteren manglet): samme lås som 2.1d, bevist i skjermens egen feilrapport 00:26:01. At CarLink startet to ganger, er ikke forklart | ☐ sjekk ved neste oppdatering |
| 2.1f | **Wi-Fi avvist fire ganger** 22. des. 00:27:01–07 (hotspoten nettopp på), kostet ~8 s; første tur gikk på første forsøk. Prøv rutinen uten «Wi-Fi off» | ☐ bil |
| 2.2 | **Ferske fartsgrenser**: spør NVDB om endringer hver gang bilen kjører inn i en rute (i dag: 30 dager). Først: bekrefte at NVDB v4 kan svare «endret etter dato» | ☐ |
| 2.3 | **Resten av «feil som forsvinner uten spor»** (R1, ~300 steder) – litt hver runde, bare logging | ◐ første steg 3.1.1 |
| 2.4 | **Telefon–skjerm-koblingen delt opp** (R5, `LinkService` ~1400 linjer) – med avspillingstest av meldingene først | ☐ |
| 2.5 | **Paringskode** for koblingen (R6) – ny melding som eldre versjoner overser | ☐ |
| 2.6 | App-vekslerens minneliste lettere (i dag `ps` hvert 3. s, nå lavest prioritet) | ◐ |
| 2.7 | Animasjonene på hjemmeskjermen (tegnetråden 15–20 % av en kjerne hele tiden) – måles | ☐ |
| 2.8 | Fremdriftslinja på hjemmeskjermen oppdateres hvert 0,5 s også uten musikk (REVIEW D) | ☐ |
| 2.9 | Lint-advarsler (REVIEW E: 85 / 15 / 26) – én app om gangen | ☐ |

## 3. Etter de seks – ny full gjennomgang
| # | Punkt | Status |
|---|---|---|
| 3.1 | Full gjennomgang og måling som ved 3.0; før inn område for område i `OPTIMIZED.md` (mus, lys, fartsskilt, tilkobling, musikk, telefon) | ☐ |
| 3.2 | Telefonappen og Diagnose gjennomgått like grundig som bilskjermen, flere tester der | ☐ |
| 3.3 | Minnebruken (CarLink 150–190 MB) – egen gjennomgang | ☐ |
| 3.4 | Flere tester fra bil-opptak: samtaler, tunneler, lange turer, kald vinterstart | ☐ |
| 3.5 | Bekreftet i bil-logger (eierens liste 10. des.): samtale + SMS (lyd, ryggekamera), lys + tunnel på en lang tur, fartsskilt hele turen, en uke uten feil | ☐ |

## 4. Venter på eieren
| # | Punkt | Status |
|---|---|---|
| 4.1 | Nye versjoner legges ut først når alt er grønt, også simuleringene – som regelen øverst (eier 22. des.: «følger reglene våre») | ☑ |
| 4.2 | SIM/4G – **lavest prioritet** (eier 22. des.): modemet virker, men SIM-kortet blir ikke funnet, også etter at eieren har tatt det ut og inn flere ganger. Tas til slutt, når alt annet er gjort. Sporet er trolig riktig: det sto et SIM-kort fra fabrikken der (eieren ganske sikker). Første prøve når det blir tur: **sett fabrikkortet tilbake** og les om skjermen finner det (`sim-sjekk.sh`). Ja → eierens kort eller rammen rundt nano-SIM gir ikke kontakt (prøv et ekte micro-SIM); nei → holderen eller innstillingene i skjermen | ☐ sist |
| 4.3 | Grenen `v2` og utgivelsen `siste-2` slettet på GitHub 22. des. 2026 (eier: «gamle 2x kan slettes»). Kopi på PC-en i `bilokt-resultat/arkiv-2x/`. Omtale av `siste-2` i `UpdateLine.kt`, `Installer.kt` og CI-fila ryddes ved neste bygg | ☑ |

## 5. Kjent, utenfor CarLinks kontroll (følges med på)
- Tilkobling 15–17 s: telefonen bruker ~8 s på å starte hotspoten etter bilens Bluetooth (men se 2.1c: hva slår den på?).
- Musikk 20–40 s etter kald start: YouTube Music venter på internett og nekter å spille før den er lastet (`LocalResume.playLoop`).
- Bilskjermens egne programmer og Android 9 fyller loggen og prosessoren ved oppstart (vi demper, kan ikke endre).
- Fartsgrenser i NVDB mangler midlertidige og variable skilt (veiarbeid, lysskilt).

## Ferdig (kort, nyeste først – detaljer i HANDOVER.md)
- 3.3.3 – mer logg til bil-økta; Meny/Hjem og lydpausen ut i egne deler; avspillingen sammenligner alle 35 reaksjoner
- 3.3.2 – loggstøy dempet (`RaiseGeneralHandle`), ingen tømming av loggen, app-veksleren lavere prioritet
- 3.3.1 – 2.x lagt ned; Fast response dempet · 3.3.0 – egne bilder for høyre dører
- 3.2.0 – app-ikoner i varsler · 3.1.6 – avspillingstest på GitHub, ingen kryss, Hjem skjuler samtalevinduet
- 3.1.5 – Fast response (valg), ingen stopp ved trykk, holde-rulling · 3.1.4 – R3, meldinger dobbelt så raske, bil-økt 20. des.
- 3.1.1–3.1.3 – feil logges (R1 steg 1), Tilbake i innstillinger, tolkning/peker/opptak ut av musefila, ren avslutning av «Screen off»

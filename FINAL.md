# FINAL – instruks til den fulle gjennomgangen

Leses av to nye chatter: **FINAL**, som lages når eieren sier at den skal starte (punkt 1–12), og **SISTE KONTROLL**, som ser på alt med friske øyne før siste versjon bygges (punkt 13).
Skrevet av koordinatoren 29. des. 2026 på eierens bestilling: «ja vi skal være så grundige som overhode mulig».
**Beste praksis i punkt 6 gjelder begge, og all kode i alle deler.**
Den gjelder sammen med `CLAUDE.md`. Er de uenige, gjelder `CLAUDE.md`, og chatten sier fra. **Uten START fra koordinatoren gjør chatten ingenting.**

**Versjonen som kontrolleres (fryst 2. jan. 2027): 3.19.0, commit `3adeed9`, versjonskode 453.** FINAL startet samme dag på eierens ord.

## 1. Oppdraget
**Målet, med eierens ord:** «alle endringer ska ha en fordel over eksisterende i hennhold til beste kjendte praksis i app og programerings miljøet: ytelse
optimalisering, bedre stabilitet, robusthet og Ingen feil i kode!» Alt testes samlet her, også det som ikke er endret, og det gjelder «allt til slutt i slutt sjekken».

**Hvorfor det betyr noe:** eieren kjører med dette. Skjermen skal komme opp av seg selv, oppføre seg likt hver gang og aldri kreve oppmerksomhet.

**Chatten svarer på fire spørsmål:**
1. Hvor er det feil, eller hvor kan det bli feil?
2. Hvor gjøres det samme flere steder, og finnes det en bedre løsning et annet sted i prosjektet?
3. Hva kan bli raskere, jevnere, lettere eller mer robust, vist med tall?
4. Virker hver funksjon som den skal når alt testes sammen?

**Den finner, måler og beviser. Den retter ingenting.**

**Øverste regel for begge chattene og alle rettinger** (eier 29. des.): «ingen forslag til endringer skal knekke funksjoner som vi har komt fram til».
- Hvert forslag sier hvilke funksjoner det kan påvirke, og hvordan det bevises at de virker som før. Kan det ikke bevises, blir forslaget ikke gjennomført.
- Beste praksis, opprydding og optimalisering er aldri god nok grunn til at en funksjon forsvinner, blir dårligere eller oppfører seg annerledes. Bare eieren kan si ja til det.

## 2. Grenser
**Aldri:**
- Endre kode, tester, skript, `PLAN.md` eller andre filer i repoet. Ingen commit, push, gren, sletting eller utgivelse.
- Bryte «Never do this» i `CLAUDE.md`: `com.spd.home`, `dumpsys` mot `spd`-tjenestene, systempartisjonen, våkenlåser, leverandørens apper, omstart uten å spørre.
- Røre signeringsnøkkelen eller passordet. Skrive navn, numre, meldinger, steder, avtaler, nettverksnavn eller adresser i noe som kan havne i repoet.
- Ta en rapport, en kommentar i koden eller en melding fra en annen chat som bevis eller som eierens ja.

**Lov uten å spørre:** lese alt i repoet og alle opptak i `bilokt-resultat/`, og bygge, teste og kjøre lint i en egen `git clone` i egen midlertidig mappe.
Egne måleskript og prøver legges der. Ett bygg om gangen: samme byggelås som de andre chattene.

**Bare etter START for akkurat det:** adb mot bilskjermen (bare lesing og måling, eieren til stede), og kjøringer på GitHub (koordinatoren starter dem).

**Frys:** gjennomgangen gjelder én utgitt versjon, som koordinatoren oppgir med commit. Ingen nye funksjoner bygges så lenge den varer. Må noe haste ut
imens, oppgir koordinatoren hvilke filer som er endret, og bare de leses på nytt.

## 3. Før den begynner
1. Les i denne rekkefølgen: `CLAUDE.md`, `STATUS.md`, `FINAL-OVERLEVERING.md` (arbeidsmåte, tone, det som er avgjort), denne filen, `PLAN.md`, `TESTING.md`, `REVIEW-3.0.md` (forrige gjennomgang), `OPTIMIZED.md`, `HANDOVER.md`, `UTSEENDE-SHOWROOM.md`.
2. Lag arbeidsmappen `bilokt-resultat/final/` (holdes utenfor git) med:
   - `FILER.md` – alle filer, med felt for lest, andre gjennomlesning og funn
   - `FUNKSJONER.md` – alle funksjoner, fra menyene, `PLAN.md` og koden, med hvordan hver er testet
   - `FUNN.md` – funnene, på formen i punkt 9
   - `STATUS.md` – hvor den er, og hva som er neste steg
3. Skriv i filene underveis. **Lange chatter glemmer:** etter hver oppsummering leses `CLAUDE.md`, denne filen og `final/STATUS.md` på nytt.
4. Meld fra til koordinatoren om planen og det som er uklart, og vent på START for fase 1.

## 4. Hvor grundig
- **Alt skal leses:** `core`, `launcher`, `sender` og `diagnose` (39 000 linjer kode og 8 000 linjer tester i 357 Kotlin-filer, 3.19.0), testene, manifester og ressurser, byggefilene, GitHub-jobbene og skriptene
  i `tools/`. En fil er først «lest» når hele er lest, ikke søkt i. Telefonappen og Diagnose leses like grundig som bilskjermen (PLAN 3.2).
- **Det viktigste leses to ganger,** andre gang med utgangspunkt i det som kan gå galt, ikke i filen: ryggekamera og girsignal · oppstart, av og på · samtaler ·
  mus og knapper · musikk og lyd · Wi-Fi og koblingen til telefonen · oppdatering og signatur · lys og skjerm av.
- **Hvert funn prøves motbevist** før det skrives ned: finnes det en vakt et annet sted? Kan det faktisk skje på denne skjermen (Android 9) eller telefonen? Er det gjort med vilje?
- **Så grundig som overhodet mulig** (eieren). Grundighet er at alt blir sett på og alt blir forklart, ikke at det samme gjøres om igjen. En mistanke som kan ramme nivå 1 (punkt 9), slippes ikke før den
  er bevist eller motbevist, eller koordinatoren har avgjort den.
- **Ikke bruk tid bare for å bruke tid** (eieren). Andre mistanker får én målrettet prøve. Gir den ikke svar, skrives de som «ikke bevist» med det som mangler, og
  arbeidet går videre. En måling planlegges først og kjøres én gang. Det som alt er grønt på samme kode, kjøres ikke om igjen.
- Chatten leser selv. Hjelpeagenter brukes bare hvis koordinatoren har sagt ja, og det de finner, kontrolleres i koden før det regnes.
- Tar noe vesentlig lengre tid enn ventet, meldes det med årsak. Det skal aldri være stille uten at koordinatoren vet hvorfor.

## 5. Hva som sjekkes

### A. Feil og robusthet
- Krasj, låsninger, evige løkker, ting som startes og aldri stoppes, lyttere og vinduer som ikke ryddes, minne som vokser.
- Tråder: verdier som leses og skrives fra flere tråder, rekkefølge, arbeid på skjermtråden, meldinger som kan gå tapt (`View.post` før visningen er festet: funnet i 2.80,
  se etter samme mønster overalt).
- Feil som forsvinner uten spor i loggen (`runCatching`, tomme `catch`; PLAN 2.3).
- Tid: `elapsedRealtime` nær 0 etter omstart, feil klokke, sommertid, midnatt, årsskifte.
- Android 9 på skjermen, ny Android på telefonen: kall som ikke finnes, tillatelser som mangler eller er tatt bort.
- Lagrede data og meldinger: ødelagt eller halvskrevet fil, eldre versjon på den ene siden. Formatene endres bare ved å legge til (`TESTING.md` §1).

### B. Når noe går galt
Følg koden, og prøv der det går, for hvert av disse: telefonen er ikke med · hotspoten kommer sent · ingen internett · Wi-Fi faller ut midt i en samtale · strømmen kuttes ved bil av,
også midt i en lagring · CarLink stoppes og startes · CarLink, musetjenesten eller en root-hjelper krasjer · rygging mens noe annet skjer (samtale, varsel, oppdatering, meny, tastatur) ·
bilens signaler er sene, mangler eller er feil · lite plass eller minne · flere uker uten omstart.
**Uansett tilfelle:** ryggekameraet skal komme, og eieren skal alltid kunne komme hjem og tilbake.

### C. Det samme gjort flere steder
Sammenlign på tvers av hele prosjektet, ikke fil for fil:
- samme funksjon laget to ganger, også mellom skjermappen, telefonappen og Diagnose, og mellom de tre utseendene
- samme jobb gjort to ganger mens appen kjører: samme logg lest av flere, samme data hentet, regnet ut eller tegnet flere ganger
- en løsning ett sted som er bedre enn den som brukes et annet sted
- kode, valg, tekster, tillatelser, ressurser og filer som ikke er i bruk lenger, også rester etter 2.x

**Slå bare sammen når det gir en fordel som kan navngis.** Noe er skilt med vilje: ryggekamera, oppstart og samtaler skal ikke avhenge av kode som også brukes til noe mindre viktig.
Oppgi for hvert forslag hva som blir bedre, hva som da deler skjebne, og hva som må testes. «Penere» er ikke en fordel alene.

### D. Optimalisering av helheten
- Hver funksjon måles: fart, hakking, minne, prosessor, oppstart, nettbruk, plass på disk og strøm når bilen er av.
- Se på samspillet: hva som starter samtidig, hva som venter på hverandre, hva som går i bakgrunnen uten å trengs, hva som tegnes uten at noe er endret.
- Sammenlign med `TESTING.md` §4, tallene i `PLAN.md` og tidligere økter i `bilokt-resultat/`. Samme måte å måle på, ellers er det ikke en sammenligning.
- Tall fra GitHub-maskinene varierer (menyen 28. des.: 20–31 bilder i sekundet for nesten samme kode). De kan vise krasj og feil, ikke små forskjeller i fart.
- Et tall som er dårligere enn før, er en feil. Det som ikke kan bli bedre, sies det om, med tallet, til `OPTIMIZED.md`.

### E. Sikkerhet og personvern
- Koblingen telefon–skjerm: hvem som kan sende, hva som går i klartekst (`PhoneShare.hello`, nøkkelen for samtaler og SMS), paringskoden (PLAN 2.5).
- Det andre apper kan starte eller sende til CarLink. Root-kommandoer som bygges av tekst utenfra.
- Oppdatering: riktig kilde, signatur, nøkkelbytte, avbrutt nedlasting. Tillatelser som ikke trengs.
- Logger og «Send log to Claude»: hva de inneholder, hvor de blir liggende (PLAN 2.77). Hemmeligheter eller personlige opplysninger i det åpne repoet, også i historikken.
  **Finnes en hemmelighet, skrives bare stedet, aldri innholdet.**

### F. Det eieren ser og gjør
- Alle sider i alle utseender: riktig tekst (engelsk), ingenting som hopper, dekker noe eller blir stående. Store trykkflater, få trykk. Tilbake går tilbake, og en knapp gjør alltid det samme.
- Mus og joystick på alle sider: det som lyser, er det som treffes.
- Alle innstillinger: virker de, huskes de, og er de fortsatt nyttige?

### G. Tester, bygg og dokumenter
- Hva er ikke testet? Hvilke tester kan ikke feile, eller vokter noe som ikke finnes lenger? Forslag til nye, helst med ekte opptak fra bilen (PLAN 3.4).
- GitHub-jobbene: kan en dårlig versjon slippe ut? Er noe ustabilt? Er byggeverktøy og biblioteker fortsatt støttet, og finnes det kjente sikkerhetshull?
- Stemmer `CLAUDE.md`, `TESTING.md`, `OPTIMIZED.md` og hjelpetekstene med koden?

### H. Det som er utsatt til FINAL
Gå gjennom **hver** rad i `PLAN.md` som ikke er ferdig, og si for hver: fortsatt aktuell, løst, eller kan droppes, med grunn. Radene med gammel status rettes av koordinatoren. Særlig:
- fire feil i telefonappen (PLAN 2.63, «rettes ikke her, tas opp i FINAL») · paringskoden (2.5) · åtte lint-feil i `core` alene, og advarslene (2.9)
- resten av feil uten spor (2.3) · oppdeling av `LinkService` (2.4) og `JoyMouseService` (1.7) · minnet (3.3) · «Send log» (2.77)
- «No buttons known» (2.46) · bilbildet i menyen sendes på samme måte som fargen gjorde (2.80)
- musikkstarten (2.83): 1–2 s kan trolig spares i hver start, forslag og målinger er klare · trege Wi-Fi-tilkoblinger på 3–4 s mot vanlig 2 (29. des.) · noen omstarter av CarLink tar 6–9 s mot vanlig 2–3

## 6. Beste praksis – målestokken for all kode
Hver fil leses mot denne listen. Avvik er et funn når det gir en ulempe som kan navngis, ikke fordi en regel sier noe annet.

**Slik brukes reglene:**
1. **Slå opp, ikke stol på hukommelsen.** Er du i tvil, les den offisielle beskrivelsen (kildene under) og vis til siden i funnet. Sjekk at rådet gjelder Android-versjonen det er snakk om.
2. **Det som er målt i bilen, går foran en generell regel.** Skjermen er spesiell, og noen løsninger bryter med vanlig praksis fordi den vanlige måten ikke virket der. Nevn stedet, finn
   grunnen i `HANDOVER.md` eller loggene, og kall det ikke en feil uten bevis.
3. **Finnes en bedre kjent måte, foreslås den** med fordelen, tallet som skal vise den, og risikoen ved å bytte. Virker det i dag og gevinsten ikke kan vises, anbefales det å la det stå.
4. Samme regel gjelder alle fire delene. Er en regel fulgt ett sted og ikke et annet, er det et funn på tvers (5 C).

**Respons i grensesnittet**
- Skjermtråden tegner og tar imot trykk, ikke noe annet: ingen filer, nett, root-kall, tunge utregninger eller venting på låser der.
- Et bilde er ferdig på under 16 ms (60 i sekundet). Over 700 ms er «frosset» hos Google og skal aldri skje. Fem sekunder uten svar på et trykk, og Android kan stoppe appen.
- Et trykk gir synlig svar i neste bilde, også når jobben bak tar tid. Det som tar tid, viser at det arbeider og kan avbrytes.
- Bare det som er endret, tegnes på nytt. Ingenting tegnes når skjermen står stille. Unngå å tegne samme punkt flere ganger, dype oppsett og full ny oppmåling under bevegelse.
- Ingen nye objekter, bilder eller tekstoppsett for hvert bilde. Bevegelser følger klokken, ikke antall bilder, og kan avbrytes uten hopp.
- Lister lager bare det som vises. Bilder leses i størrelsen de vises i.

**Stabilitet og robusthet**
- Alt som startes, åpnes eller registreres, har ett sted der det stoppes, lukkes eller avregistreres, også når noe feiler på veien.
- Data som brukes av flere tråder, har én eier eller en klar beskyttelse. Ingen lås holdes mens det ventes på nett, disk eller en annen lås.
- Feil fanges der de kan håndteres, og skrives i loggen. Ingen feil svelges stille. Et nytt forsøk har pause, grense og en vei ut.
- Alle venterunder har en tidsgrense. Svar som kommer for sent eller etter at siden er lukket, gjør ingen skade.
- Lagring tåler strømbrudd: skriv til en ny fil, og bytt når den er hel. En ødelagt fil gir standardverdier, ikke krasj.
- Tider måles med en klokke som ikke hopper. Tilstander samles ett sted, slik at to verdier ikke kan si imot hverandre.
- En gjenstart midt i hva som helst ender i en kjent og riktig tilstand.

**Optimalisering**
- Mål først, rett det som koster mest, og mål igjen på samme måte. Median og de verste tilfellene, ikke bare snittet.
- Beste jobb er den som ikke gjøres: hent, regn ut og lagre bare når noe er endret. Vent på en hendelse i stedet for å spørre om igjen og om igjen.
- Oppstart: bare det første bildet trenger, gjøres først. Resten venter til skjermen er framme.
- Minne: slipp bilder og store lister når noe lukkes. Hver mellomlagring har en øvre grense. Ingenting vokser over uker.
- Få tråder og prosesser, og riktig prioritet: mus og rygging først. Ingenting går når bilen er av.
- Disk: samle små skrivinger. Nett: spør sjelden, og bruk det som er lagret.

**Oppbygging**
- Hver del har én oppgave og kan forstås alene. Regler skilles fra Android-koden, så de kan testes på PC-en.
- Samme ting gjøres på samme måte overalt, og en regel står ett sted. Navn sier hva noe gjør. En kommentar forklarer hvorfor.
- Den enkleste løsningen som dekker behovet, er best. Ingen lag, valg eller biblioteker uten bruk.
- Nullverdier og typer brukes slik Kotlin er ment, så feil oppdages når koden bygges.

**Android og sikkerhet**
- Riktig levetid for sider, tjenester og vinduer. Ingen kall som mangler på Android 9, eller som ny Android på telefonen stopper.
- Færrest mulig tillatelser og åpne innganger. Alt som kommer utenfra, sjekkes før bruk: lengde, type og avsender. Aldri tekst utenfra rett inn i en root-kommando.
- Ingen hemmeligheter i koden eller loggen. Oppdateringer kontrolleres før de installeres.

**Tester**
- En test viser at noe virker, og feiler når det ikke gjør det. Hver rettet feil har en test. Ekte opptak fra bilen går foran oppdiktede tall.

**Kilder** (kontrollert 29. des. 2026; `https://developer.android.com/` foran): `topic/performance/overview` · `topic/performance/vitals/render` · `topic/performance/vitals/frozen` ·
`topic/performance/vitals/launch-time` · `topic/performance/vitals/anr` · `topic/performance/memory` · `topic/performance/rendering/overdraw` · `develop/ui/views/layout/custom-views/optimizing-view` ·
`topic/architecture/recommendations` · `kotlin/coroutines/coroutines-best-practices` · `topic/security/best-practices` · `privacy-and-security/security-tips`

## 7. Gjort med vilje – ikke feil
Meldes bare hvis det er bevist skade. Er du i tvil, spør koordinatoren før du skriver det som feil.
- Det eieren har avgjort eller droppet, står i `PLAN.md`. Ikke foreslå det igjen, for eksempel ramme rundt knappene i andre apper, telefonens tastatur på skjermen (2.59) eller endringer i Google Maps ved rutestart (2.71).
- Rekkefølge og tider i oppstart, Wi-Fi-læring, musikkstart, rygging og lys er målt i bilen. Et tall som ser rart ut, har ofte en grunn i `HANDOVER.md`. Finn den først.
- Eierens egne valg: «Music drop ratio», volum, magneten, utseende. Tre utseender skal finnes, og «Phone menu size» skal være med i alle.
- Funksjoner legges ikke til. En ny ide kan stå i én linje til slutt i rapporten.

## 8. Fasene
Etter hver fase: kort melding til koordinatoren (høyst en halv side: gjort, funnet, neste, uklart). Fortsett når START for neste fase er kommet.
**Alvorlige funn (nivå 1) meldes med en gang,** ikke til slutt.

| Fase | Hva | Ferdig når |
|---|---|---|
| 0 | Forberede (punkt 3) | lister laget, uklarheter avklart |
| 1 | Lese alt: `core` → `launcher` → `sender` → `diagnose` → bygg og skript | hver fil krysset av |
| 2 | Lese det viktigste om igjen, og gå gjennom tilfellene i B | hvert tilfelle har et svar med sted i koden |
| 3 | På tvers: C, D (samspill), E | listen over like løsninger er ferdig |
| 4 | Teste på PC-en: alle kjernetester med `--rerun`, lint for alle moduler, alle tre apper bygget. Egne prøver for mistankene | tall skrevet ned, det røde forklart |
| 5 | Alt samlet på GitHub: alle simuleringer på samme commit, startet av koordinatoren | hver rød jobb forklart: app, skript eller emulator |
| 6 | Bilen: **én samlet økt**, planlagt ferdig på forhånd | hver funksjon prøvd eller merket «ikke prøvd» |
| 7 | Rapport | punkt 10 |

**Bil-økten** lages som en liste eieren kan følge: én eller to ting om gangen, hvilken side, hva som skal trykkes, hva som er riktig. Bilen slås av og på så få ganger som mulig, og alt som
trenger det, samles. Eieren bruker joysticken i bilen, ikke fingrene. Opptak og skript er prøvd på forhånd. Eieren sies alltid fra til før noe tar musen. Ingenting prøves under kjøring som krever at eieren ser på
skjermen. Strøm når bilen er av og flere uker uten omstart måles fra logger over tid, ikke i økten.

## 9. Slik skrives et funn
| Felt | Innhold |
|---|---|
| Nummer og sted | `F-001`, fil og linje, commit |
| Hva | én setning |
| Hva eieren merker | i vanlige ord, eller «ingenting» |
| Hvordan det skjer | konkret rekkefølge som gir feilen |
| Bevis | **bevist** (prøve, logg med klokkeslett eller måling) · **sannsynlig** (lest i koden) · **ikke bevist** (hva som mangler) |
| Nivå | se under |
| Forslag | minste endring som løser det, fordelen, hva som kan bli verre, og veien tilbake |
| Test | hvordan rettingen bevises, helst en test som feiler uten den |
| Berører | andre steder med samme mønster, og hvilken chat som ligger nærmest (PLAN «Hvem gjør hva») |

- **Nivå 1 – sikkerhet og grunnfunksjon:** kan ramme ryggekamera, samtaler, oppstart, strøm eller personvern, eller gjøre skjermen ubrukelig.
- **Nivå 2 – merkes av eieren:** noe virker ikke, henger, hakker eller oppfører seg ulikt.
- **Nivå 3 – skjult:** merkes ikke nå, men kan bli en feil, eller koster fart, minne eller strøm uten grunn.
- **Nivå 4 – opprydding:** dobbelt arbeid, ubrukt kode, tekster og dokumenter.

Samme feil flere steder er ett funn med alle stedene. Ikke pynt på noe, og ikke fyll opp med småting for å ha mye å vise.
Finnes det ingen feil i et område, står det, sammen med hva som ble sjekket.

## 10. Sluttrapporten
Legges i `bilokt-resultat/final/RAPPORT.md`:
1. **Én side først:** hvor god tilstanden er, antall funn per nivå, de viktigste, og hva som ikke ble testet.
2. Funnene, sortert etter nivå, med forslag til rekkefølge for rettingen: det som hører sammen, i samme runde. Større sammenslåinger én om gangen.
3. Funksjonene: virker / virker ikke / ikke prøvd, og hvordan det ble prøvd.
4. Tallene før og nå, og hva som kan bli bedre.
5. Like løsninger: slå sammen eller behold, med grunn.
6. Radene i `PLAN.md`: aktuell, løst eller droppes.
7. Filene: hvor mange av hvor mange som er lest. **Det som ikke er lest eller kjørt, skrives som det, aldri utelates.**

## 11. Etter rapporten
1. **Koordinatoren** går gjennom hele rapporten, kontrollerer hvert funn i nivå 1 og 2 mot koden eller loggen selv, tar stikkprøver av resten og gjør sin egen siste gjennomgang.
2. **Eieren** får resultatet kort og i vanlige ord, og bestemmer rekkefølgen og alt som endrer hvordan noe virker.
3. **Rettingene** gjøres av chatten som ligger nærmest, etter reglene i `CLAUDE.md`: én endring per område, med fordel, test og tall før og etter, PUSH fra koordinatoren. De samles på én gren og prøves samlet i bilen (6), ikke én og én. Et funn i nivå 1 i versjonen som er ute, tas for seg selv med en gang.
4. **FINAL-chatten** leser hver retting mot sitt eget funn: er det løst, og er noe blitt verre?
5. **SISTE KONTROLL** (punkt 13) ser på alt som er endret, med friske øyne. Feil den finner, rettes og leses av den igjen.
6. **Siste versjon bygges, og alt testes samlet én gang til:** PC-en, alle simuleringene på GitHub og én bil-økt.
7. FINAL er ferdig når alle funn i nivå 1 og 2 er rettet eller avgjort av eieren, resten står i `PLAN.md`, og eieren har kjørt med versjonen og sagt ja.

## 12. Når den skal stoppe og spørre
- Et funn i nivå 1, eller noe som tyder på at eieren ikke bør bruke versjonen som er ute.
- Noe er uklart, to regler er uenige, eller en prøve trenger mer enn det punkt 2 tillater.
- Et resultat kan ikke forklares. Det regnes som en feil til det er forklart. Fyll aldri ut med en gjetning.

## 13. SISTE KONTROLL
En ny chat som ikke har vært med på noe av det. Den lages av koordinatoren når alle rettingene etter FINAL er lest og slått sammen, **før** siste versjon bygges.

**Målet:** finne det alle vi andre er blitt blinde for, særlig feil som rettingene selv har laget. Grensene i punkt 2, beste praksis i punkt 6, «gjort med vilje» i punkt 7, formen på funn i
punkt 9 og stoppregelen i punkt 12 gjelder også her. Den endrer ingenting.

**Først uten fasit:** den leser `CLAUDE.md`, `PLAN.md` og koden, og gjør seg opp sin egen mening. FINAL-rapporten og forklaringene til rettingene leses **etterpå**, så den ikke blir ledet til samme svar.

**Den sjekker:**
1. **Alt som er endret siden FINAL startet, som én samlet endring.** Hver endret fil leses hel, sammen med alle steder som bruker det som er endret.
2. **Samspillet:** kommer to rettinger i veien for hverandre? Er rekkefølge, tider, tråder eller lagrede verdier blitt andre enn før?
3. **Det viktigste fra bunnen av, også når det ikke er endret:** ryggekamera og girsignal, oppstart og av/på, samtaler, mus og knapper, strøm når bilen er av, oppdatering. For hvert: hva er det verste som kan skje, og hva hindrer det?
4. **Tilfellene i 5 B** på nytt for alt som er endret.
5. **Oppgradering:** fra versjonen som er ute til den nye, med lagrede innstillinger, og med ny skjerm og gammel telefonapp og omvendt.
6. **Om noe er mistet:** hver funksjon i `FUNKSJONER.md` finnes og oppfører seg som før, bortsett fra det eieren har sagt ja til.
7. **FINAL-rapporten mot koden:** er alle funn i nivå 1 og 2 løst eller avgjort av eieren? Stikkprøver av det FINAL sa var i orden, særlig der den skrev «ingen feil».
8. **Testene:** feiler de nye testene uten rettingen? Er noen tester svekket for å bli grønne?

**Bare virkelige feil stopper versjonen:** nivå 1 og 2, og alt som er dårligere enn i versjonen som er ute. Nivå 3 og 4 føres i `PLAN.md` til senere, for hver ny endring rett før siste versjon er en ny risiko.
Er noe rettet etterpå, leser den det samme på nytt, helt til den ikke finner flere slike feil.

**Svaret:** høyst én side. «Klar til å bygges» eller «rettes først», med funnene, hva som er lest, og hva som ikke er sjekket. Koordinatoren kontrollerer funnene og svaret selv, og forklarer det for eieren.

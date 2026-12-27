# Bil-økt 1 for 3.14.0: kartprøven og musikken når Maps snakker (kjørt 27. des. 15:29–15:46)

Prøven: `bilokt-resultat/CarLink-beta-kartprove.apk` (5235c17c…, versionCode 434, `bil-kart-lab2` 812adf1 fra 3.13.0, lest av koordinatoren, ikke pushet).
Opplegget P1–P10 med godt nok-grenser: `bilokt-resultat/kartlab/SJEKKLISTE-KART.md`, målingene `bil-maal.sh` og `kart-tall.sh` samme sted.
Til slutt legges utgitte 3.13.0 inn (`bilokt-resultat/CarLink-3.13.0-publisert.apk`, samme versionCode): da er skjermen også oppdatert.

## Musikken når Maps snakker (2.22), bare etter eierens ja, mens ruten i P6 går
1. Bare lesing: `getprop | grep -iE 'spd.filter|navi|audio.focus'`. Er filteret satt til noe: stopp. `dumpsys audio | grep -iE -A3 'Notify on duck|ducked players|external focus|Audio policies'` mens Maps snakker.
2. Tre setninger uten endring: noter «AudioFocus DUCK» og «AudioSetMixerEnable».
3. `setprop spd.filter.navi.audio.focus.message 1`, tre setninger. Virker det ikke: `true`. Virker ingen: stopp.
4. Én samtale og én rygging: musikken stopper ved samtalen og kommer tilbake.
5. Alltid til slutt: `setprop spd.filter.navi.audio.focus.message ''`, og les at den er tom.
Godt nok: 0 «AudioFocus DUCK» på tre setninger, Maps høres, skjermen demper hver gang, samtale og rygging som før, og eieren sier at nivået er som ved rygging.

## Resultat
**Kartprøven: grunnlaget virker, men fem ting må løses i musikksiden.** Rådata: `bilokt-resultat/okt10-3140-20261227/` (film `kart-r.mp4`).

| Hva | Resultat |
|---|---|
| Kartet i feltet | ✓ første bilde 1,4 s, tre bredder uten omstart, langt trykk fra PC-en satte nålen nøyaktig der trykket var |
| Rute | ✓ startet i vanlig Maps, fortsatte i feltet og gjennom breddeskift (navigasjonstjenesten går) |
| Hjem | ✓ ett trykk ga hjemmeskjermen (eieren) |
| Kameraet | ✓ framme ca. 0,5 s etter ryggesignalet, to av to |
| Trykk med musa | ✗ eieren: «trykket treffer ikke». «Measure distance» sto på i Maps, og der åpnes ingen steder. Trolig slått på av Tab/Enter fra bilen (kjent fra 25. des.); selve øyeblikket er ikke sett |
| Flyt ved draging fra PC-en | ✗ 33 bilder/s i feltet mot 45 i vanlig Maps, sene 8 % mot 2 %. Én måling av hver, ulik bredde og uten rute: må gjentas |
| Inn i R | ✗ det lilla bakgrunnsbildet synes ca. 0,1 s mellom det svarte og kameraet (film 13,82–13,94). Ikke undersøkt om det også skjer uten prøven |
| Ut av R | ✗ vanlig Maps kommer i hele skjermen i stedet for feltet. Maps-knappene ligger oppå kamerabildet, så svart kart ca. 0,8 s og hvitt kort. Framme 1,6–1,8 s etter P |
| Bil av og på | ✗ Maps lå foran etter start, ikke hjemmeskjermen. Musa og musikken virket. Årsaken er ikke funnet |
| Minne | CarLink og hjelperen +76 MB mens feltet er åpent; hjelperen borte etterpå. «Holder skjermen våken» i `kart-tall.sh` er den vanlige låsen mens telefonen er koblet til |

Ikke prøvd: rulling og zoom med musa (ikke meldt), søk med tastatur, om Maps' stemme høres med kartet i feltet.
15:46: utgitte 3.13.0 lagt på skjermen (434, 7bd86a45…), musa koblet til 15:46:02, prøven er borte.
**2.22 er ikke kjørt:** eieren har ikke svart på filteret.

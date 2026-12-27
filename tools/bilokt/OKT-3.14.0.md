# Bil-økt 1 for 3.14.0: kartprøven og musikken når Maps snakker (ikke kjørt)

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
(fylles ut)

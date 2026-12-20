# Bil-økt – sjekkliste (laget 20. desember 2026)

Alt ligger klart i `bilokt-resultat\` (holdes utenfor git):
`CarLink-test1-traad.apk` (3.1.3-test1), `CarLink-test2-meldinger.apk` (3.1.3-test2), `CarLink-bilskjerm.apk` (offisiell 3.1.3,
for å gå tilbake). Alle har byggnummer 280 = samme som 3.1.3, så de installeres rett over hverandre med `adb install -r`.

## Før start (eier)
- Bilen står i P, motoren går. PC-en på telefonens hotspot. Bilskjermen på. Si «i bilen».

## Økten

| # | Hva | Claude kjører | Eier gjør |
|---|---|---|---|
| 1 | Koble til | `powershell -File tools/bilokt/finn-skjerm.ps1`, så versjonene (`dumpsys package … versionName`) | – |
| 2 | Måleverktøy | `tools/maling/carlink-maling.ps1` i en terminalfane eieren ser | «j» for omstart av CarLink; joystick når det ber om det |
| 3 | Opptak av bilsignaler | `sh tools/bilokt/opptak.sh start` i bakgrunnen, `mark` før hvert steg, `stop` til slutt | stegene under |
| 4 | Sjekke 3.1.3 | se etter «panel-log»-krasj i `logcat -b crash` | «Screen off» 2 ganger; «Record mouse» 30 s |
| 5 | Test 1 (musa på én tråd) | `adb install -r bilokt-resultat/CarLink-test1-traad.apk`, så logg (`joystick:`-linjer, «jerky», «busy») | bruke musa 3–5 min, si hvordan den føles |
| 6 | Test 2 (meldinger) | installere test 2, lese «perf: messages: built in … on screen after …» | åpne Meldinger 5–6 ganger, bytte samtale |
| 7 | Ferdigkompilering (bare hvis måling 2 viser `verify`/`quicken`) | spørre eieren først; `cmd package compile -m speed-profile no.carlink.launcher` | si ja/nei |
| 8 | SIM/4G (bare lese) | `tr -d '\r' < tools/bilokt/sim-sjekk.sh \| adb -s $T shell sh > bilokt-resultat/sim.txt` | – |
| 9 | Rulleknapper som hopper hjem | `logcat` på `XCarBusLexusCar`, `ActivityManager`, `ActivityTaskManager` mens eieren ruller | rulle med pilknappene i en app til det skjer |
| 10 | Avslutning | installere tilbake `CarLink-bilskjerm.apk` hvis en test ikke var bra; det som virket → `main` og push (ny versjon) | oppdatere som vanlig senere, telefonen først |

## Opptakssteg (punkt 3) – ett om gangen, eieren sier «ok»
1. Stikka i ro, ikke rør, 5 s
2. Sakte sirkel, 10 s
3. Raske bevegelser fram og tilbake, 10 s
4. Sikt på en knapp, stå stille, trykk – 5 ganger
5. Hold inne og dra (rull en liste), 3 ganger
6. Meny: ett trykk, to trykk, hold
7. Hjem: ett trykk, to trykk, hold (skjermen går av – beveg stikka for å vekke)
8. Rulleknappene opp og ned, 3 ganger hver
9. Rattet: neste, forrige, volum opp, volum ned, legg på
10. Dørene: åpne og lukk én om gangen
11. Revers med foten på bremsen, 3 s, så tilbake til P
12. Lyd av og på med play/pause i midtkonsollen

## Regler
- Ingen omstart av bilskjermen uten eierens ja. Ingen `dumpsys` mot `spd`/`spd.Hal`. Ingen endring i `com.spd.*`.
- Testversjonene ligger på lokale grener `bil/test1-traad` og `bil/test2-meldinger` (ikke pushet). Bare det som virket i bilen
  går til `main`, med tester og vanlig versjonsnummer.

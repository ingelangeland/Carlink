# tellinger – gamle Wi-Fi-tellinger på bilskjermen

Lite program (arm64, ~8 kB) som ligger i `launcher/src/main/assets/tellinger` og kjøres som root av `core/WifiCounters.kt` ved start.
Android 9 teller databruk i kjernen (`/sys/fs/bpf/traffic_*`). Hver gang Wi-Fi slås på, får wlan0 et nytt nummer, og linjene til det
gamle blir liggende til omstart. Etter dager står nettjenesten fast 15–60 s ved hver tilkobling (bevist i bilen 22. desember 2026, PLAN 2.1d).

- `tellinger list` – bare les
- `tellinger clean` – slett linjene til Wi-Fi-numre (wlan*/p2p*) som ikke finnes lenger. Er noe uventet, slettes ingenting.

**Bygges på nytt** av `.github/workflows/tellinger.yml` når `tellinger.c` endres; last ned resultatet og legg det i assets.
Ikke statisk: det nye statiske libc krever nyere kjerne enn skjermens 4.9.
Filen i assets er bygget av kjøring 51057375483 på grenen `verktoy-tellinger`, SHA-256
`39e17b895f0d8b3790191c8acec80f28653b5c9f07e186f12a998837fe20e1b8`.

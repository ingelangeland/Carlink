# Bil-økt 28. des. 2026 kl. 15–17:30 (etter 3.15.0): tastaturet, køen og Google Maps

Opptakene ligger bare lokalt (`bilokt-resultat/okt19-tastatur-20261228/`, `bilokt-resultat/musikkart/`).

## Tastaturet og statuslinja (2.60)
- **Årsak:** bilen sender Tab/Enter hele tiden mens stikka brukes, og de går til vinduet som har fokus. Musas lag stopper dem, men måtte før slippe når tastaturet kom.
- **`policy_control`** godtar ikke statuslinja på denne skjermen, bare navigasjonslinja. Satt tilbake til `immersive.full=*`.
- **tast1 (16:47):** skriving virket i YouTube Music (0 av 12 + 12 Tab/Enter til appen), men tastaturet kom ca. 8 s etter trykket. I Play og Chrome skjøv statuslinja siden ned, og trykket bommet.
- **tast2 (17:22):** skriving virker i alle tre (28, 26 og 22 Tab/Enter stoppet, 0 til appen). Statuslinja er borte mens det skrives, men vises 0,5–2,8 s når feltet åpnes. Tastaturet ble stående etter Hjem fra Play og Chrome, til laget slapp tastene. Første trykk holdt ikke alltid.
- **Tast3** retter Hjem og får stilen fra telefon og Messages.

## Køen i YouTube Music (2.69)
Ny liste ble kjent igjen 2 av 2 ganger. En liste som tar slutt, ser lik ut som en lang liste som ruller. Navnet kan derfor bare vises trygt for lister startet fra Favorites.

## Google Maps ved rutestart (2.71)
Samme rute på 23 km, tre starter hver: stillstand over 0,1 s var 1,48 · 1,04 · 1,00 s med Automatic og 0,61 · 0,73 · 0,54 s med Day. Fargebyttet er en stor del av hakkingen. Androids nattmodus gjør ikke Maps mørkt (prøvd, satt tilbake).

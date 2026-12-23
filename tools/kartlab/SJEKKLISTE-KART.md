# Kartvinduet i bilen – høyst 15 minutter, parkert

Lab-versjon `3.11.0-beta-kartvindu`. Den skal aldri publiseres. Målingene leser bare; de endrer ingenting på skjermen.
Kjøres av koordinatoren. Bilen står stille med tenning på, telefonens hotspot på og Maps innlogget som vanlig.

Måling = `adb -s <skjerm> shell sh < tools/kartlab/bil-maal.sh >> bilokt-resultat/kartvindu.txt` (ca. 6 s, Git Bash).

## 0. Før noe installeres (1 min) – avgjør om resten er verdt det
`adb -s <skjerm> shell "pm list features | grep secondary; dumpsys package com.google.android.apps.maps | grep -m1 versionName"`
- [ ] Svaret skal inneholde `android.software.activities_on_secondary_displays`.
- **Mangler den: stopp her.** Vei 2 går ikke på denne skjermen, for egenskapen kan bare legges til i systemdelen, og den rører vi ikke.
- [ ] Skriv ned hvilken CarLink-versjon som står på nå, og ha dens APK klar på PC-en (se «Tilbake»).

## 1. Åpner og tegner Maps? (2 min)
- [ ] Ta måling **før**. Installer: `adb -s <skjerm> install -r -d CarLink-beta-kartvindu.apk`. Vent til hjemskjermen er oppe.
- [ ] Åpne «Map window trial» fra applisten (eller `adb -s <skjerm> shell am start -n no.carlink.launcher/no.carlink.KartLabActivity`).
- [ ] Kartet kommer i feltet til venstre, med runde hjørner og uten blink. Loggen: `helper: MAP-OK`, `display-created`, `first picture … ms`.
- [ ] Kommer det ikke: noter teksten på kortet, ta måling, trykk Close, gå til «Tilbake».

## 2. Trykk, størrelse og musepeker (4 min)
- [ ] Dra kartet, zoom med to fingre, trykk på et sted. Flyter det som i vanlig Maps?
- [ ] Trykk på kortet til høyre (ikke på en knapp): kartet skal ikke stoppe eller blinke.
- [ ] **Width** tre ganger (936 → 1888 → 1240). Kartet skal fylle feltet hver gang uten å starte på nytt.
- [ ] Joystick-musen: vises pekeren over kartet, treffer trykk riktig, og virker rulling?
- [ ] Ta måling **under**.

## 3. Rute og stemme (3 min)
- [ ] Trykk **Full Maps**, start en kort rute der, og hør at stemmen virker.
- [ ] Åpne «Map window trial» igjen: ruten skal fortsatt gå, nå i feltet. Bytt bredde én gang: ruten går videre.
- [ ] Trykk Maps' søkefelt i vinduet: hvor kommer tastaturet, og havner bokstavene i søket? (Går det ikke, er det greit – da åpner søk vanlig Maps.)
      Bytt så bredde én gang mens tastaturet er oppe. I emulatoren sluttet et annet søk (Settings) å svare da. Noter om Maps gjør det samme.

## 4. Ut igjen (2 min)
- [ ] **Hjem** fra hjemknappen/musen: CarLinks hjemskjerm. Åpne prøven igjen: kartet er tilbake.
- [ ] **Tilbake**: Maps får trykket først. Når Maps er på kartet, skal ett trykk føre til hjemskjermen etter ca. 1 s. Åpne prøven igjen.
- [ ] **Close**: hjemskjermen kommer, Maps ligger ikke igjen øverst. Ruten skal fortsatt snakke.
- [ ] Ta måling **etter**: bare én skjerm, ingen `MapHelper`, 0 wake locks.

## 5. Bilen selv (3 min) – åpne prøven igjen først
- [ ] Revers: kamerabildet kommer straks, og kartet er tilbake etterpå.
- [ ] Ring til telefonen: CarLinks anropsvindu vises over kartet og kan brukes.
- [ ] Tenning av, vent 30 s, på: CarLink starter som vanlig. Ta måling: én skjerm, ingen `MapHelper`, Maps ikke i fullskjerm.

## Tilbake
1. Installer versjonen som stod der: `adb -s <skjerm> install -r -d CarLink-bilskjerm.apk` (hentes før økten fra GitHub-utgivelsen `siste`).
   Innstillingene beholdes. Lab-versjonen har samme nummer som den publiserte, så skjermen tilbyr **ikke** tilbakebytte selv.
2. Sjekk versjonen i CarLinks innstillinger, og at «Map window trial» er borte fra applisten.

Prøven endrer ingen innstillinger på skjermen. Omstart av skjermen skal ikke trengs og gjøres ikke uten eierens ja.

# Utseendet «Showroom» (D7) – fasit for byggingen (PLAN 2.27)

Valgt og låst av eieren 25. des. 2026 («Behold D7 som den er», «Ja, lås det»). Ingenting er bygget eller prøvd på bilskjermen.
Flyttet fram av eieren samme dag: bygges nå på `bil-showroom` og tas med i bilturen for 3.11.0. Bildene og kilden ligger bare på PC-en: `bilokt-resultat/forslag/utseende/runde3/`
(prøvesider `D7-prov-menyen.html` og `D7-prov-hjemmeskjermen.html`, kilde i `kilde/`).

## Rammen
- Et valg i tillegg til dagens: Settings → Screen → Look: **Classic** (dagens, standard) eller **Showroom**. Valget vises først når alt er ferdig.
- Classic endres ikke av noe her. Nye ønsker under gjelder bare Showroom så lenge eieren ikke sier noe annet.
- Bare det valgte utseendet lastes i minnet. Alle dagens innstillinger virker i begge og er de samme lagrede valgene.
- Lexus-bildet i menyen og Lexus-logoen er ikke våre: aldri i repoet eller i appen. De lastes opp fra telefonen som dørbildene
  («Send to car» → `carimg` → `CarViews`). Det trengs to nye navn. Telefon og skjerm må begge ha den nye versjonen først: et ukjent
  navn lagres i dag som «side» og ville erstattet dørbildet. Uten bildene vises gulvet alene.

## Menyen, All apps, «What is wrong?» (bilder `D7-*`)
- Svevende ikoner uten fliser og rammer over et blankt, mørkt gulv, med lys og speiling under. Lexusen står under kategoriene.
- Trykk på en kategori: raden sklir opp og toner nesten ut i toppen, underkategoriene glir inn nedenfra og blir hovedlinjen. Tilbake går samme vei.
- Det musa holder over, blir større i stedet for å få ramme. «Light up the button» (Off/Low/Medium/High) styrer bare hvor sterkt det lyser.

## Vinduene (bilder `D7j-*`)
- Telefon, kontakter/tastatur, notifikasjoner, meldinger, samtale, meldingskort og dører ligger midt på skjermen som i dag, svarte og blanke, myk kant.
- Dempingen er lik på begge sider av vinduet. Fartsskiltet og farten dempes ikke. Meldingskortet demper ikke skjermen.
- «Phone menu: Full screen»: `D7v-telefon-full-screen`.

## Hjemmeskjermen (bilder `D7j-*`, `D7k-*`, `D7v-*`, `D7w-*`)
- Samme layout og størrelser som i dag. Ikonene øverst, All apps, favorittene og musikk-knappene får utseendet og vokser under musa
  (øverst 25 %, favoritter 17 %, pause 10 %). Naboer flytter seg ikke. Ingenting nytt beveger seg når musa er i ro.
- Navigasjonsikonet er et kart. Ingen speiling under forrige/pause/neste.
- Coveret som i dag (`ArtBackground.kt`): skarpt til høyre, forstørret og uskarpt over hele skjermen.
- **Cover dimming** 0–100 %, standard 30 %. Svart over bakgrunnen = 25 % + 50 % × verdien, over coveret til høyre = 40 % × verdien. 0 % = som i dag.
- Ingen musikk, eller en sang uten cover (etter 3 s): Lexus-logo på mørkt gulv til høyre, faste turkise farger. På pause blir coveret stående.
- På lyst cover ligger det myke, mørke felt bak ikonene, favorittene og farten.
- **Icon colours**: Colour eller White (lyset under blir også hvitt; applogoer og røde tall beholder fargen).
- **Icon background**: Soft dark eller Outline, uavhengig av valget for vær og spenning.
- «Battery and weather background» styrer også fartsskiltet og farten: Outline gir tynn, mørk kant og ikke noe felt. Navnet må nevne skiltet.
  Eieren vil beholde kanten tynn («Nei, behold»), selv om rød fart da er svakere på lyst cover (kontrast 1,6).
- Skiltet øverst til venstre: telefonstatusen flyttes mot skiltet med en tredel av den ledige plassen, høyst 40 punkter mer enn i dag.

## Byggedeler
(a) prøve på bilskjermen: glidning, toning og vekst, med lys og speiling som ferdige bilder; mål jevnhet og minne før resten bygges ·
(b) valget og bildene fra telefonen · (c) menyen · (d) markeringen, prøvd sammen med magneten · (e) All apps og «What is wrong?» ·
(f) notifikasjoner og meldinger · (g) telefon, samtale, dører, navigasjon · (h) hjemmeskjermen, målt mot dagens.
**Krav før det godkjennes:** hvert valg i Settings prøvd i Showroom, med bilde per valg i simuleringen.

## Ikke tegnet eller ikke avklart
- Menyen og vinduene med største tekst. Nylige apper. Kontakter, meldinger og notifikasjoner i full skjerm.
- Åpnet varsel med Remove/Hide er tegnet, men ikke godkjent særskilt.
- Bilskjermen, sollys og mørke, andre covere enn to, tresifret fartsgrense, grått skilt.

## Menysidene: forslag C (eieren valgte det 25. des. 2026)
Tegninger, bare på PC-en: `bilokt-resultat/forslag/menyer/C-*.png`. Gjelder bare Showroom. Fasiten for ryddighet er Joystick → Car buttons.
- **Alle flervalg blir en rolig rad:** tittel og forklaring til venstre, det som er valgt til høyre i kategoriens farge. Ingen fylte knapper på siden.
- **To muligheter** (tegnet ⇄): ett trykk bytter rett på raden.
- **Flere muligheter uten rekkefølge** (pil): et trykk åpner et vindu midt på skjermen med store linjer; den valgte har hake og farge.
- **Muligheter i rekkefølge** (prosent, minutter, størrelse): vinduet har én bred slider med alle verdiene over; et trykk på en verdi velger den.
- Av/på er bryter som før. Cover dimming og andre glidende verdier beholder dagens slider med − og +.
- Tilbake, Meny og et trykk utenfor lukker vinduet uten å endre noe. Et valg tar høyst ett trykk mer enn før.
- Største tekst: `C-storst-*.png`. Ingen kuttet tekst.
- **Flyttes fra Screen → Display til Screen → Look, i begge utseender (eierens ja 25. des.):** «Battery and weather» og «Battery, weather and sign background» (i Classic «Battery and weather background»), den siste ved siden av «Icon background». Lagrede valg beholdes.

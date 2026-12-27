package no.carlink

import kotlin.math.hypot

/**
 * Magneten «lys, ikke dra» (eier, 25. desember 2026): knappen nærmest prikken lyser når du bremser, og et trykk treffer den. Prikken flyttes aldri.
 * Uten Android – prøvd i LightMagnetTest på ekte joystickbevegelser fra bilen. Brukes bare på CarLinks hjemmeskjerm og menyer (JoyMouseService).
 *
 * Står prikken på en knapp, er det den. Ellers den nærmeste innen [UP] opp og ned og [SIDE] sidelengs (et halvt hakk på stikka).
 * Ingenting lages nytt per bilde. Alt skjer på én tråd.
 */
class LightMagnet {
    private var next = -1; private var nextAt = 0L    // det som er nærmest nå, og fra når
    private var boxes: List<SnapLogic.Box> = emptyList()
    private var was = -1; private var wasAt = 0L      // knappen som lyste før denne, og til når

    /** Knappen som lyser: nummer i lista som sist ble gitt til [frame], eller -1. */
    var lit = -1; private set

    /** Et bytte er på vei: bildene må gå til det er avgjort. */
    var pending = false; private set

    fun reset() { boxes = emptyList(); lit = -1; was = -1; next = -1; pending = false }

    /** Ett bilde med prikken på [x], [y]. [fast] = hånden er i fart: da lyser ingenting. */
    fun frame(now: Long, list: List<SnapLogic.Box>, x: Float, y: Float, fast: Boolean): Int {
        if (list !== boxes) { lit = same(list, lit); was = same(list, was); next = same(list, next); boxes = list }
        val want = if (fast) -1 else SnapLogic.pick(list, x, y, UP, UP / SIDE, lit)
        // Vei og hånd rister, og stikka glir når den trykkes ned: noe annet lyser først når det har vært nærmest i tre bilder
        // (ligger en annen knapp over stedet trykket ville gått, f.eks. de tre prikkene på en rad, lyser den nye med en gang: det gamle kan ikke treffes)
        if (want != lit && lit >= 0 && !fast && reaches(lit, x, y)) {
            if (!pending || want != next) { next = want; nextAt = now; pending = true }
            if (now - nextAt < STEADY_MS) return lit
        }
        pending = false
        if (want != lit) { if (lit >= 0) { was = lit; wasAt = now }; lit = want }
        return lit
    }

    /** Hva et trykk treffer: [button] i lista (-1 = ingen, det går der prikken står), [x], [y] = der trykket går. [dotX], [dotY] = der prikken står. */
    class Press(val button: Int, val x: Float, val y: Float, val dotX: Float, val dotY: Float) {
        /** Hvor langt ved siden av prikken trykket går fordi magneten avgjorde det. 0 = prikken sto på det selv. */
        fun beside(b: SnapLogic.Box?) = if (b == null || b.distance(dotX, dotY) == 0f) 0f else hypot(x - dotX, y - dotY)
    }

    /**
     * Trykk. [ax], [ay] = der prikken var før stikka glapp av trykket (PointerTrail.aimBefore), [x], [y] = der den er nå. Trykket treffer bare det som
     * lyser. Unntaket er når prikken selv står på noe annet: det gjelder hvis det lyste til like før, eller hvis ingenting lyser (du er i fart).
     */
    fun press(now: Long, ax: Float, ay: Float, x: Float, y: Float): Press {
        val u = SnapLogic.under(boxes, ax, ay)
        if (u < 0) return at(lit, ax, ay)
        if (u == lit || lit < 0 || u == was && now - wasAt < JUST_MS) return at(u, ax, ay)
        return at(lit, x, y)
    }
    private fun at(i: Int, x: Float, y: Float): Press {
        val b = boxes.getOrNull(i) ?: return Press(-1, x, y, x, y)
        // Litt innenfor kanten. Ligger det en annen knapp akkurat der, går trykket der prikken står
        val (lx, ly) = SnapLogic.land(b, x, y)
        return if (reaches(i, x, y)) Press(i, lx, ly, x, y) else Press(SnapLogic.under(boxes, x, y).let { if (it == i) i else -1 }, x, y, x, y)
    }

    /** Treffer et trykk på knapp [i] virkelig den, når prikken står på [x], [y]? */
    private fun reaches(i: Int, x: Float, y: Float): Boolean { val (lx, ly) = SnapLogic.land(boxes[i], x, y); return SnapLogic.under(boxes, lx, ly) == i }

    /** Den samme knappen i en ny liste. */
    private fun same(list: List<SnapLogic.Box>, i: Int): Int {
        val o = boxes.getOrNull(i) ?: return -1
        for (n in list.indices) { val b = list[n]; if (b.l == o.l && b.t == o.t && b.r == o.r && b.b == o.b) return n }
        return -1
    }

    companion object {
        const val UP = 36f
        const val SIDE = 95f
        /** Målt i LightMagnetTest: uten denne ventingen ga risting flere feil trykk enn i dag (5,9 mot 3,2 per 100 turer), med den omtrent like mange. */
        const val STEADY_MS = 45L
        /** Trykket flytter stikka litt. Så lenge etter et bytte gjelder det som lyste før (PointerTrail ser 40–60 ms tilbake, og meldingene kommer hvert 42.–63. ms). */
        const val JUST_MS = 110L
        /** Valget i innstillingene. Nytt navn: et lagret Glide eller Nearest («joyMagnet») leses aldri, og er av. */
        const val KEY = "joyLight"
    }
}

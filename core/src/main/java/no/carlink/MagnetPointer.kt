package no.carlink

/**
 * Den smarte magneten slik musa bruker den: valget fra innstillingene, og trykk, dra og slipp rundt [SmartMagnet]. Uten Android, prøvd i
 * MagnetPointerTest. Finnes bare når magneten er på – er den av, lages den ikke, og musa går som før.
 */
class MagnetPointer(val w: Float, val h: Float, val choice: Choice, private val work: Clock = Clock { System.nanoTime() }) {
    /** Prosessortiden til skjermtråden (ns): bare det magneten selv gjør, ikke ventingen når noe annet får prosessoren. */
    fun interface Clock { fun ns(): Long }

    /** Det som er valgt: måte (null = av) og styrke i prosent. */
    data class Choice(val way: SmartMagnet.Way?, val strength: Int) {
        val on get() = way != null
        /** Til loggen: «off», «Glide 25 %». */
        val label get() = if (way == null) "off" else "${if (way == SmartMagnet.Way.NEXT) "Glide" else "Nearest"} $strength %"
    }

    private val m = SmartMagnet(w, h, choice.way ?: SmartMagnet.Way.NEXT, SmartMagnet.Tune(choice.strength / 100f))
    val x get() = m.x
    val y get() = m.y
    /** Knappen som lyser og som et trykk treffer: nummer i lista som sist ble gitt til [frame], eller -1. */
    val target get() = m.target
    val landX get() = m.landX
    val landY get() = m.landY

    private var down = false
    private var dragging = false
    private var holdUntil = 0L
    private var release = false              // stikka har fjæret etter et trykk: regn på nytt derfra ved neste melding
    private var rawX = 0f; private var rawY = 0f

    /** Prikken settes på [atX], [atY] mens stikka står på [nx], [ny]: slått på midt i bruk, uten at prikken flytter seg. */
    fun startAt(now: Long, nx: Float, ny: Float, atX: Float, atY: Float) { m.startAt(now, nx, ny, atX, atY); rawX = nx; rawY = ny; release = false }

    /** Simuleringen: sett prikken her. */
    fun place(now: Long, nx: Float, ny: Float) { m.reset(); m.sample(now, nx, ny); rawX = nx; rawY = ny; release = false }

    /** Ny stilling fra bilen. Mens knappen er nede og rett etterpå er det bare trykket som flytter stikka: det teller ikke. */
    fun stick(now: Long, nx: Float, ny: Float) {
        val t0 = System.nanoTime(); val w0 = work.ns()
        if (!(down && !dragging) && now >= holdUntil) {
            if (release) { release = false; m.released(rawX, rawY) }
            m.sample(now, nx, ny)
        }
        rawX = nx; rawY = ny
        pending += work.ns() - w0; pendingClock += System.nanoTime() - t0
    }

    /** Ett bilde. Mens du drar, finnes det ingen knapper: da skal prikken bare følge hånden. */
    fun frame(now: Long, follow: Float, list: List<SnapLogic.Box>, stops: FloatArray) {
        val t0 = System.nanoTime(); val w0 = work.ns()
        m.stops = stops
        m.setTargets(if (dragging) NONE else list, now)
        m.frame(now, follow)
        val ns = pending + work.ns() - w0
        worstClock = maxOf(worstClock, pendingClock + System.nanoTime() - t0)
        pending = 0L; pendingClock = 0L; frames++; sum += ns; if (ns > SLOW_NS) slow++; if (ns > worst) { worst = ns; worstAt = frames }
    }

    /** Er det mer å tegne? Når stikka er i ro og prikken er framme, stopper bildene, og magneten bruker ingen prosessor. */
    fun moving(now: Long) = m.moving(now)

    /** Knappen trykkes ned. Gir nummeret på knappen trykket treffer (stedet er [landX], [landY]), eller -1. */
    fun press(now: Long): Int {
        val i = m.press(now)
        down = true; dragging = false; holdUntil = 0L; release = false
        return i
    }

    /** Trykket ble til å dra. Stikka sto på [fromX], [fromY] da knappen gikk ned; det den har flyttet seg siden, er starten på draget. */
    fun drag(now: Long, fromX: Float, fromY: Float) {
        if (!down || dragging) return
        dragging = true
        m.setTargets(NONE, now); m.released(fromX, fromY); m.drag(); m.sample(now, rawX, rawY)
    }

    /** Knappen slippes. Prikken står helt i ro til [until]. */
    fun release(until: Long) {
        if (!down) return
        if (dragging) m.drag()
        down = false; dragging = false; holdUntil = until; release = true
    }

    // ---- hva den koster
    private var pending = 0L
    private var pendingClock = 0L
    private var worstClock = 0L
    private var sum = 0L
    private var worst = 0L
    private var worstAt = 0
    private var slow = 0
    var frames = 0; private set

    /**
     * «N frames, avg 3 µs, most 40 µs (frame 1), 0 over 1 ms, most with waiting 90 µs», og begynner på nytt. Tom når ingenting er tegnet.
     * Alt er magnetens eget arbeid, unntatt det siste: det er tiden på klokka, også når noe annet hadde prosessoren.
     */
    fun cost(): String {
        if (frames == 0) return ""
        val s = "$frames frames, avg ${sum / frames / 1000} µs, most ${worst / 1000} µs (frame $worstAt), $slow over 1 ms, most with waiting ${worstClock / 1000} µs"
        frames = 0; sum = 0L; worst = 0L; worstAt = 0; slow = 0; worstClock = 0L
        return s
    }

    companion object {
        const val WAY = "joyMagnet"
        const val STRENGTH = "joyMagnetStrength"
        const val STRENGTH_DEFAULT = 25
        const val STRENGTH_MAX = 50
        const val STRENGTH_STEP = 5
        /** Kommer det ikke en ny knappeliste innen dette, er den gamle ikke til å stole på: da er ingen knapper kjent. */
        const val STALE_MS = 1500L
        private const val SLOW_NS = 1_000_000L
        private val NONE = emptyList<SnapLogic.Box>()

        /**
         * Ikke godkjent av eieren (25. desember: «de hopper agresivt til tider»): valget er skjult, og et lagret Glide eller Nearest er av til en
         * bedre utgave finnes. Bare simuleringen slår det på (ReceiverActivity, «smartmagnet»), og bare til CarLink stopper.
         */
        @Volatile var trial = false
        /** Det musa skal bruke nå. */
        fun inUse(way: Int, strength: Int) = choice(if (trial) way else 0, strength)

        /** Lagrede verdier → valg. Noe ukjent er av, og styrken holdes innenfor 0–50 i steg på 5. */
        fun choice(way: Int, strength: Int) = Choice(
            when (way) { 1 -> SmartMagnet.Way.NEXT; 2 -> SmartMagnet.Way.NEAREST; else -> null },
            (strength.coerceIn(0, STRENGTH_MAX) + STRENGTH_STEP / 2) / STRENGTH_STEP * STRENGTH_STEP)
    }
}

package no.carlink

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

/**
 * Menyen (Showroom og den nye i Classic) som en stabel av nivåer: 0 = kategoriene, så underkategoriene, innstillingene og til slutt valgene for én innstilling. [depth] er hvor dypt man er akkurat nå
 * (2,4 = på vei), og alt på skjermen regnes ut fra den. [goal] er der man skal, og knappene står alltid der de skal stå i [goal].
 * Et nytt trykk eller Tilbake mens det glir, gjør først glidningen ferdig, så trykket gjelder det som da vises.
 */
class MenuSlide {
    companion object {
        const val MS = 420L
        /** Trykkes en annen kategori i linjen øverst, kommer det nye innholdet inn så langt nedenfra. Linjen selv står stille. */
        const val SWITCH_RISE = 137f
        fun ease(t: Float) = if (t < 0.5f) 4 * t * t * t else 1 - (-2 * t + 2).pow(3) / 2
    }

    private val keys = ArrayList<Int>()
    /** Valgene som er tatt, nedover. Under en glidning tilbake er det siste fortsatt med (det tegnes til det er borte). */
    val path: List<Int> get() = keys
    var goal = 0; private set
    var depth = 0f; private set
    private var from = 0f
    /** Et annet valg i linjen øverst: dybden er den samme hele tiden, og bare innholdet under byttes. [t] = hvor langt det har kommet. */
    var switching = false; private set
    private var t = 1f
    val running get() = depth != goal.toFloat() || keys.size > goal || switching

    /** Innstillingen som står åpen med valgene sine (alltid det dypeste nivået), eller null. */
    var choice: PickState? = null; private set
    /** Går brukeren videre selv, skal menyen ikke gå tilbake av seg selv etterpå. */
    private fun leave() { choice?.leave(); choice = null }
    /** Et valg er tatt, og det er tid for å gå tilbake til innstillingene. */
    fun due(now: Long) = choice?.due(now) ?: false

    /** Rett til et sted, uten glidning. */
    fun jump(path: List<Int>) { leave(); keys.clear(); keys += path; goal = path.size; depth = goal.toFloat(); switching = false }

    /**
     * Trykk på [key] i linje [level]. Det som alt er valgt i linjen øverst = ett hakk tilbake. [opens] = det som åpnes, er valgene for en
     * innstilling. Gir false når ingenting skjer.
     */
    fun press(level: Int, key: Int, opens: PickState? = null): Boolean {
        finish()
        if (level < 0 || level > goal) return false
        leave()
        val above = level < goal
        if (above && keys[level] == key) { from = depth; goal--; return true }
        choice = opens
        while (keys.size > level) keys.removeAt(keys.lastIndex)
        keys += key
        goal = level + 1
        switching = above
        t = 0f
        from = if (above) goal.toFloat() else level.toFloat()
        depth = from
        return true
    }

    /** Valgene som er åpne, byttes ut med andre for den samme innstillingen (en liste til innenfor, eller tilbake fra den). Stedet i menyen er det samme. */
    fun swap(opens: PickState): Boolean {
        finish()
        if (choice == null) return false
        leave()
        choice = opens; switching = true
        t = 0f; from = goal.toFloat(); depth = from
        return true
    }

    /** Ett nivå opp. Gir false øverst (da skal menyen lukkes). */
    fun back(): Boolean {
        finish()
        if (goal == 0) return false
        leave()
        from = depth; goal--
        return true
    }

    /** [t] = hvor langt glidningen har kommet i tid, 0–1. */
    fun at(t: Float) { if (t >= 1f) finish() else { this.t = t.coerceAtLeast(0f); depth = from + (goal - from) * ease(this.t) } }

    fun finish() { switching = false; t = 1f; depth = goal.toFloat(); while (keys.size > goal) keys.removeAt(keys.lastIndex) }

    // ---- Hvor linje [level] er på vei, i forhold til hovedplassen. [rise] = så langt opp en linje går når den blir liggende øverst.
    fun y(level: Int, rise: Float, at: Float = depth): Float { val u = level - at; return if (u < 0) u * rise else u * 250f }
    /** Dybden for en linje som blir liggende øverst også når det kommer flere nivåer uten egen linje ([stays]). */
    fun depthOf(level: Int, stays: Boolean, at: Float = depth) = if (stays) min(at, level + 1f) else at
    /** Linjen: toner inn nedenfra, og helt ut når den er to nivåer over. */
    fun alpha(level: Int, at: Float = depth): Float { val u = level - at; return (if (u > 0) 1 - u * 1.25f else if (u < -1) 2 + u else 1f).coerceIn(0f, 1f) }
    /** Radene med innstillinger er borte før linjen har nådd toppen. */
    fun cardsAlpha(level: Int): Float { val u = level - depth; return (if (u < 0) 1 + u * 2.2f else 1 - u * 1.25f).coerceIn(0f, 1f) }

    // ---- Byttet: det gamle er borte før det nye er helt framme
    fun oldAlpha() = if (switching) (1 - t / 0.35f).coerceIn(0f, 1f) else 0f
    fun newAlpha() = if (switching) ((t - 0.3f) / 0.45f).coerceIn(0f, 1f) else 1f
    fun newY() = if (switching) SWITCH_RISE * (1 - t).pow(3) else 0f
    /** Streken under navnet, på vei fra det gamle valget (0) til det nye (1). */
    fun underline() = if (switching) ease(t) else 1f

    /** Hvor langt det over listen er rullet: [of] = hvor langt siden på hvert nivå er rullet, [gone] = det samme for den som byttes ut. Jevnt fra side til side. */
    fun scrolled(of: (Int) -> Float, gone: Float): Float {
        var s = gone * (1 - underline())
        for (l in 0..keys.size) { val y = of(l); if (y != 0f) s += y * if (switching) (if (l == goal) underline() else 0f) else (1 - abs(depth - l)).coerceIn(0f, 1f) }
        return s
    }

    // ---- Menyen mot høyre (Classic): som over, men linjene ligger ved siden av hverandre
    /** Hvor langt linjen på [level] er kommet fra hovedplassen (0) til den smale plassen (1). */
    fun passed(level: Int) = (depth - level).coerceIn(0f, 1f)
    /** Kolonnen med de andre innstillingene på siden: vises først når den er framme på den smale plassen. */
    fun columnAlpha(level: Int) = alpha(level) * ((passed(level) - 0.42f) / 0.45f).coerceIn(0f, 1f)
    /** Streken dempes mens den flytter seg over navnene. */
    fun streakAlpha() = if (switching) 1 - 0.8f * kotlin.math.sin(Math.PI.toFloat() * underline()) else 1f

    fun carAlpha() = (1 - depth * 3.2f).coerceIn(0f, 1f)
    fun crumbAlpha(i: Int) = (1 - abs(i - depth) * 6).coerceIn(0f, 1f)
}

/** Hvilken knapp ruta fra musa ([l] [t] [r] [b]) er. Rutene er de samme, men kan være et par punkter avrundet. */
object HotPick {
    fun same(a: IntArray, l: Int, t: Int, r: Int, b: Int, slack: Int = 3) =
        abs(a[0] - l) <= slack && abs(a[1] - t) <= slack && abs(a[2] - r) <= slack && abs(a[3] - b) <= slack
    /** Samme midte, men litt større eller mindre (høyst halvannen gang). */
    fun resized(a: IntArray, l: Int, t: Int, r: Int, b: Int): Boolean {
        val w = a[2] - a[0]; val h = a[3] - a[1]
        return abs(a[0] + a[2] - l - r) <= 8 && abs(a[1] + a[3] - t - b) <= 8 && w * 2 <= (r - l) * 3 && (r - l) * 2 <= w * 3 && h * 2 <= (b - t) * 3 && (b - t) * 2 <= h * 3
    }
}

/** Hvor jevnt én glidning gikk, til loggen: Androids egne tider for bildene som ble tegnet imens. */
class SlideFrames(private val what: String, private val startMs: Long, private val builtMs: Long = 0) {
    private var lastVsync = Long.MIN_VALUE; private var parts: LongArray? = null
    @Volatile private var endMs = Long.MAX_VALUE
    private var count = 0; private var late = 0; private var slow = 0; private var longest = 0L; private var longestNo = 0

    fun end(ms: Long) { endMs = ms }

    /**
     * [vsyncMs] = da bildet skulle begynt, [totalMs] = til det var ferdig, [parts] = hva tiden gikk til ([PARTS]). Bilder utenfor glidningen
     * telles ikke, og heller ikke et bilde som meldes to ganger (Android 14 gjør det).
     */
    @Synchronized fun add(vsyncMs: Long, totalMs: Long, parts: LongArray? = null) {
        if (vsyncMs < startMs - 17 || vsyncMs > endMs || vsyncMs == lastVsync) return
        lastVsync = vsyncMs
        count++
        if (totalMs > LATE_MS) late++
        if (totalMs > SLOW_MS) slow++
        if (totalMs > longest) { longest = totalMs; longestNo = count; this.parts = parts }
    }

    /** «drawn in …» = den nye siden tegnet ferdig før glidningen begynte. */
    @Synchronized fun line() = "menu glide $what: drawn in $builtMs ms, $count pictures in ${endMs - startMs} ms, longest $longest ms (no. $longestNo" +
        (parts?.let { p -> ": " + PARTS.indices.joinToString(", ") { "${PARTS[it]} ${p.getOrElse(it) { 0 }}" } } ?: "") + "), " +
        "$late late (over $LATE_MS ms), $slow over $SLOW_MS ms"

    companion object { const val LATE_MS = 17L; const val SLOW_MS = 34L
        /** Android sine egne deler av et bilde, i rekkefølgen de skjer. */
        val PARTS = listOf("wait", "layout", "draw", "upload", "gpu")
    }
}

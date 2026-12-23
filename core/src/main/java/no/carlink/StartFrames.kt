package no.carlink

/**
 * Hvor jevne de første [windowMs] etter at hjemmeskjermen åpnes er: antall bilder, trege bilder, det verste, og tapt tid
 * (alt over 17 ms per bilde lagt sammen). Tallene før og etter en endring av oppstarten sammenlignes. Testet i StartFramesTest.
 * [slowest] sier hva tiden gikk til i de første trege bildene, og [firstShownAt] når det aller første var ferdig tegnet.
 */
class StartFrames(private val windowMs: Long = 5_000) {
    private var t0 = -1L
    private var n = 0
    private var slow = 0
    private var worst = 0L
    private var lost = 0L
    private val lines = ArrayList<String>()

    /** Når det første bildet var ferdig tegnet og levert til skjermen (samme klokke som [begin]), eller -1. */
    @get:Synchronized var firstShownAt = -1L
        private set

    @Synchronized fun begin(now: Long) { t0 = now; n = 0; slow = 0; worst = 0; lost = 0; firstShownAt = -1; lines.clear() }

    /** [doneAt]: når bildet var levert (regnet ut fra Androids egne tall, ikke når meldingen om det kom). [stages]: del → ms. */
    @Synchronized fun add(now: Long, ms: Long, doneAt: Long = now, stages: List<Pair<String, Long>> = emptyList()) {
        if (t0 < 0 || now - t0 > windowMs) return
        n++
        if (firstShownAt < 0) firstShownAt = doneAt
        if (ms > 34) {
            slow++
            if (lines.size < MAX_LINES && stages.isNotEmpty()) lines += "#$n ready ${doneAt - t0} ms after opening, took $ms ms: " +
                stages.filter { it.second >= 3 }.sortedByDescending { it.second }.joinToString(", ") { "${it.first} ${it.second}" }
        }
        if (ms > worst) worst = ms
        if (ms > 17) lost += ms - 17
    }

    @Synchronized fun summary() = "first ${windowMs / 1000} s: $n pictures, $slow slow (>34 ms), worst $worst ms, $lost ms lost"

    /** De første trege bildene, ett per linje. */
    @Synchronized fun slowest(): List<String> = lines.toList()

    private companion object { const val MAX_LINES = 8 }
}

/** Stegene mens hjemmeskjermen åpnes: tiden fra forrige merke til dette. Bare det første av hvert navn teller. Testet i StartFramesTest. */
class StartSteps {
    private val marks = LinkedHashMap<String, Long>()

    @Synchronized fun mark(name: String, now: Long) { if (name !in marks) marks[name] = now }

    /** «base window 20 · views 130 ms»: det første merket er bare startpunktet. */
    @Synchronized fun summary(): String {
        var prev = -1L
        val parts = marks.mapNotNull { (n, t) -> val d = t - prev; val first = prev < 0; prev = t; if (first) null else "$n $d" }
        return if (parts.isEmpty()) "" else parts.joinToString(" · ") + " ms"
    }
}

/** Jobbene på skjermtråden rett etter åpningen, lagt sammen etter hva slags jobb det er. Bare de på minst [minMs]. */
class StartTasks(private val minMs: Long = 8) {
    private val sums = HashMap<String, LongArray>()

    @Synchronized fun add(dispatching: String, ms: Long) {
        if (ms < minMs) return
        val s = sums.getOrPut(label(dispatching)) { LongArray(2) }
        s[0]++; s[1] += ms
    }

    @Synchronized fun summary(): String = sums.entries.sortedByDescending { it.value[1] }.take(6)
        .joinToString(" · ") { "${it.key} ${it.value[1]} ms (${it.value[0]})" }

    companion object {
        /** «>>>>> Dispatching to Handler (a.b.C) {1f} d.E@2a: 0» → «a.b.C d.E». */
        fun label(s: String): String = s.substringAfter("Dispatching to ").replace(Regex("""\{[0-9a-f]+\}"""), "")
            .replace(Regex("""@[0-9a-f]+"""), "").replace("Handler (", "").replace(")", "").replace(" null:", "")
            .replace(Regex("""\s+"""), " ").trim().removeSuffix(": 0").take(110)
    }
}

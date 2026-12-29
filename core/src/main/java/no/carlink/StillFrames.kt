package no.carlink

/**
 * Bildene menyen tegner mens den er åpen og ikke glir (musa går over valgene, en bryter slås om), til loggen: hvor mange, hvor mange som var sene,
 * og hva de gjennomsnittlig kostet. Glidningene har sin egen linje ([SlideFrames]). Tidene er Androids egne.
 */
class StillFrames(openedMs: Long) {
    companion object { /** Menyen toner inn, og siden er ny. */ const val SETTLE_MS = 500L }
    private var from = openedMs + SETTLE_MS
    /** De siste periodene som ikke telles: målingene kommer litt etter bildene. */
    private val away = ArrayDeque<LongArray>()
    private var stillMs = 0L
    private var since = from
    private var gliding = false
    private var endMs = Long.MAX_VALUE
    private var lastVsync = Long.MIN_VALUE
    private var count = 0; private var late = 0; private var slow = 0; private var longest = 0L
    private var longestParts = LongArray(0)
    private val sum = LongArray(SlideFrames.PARTS.size)

    @Synchronized fun glides(on: Boolean, ms: Long) {
        if (on == gliding) return
        gliding = on
        if (on) { stillMs += (ms - since).coerceAtLeast(0); away.addLast(longArrayOf(ms, Long.MAX_VALUE)); if (away.size > 8) away.removeFirst() }
        else { away.last()[1] = ms; since = maxOf(from, ms) }
    }
    /** Menyen er lukket (åpnes den igjen, begynner en ny telling). */
    val ended @Synchronized get() = endMs != Long.MAX_VALUE
    @Synchronized fun end(ms: Long) { if (endMs != Long.MAX_VALUE) return; if (!gliding) stillMs += (ms - since).coerceAtLeast(0); endMs = ms }

    /** [parts] i mikrosekunder, i rekkefølgen til [SlideFrames.PARTS]. Listen kan brukes om igjen etterpå. */
    @Synchronized fun add(vsyncMs: Long, totalMs: Long, parts: LongArray) {
        if (vsyncMs < from || vsyncMs > endMs || vsyncMs == lastVsync || away.any { vsyncMs >= it[0] - 17 && vsyncMs <= it[1] }) return
        lastVsync = vsyncMs
        count++
        if (totalMs > SlideFrames.LATE_MS) late++
        if (totalMs > SlideFrames.SLOW_MS) slow++
        if (totalMs > longest) { longest = totalMs; longestParts = parts.copyOf() }
        for (i in sum.indices) sum[i] += parts.getOrElse(i) { 0 }
    }

    /** null når ingenting ble tegnet. */
    @Synchronized fun line(): String? = if (count == 0) null else "menu standing still: $count pictures in ${stillMs / 1000} s, $late late (over ${SlideFrames.LATE_MS} ms), $slow over ${SlideFrames.SLOW_MS} ms, " +
        "on average ${SlideFrames.PARTS.indices.joinToString(", ") { "${SlideFrames.PARTS[it]} ${tenths(sum[it] / count)}" }} ms, longest $longest ms (" +
        SlideFrames.PARTS.indices.joinToString(", ") { "${SlideFrames.PARTS[it]} ${longestParts.getOrElse(it) { 0 } / 1000}" } + ")"
    private fun tenths(us: Long) = "${us / 1000}.${us % 1000 / 100}"
}

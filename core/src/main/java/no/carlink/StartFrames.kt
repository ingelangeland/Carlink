package no.carlink

/**
 * Hvor jevne de første [windowMs] etter at hjemmeskjermen åpnes er: antall bilder, trege bilder, det verste, og tapt tid
 * (alt over 17 ms per bilde lagt sammen). Tallene før og etter en endring av oppstarten sammenlignes. Testet i StartFramesTest.
 */
class StartFrames(private val windowMs: Long = 5_000) {
    private var t0 = -1L
    private var n = 0
    private var slow = 0
    private var worst = 0L
    private var lost = 0L

    @Synchronized fun begin(now: Long) { t0 = now; n = 0; slow = 0; worst = 0; lost = 0 }

    @Synchronized fun add(now: Long, ms: Long) {
        if (t0 < 0 || now - t0 > windowMs) return
        n++
        if (ms > 34) slow++
        if (ms > worst) worst = ms
        if (ms > 17) lost += ms - 17
    }

    @Synchronized fun summary() = "first ${windowMs / 1000} s: $n pictures, $slow slow (>34 ms), worst $worst ms, $lost ms lost"
}

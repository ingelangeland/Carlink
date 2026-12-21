package no.carlink

import no.carlink.NetReady.Do
import org.junit.Assert.assertEquals
import org.junit.Test

class NetReadyTest {
    private fun next(waited: Long, android: Boolean = false, own: Boolean = false, playing: Boolean = false, early: Boolean = false,
                     sinceEarly: Long = 1_000_000, minWait: Long = 3500) = NetReady.next(waited, minWait, android, own, playing, early, sinceEarly)

    @Test fun withoutTheOwnCheckItIsExactlyAsBefore() {
        assertEquals(Do.WAIT, next(1000, android = true))      // appen får tid til å våkne
        assertEquals(Do.GO, next(3500, android = true))
        assertEquals(Do.GO, next(0, android = true, minWait = 0))
        assertEquals(Do.WAIT, next(60_000))
        assertEquals(Do.WAIT, next(120_000))
        assertEquals(Do.GO, next(120_001))
    }

    @Test fun ownCheckOnlyGivesGentlePlayEveryThreeSeconds() {
        assertEquals(Do.WAIT, next(1000, own = true))
        assertEquals(Do.EARLY, next(3500, own = true))
        assertEquals(Do.WAIT, next(4500, own = true, early = true, sinceEarly = 1000))
        assertEquals(Do.EARLY, next(6500, own = true, early = true, sinceEarly = 3000))
        assertEquals(Do.GO, next(7500, own = true, early = true, sinceEarly = 1000, android = true))
    }

    @Test fun finishedAsSoonAsItPlays() {
        assertEquals(Do.GO, next(5000, own = true, playing = true, early = true, sinceEarly = 1000))
        assertEquals(Do.WAIT, next(5000, own = true, playing = true))   // spilte uten oss: som før, vent på Android
    }

    /** Turen 22. desember 00:26:55: nettet virket etter ~20 s, Android sa fra etter 51 s. */
    @Test fun theDriveOf22December() {
        val done = ArrayList<Pair<Long, Do>>(); var last = -1_000_000L; var early = false
        for (s in 0L..60L) {
            val t = s * 1000
            when (val d = NetReady.next(t, 3500, android = s >= 51, own = s >= 21, playing = early && s >= 24, early = early, sinceEarly = t - last)) {
                Do.WAIT -> Unit
                Do.EARLY -> { done += s to d; last = t; early = true }
                Do.GO -> { done += s to d; break }
            }
        }
        assertEquals(listOf(21L to Do.EARLY, 24L to Do.GO), done)
    }
}

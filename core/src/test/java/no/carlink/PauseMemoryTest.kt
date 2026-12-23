package no.carlink

import no.carlink.PauseMemory.Mark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Musikk eieren har satt på pause, skal ikke starte når CarLink starter på nytt (sett 23. desember 2026 kl. 13:14:21). */
class PauseMemoryTest {
    private val now = 88_560_000L   // skjermen hadde gått i 1476 minutter
    private fun mark(playing: Boolean = false, pausedAt: Long = now - 60_000, byCar: Boolean = false, carOff: Boolean = false) =
        PauseMemory.mark(playing, pausedAt, byCar, carOff, now, 7)

    @Test fun ownPauseIsRemembered() {
        val m = mark()
        assertEquals(Mark(now - 60_000, now, 7), m)
        assertTrue(PauseMemory.stillPaused(m, carWasOff = false, now = now + 28_000, boot = 7))   // omstart etter 28 s
    }
    @Test fun otherPausesAreNotRemembered() {
        assertNull(mark(playing = true))
        assertNull(mark(pausedAt = 0))
        assertNull(mark(byCar = true))                       // samtale, lyd av eller bilens eget system
        assertNull(mark(carOff = true))
        assertNull(mark(pausedAt = now - 9_999))             // kan være bilskjermens pause når bilen slås av
        assertEquals(now - 10_000, mark(pausedAt = now - 10_000)?.pausedAt)
    }
    @Test fun pauseAtCarOffIsNotTheOwners() {
        assertTrue(PauseMemory.atCarOff(now + 3_000, now))     // skjermen pauset like etter at bilen ble slått av
        assertTrue(PauseMemory.atCarOff(now - 5_000, now))     // samme grense som regelen når bilen slås av
        assertFalse(PauseMemory.atCarOff(now - 5_001, now))
        assertFalse(PauseMemory.atCarOff(now + 60_001, now))   // pauset lenge etter: det var eieren
        assertFalse(PauseMemory.atCarOff(10_000, 0))           // bilen har ikke vært av siden CarLink startet
    }
    @Test fun carStartIsAsBefore() {
        val m = mark()
        assertFalse(PauseMemory.stillPaused(null, false, now, 7))
        assertFalse(PauseMemory.stillPaused(m, true, now + 5_000, 7))      // bilen har vært av
        assertFalse(PauseMemory.stillPaused(m, false, now + 5_000, 8))     // skjermen har startet på nytt
        assertFalse(PauseMemory.stillPaused(m, false, 30_000, 7))          // oppetiden begynte på nytt
        assertTrue(PauseMemory.stillPaused(m, false, now + 90_000, 7))
        assertFalse(PauseMemory.stillPaused(m, false, now + 90_001, 7))    // strømmen var borte lenger enn en omstart
    }
    @Test fun brokenMarkIsIgnored() {
        assertFalse(PauseMemory.stillPaused(Mark(0, now, 7), false, now, 7))
        assertFalse(PauseMemory.stillPaused(Mark(now, now - 1, 7), false, now, 7))
    }
}

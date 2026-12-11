package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

/** «Sist snakket» i samtalevinduet. */
class CallerInfoTest {
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int) = Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, min) }.timeInMillis
    private val now = at(2026, 12, 11, 0, 30)

    @Test fun dager() {
        assertEquals("today 00:10", CallerInfo.whenText(at(2026, 12, 11, 0, 10), now))
        assertEquals("yesterday 23:50", CallerInfo.whenText(at(2026, 12, 10, 23, 50), now))
        assertEquals("Sunday 18:40", CallerInfo.whenText(at(2026, 12, 6, 18, 40), now))
        assertEquals("3 December", CallerInfo.whenText(at(2026, 12, 3, 12, 0), now))
        assertEquals("3 December 2025", CallerInfo.whenText(at(2025, 12, 3, 12, 0), now))
    }
}

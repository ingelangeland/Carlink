package no.carlink.diagnose

import no.carlink.diagnose.BatteryLogic.Level
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryTest {
    private val t0 = 1_796_000_000L
    private val day = 86_400L

    /** Én kjøretur: [rest] = de første målingene før ladingen, så 20 målinger på 13,8 V. */
    private fun drive(at: Long, vararg rest: Int) =
        (rest.toList() + List(20) { 138 }).mapIndexed { i, v -> "${at + i * 20} $v" }

    @Test fun readsAndSkipsRubbish() {
        val r = BatteryLogic.parse(listOf("current_uid 10082", "", "${t0 + 40} 138", "$t0 124", "${t0 + 1} 124", "$t0 999", "(root not available)"))
        assertEquals(listOf(124, 138), r.map { it.v })
    }

    @Test fun findsStartsAndParkingTime() {
        val s = BatteryLogic.starts(BatteryLogic.parse(drive(t0, 125) + drive(t0 + day, 126)))
        assertEquals(2, s.size)
        assertNull(s[0].parkedMin)
        assertEquals((day - 400) / 60, s[1].parkedMin)
        assertEquals(126, s[1].first)
        assertTrue(s[1].resting)
    }

    @Test fun straightToReadyDoesNotCount() {
        val lines = (0..5).flatMap { drive(t0 + it * day) }
        val x = BatteryLogic.analyse(BatteryLogic.parse(lines), t0 + 6 * day)
        assertEquals(Level.UNKNOWN, x.verdict.level)
        assertEquals(138.0, x.chargeMedian!!, 0.01)
        assertEquals(Level.GOOD, x.charging.level)
    }

    @Test fun verdicts() {
        fun level(v: Int) = BatteryLogic.analyse(BatteryLogic.parse((0..5).flatMap { drive(t0 + it * day, v, v) }), t0 + 6 * day).verdict.level
        assertEquals(Level.GOOD, level(127)); assertEquals(Level.WATCH, level(123)); assertEquals(Level.WEAK, level(119))
    }

    @Test fun shortStopIsNotResting() {
        val x = BatteryLogic.starts(BatteryLogic.parse(drive(t0, 127) + drive(t0 + 3600, 127)))
        assertTrue(!x[1].resting)
    }

    @Test fun fallingTrendIsNoticed() {
        val lines = (0..19).flatMap { drive(t0 + it * 4 * day, 130 - it / 5) }
        val x = BatteryLogic.analyse(BatteryLogic.parse(lines), t0 + 78 * day)
        assertEquals(Level.WATCH, x.verdict.level)
        assertTrue(x.trend!! <= -3)
    }
}

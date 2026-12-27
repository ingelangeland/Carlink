package no.carlink

import no.carlink.ScrollQueue.Swipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthSwipeTest {
    private val tall = 720

    /** Sveipet slik JoyMouseService.scrollAtDot lager det: der musa står, 220 ms, og holdt unna kantene. Gir skiftene underveis. */
    private fun MonthSwipe.button(up: Boolean, y: Float, at: Long, share: Float = 0.3f): List<Int> {
        val m = tall * 0.14f; val start = y.coerceIn(m, tall - m)
        val end = (if (up) start + tall * share else start - tall * share).coerceIn(m / 2, tall - m / 2)
        down(900f, start)
        return (10..220 step 10).mapNotNull { move(900f, start + (end - start) * it / 220f, at + it, tall) }.filter { it != 0 }
    }

    @Test fun oneSwipeIsOneMonthWhereverTheMouseIs() {
        for (y in 0..719 step 7) { val s = MonthSwipe()
            assertEquals("down at $y", listOf(1), s.button(false, y.toFloat(), 10_000)); assertEquals("up at $y", listOf(-1), s.button(true, y.toFloat(), 12_000)) }
    }
    @Test fun aPressIsNotASwipe() {
        val s = MonthSwipe(); s.down(900f, 300f)
        assertNull(s.move(900f, 300f, 10_010, tall)); assertNull(s.move(910f, 325f, 10_050, tall)); assertNull(s.move(935f, 300f, 10_090, tall))
    }
    @Test fun slantedAndSidewaysChangesNothingButIsNoPressEither() {
        for ((dx, dy) in listOf(60f to 0f, -60f to 5f, 40f to 40f, 40f to -70f)) { val s = MonthSwipe(); s.down(900f, 300f)
            assertEquals(0, s.move(900f + dx, 300f + dy, 10_100, tall)); assertEquals("ikke etterpå heller", 0, s.move(900f + dx, 300f + dy - 300f, 10_200, tall)) }
        val s = MonthSwipe(); s.down(900f, 300f); assertEquals(1, s.move(920f, 240f, 10_100, tall))
    }
    @Test fun beforeAnythingIsTouchedNothingHappens() { assertEquals(0, MonthSwipe().move(900f, 0f, 10_000, tall)) }

    @Test fun tenCalmPressesAreTenMonths() {
        for (gap in listOf(300L, 400L, 700L)) { val s = MonthSwipe(); assertEquals("$gap ms", 10, (0 until 10).sumOf { s.button(false, 360f, 10_000 + it * gap).size }) }
    }
    @Test fun theOtherWayGoesAtOnce() {
        val s = MonthSwipe(); assertEquals(listOf(1), s.button(false, 360f, 10_000)); assertEquals(listOf(-1), s.button(true, 360f, 10_235)); assertEquals(listOf(1), s.button(false, 360f, 10_470))
    }

    /** Knappen holdt i 5 s, med tidene i JoyMouseService.holdRun og køen i ScrollQueue: aldri så fort at måneden ikke rekker å bli lest. */
    @Test fun heldButtonGoesCalmly() {
        val q = ScrollQueue(); val s = MonthSwipe(); val shifts = ArrayList<Long>(); var end = -1L
        fun go(w: Swipe, t: Long) { if (s.button(w.up, 360f, t, w.share).isNotEmpty()) shifts += t; end = t + 232 }
        fun until(t: Long) { while (end in 0..t) { val at = end; end = -1; q.finished(true, at)?.let { go(it, at) } } }
        q.ask(Swipe(false, 0.3f), 10_000)?.let { go(it, 10_000) }
        var t = 10_420L; var n = 0
        while (t < 15_000) { until(t); n++; val k = (n / 6f).coerceAtMost(1f); val w = Swipe(false, 0.3f + 0.12f * k, hold = true); q.ask(w, t)?.let { go(it, t) }; t += (320 - 90 * k).toLong() }
        q.released(); until(20_000)
        val gaps = shifts.zipWithNext { a, b -> b - a }
        assertTrue("$gaps", gaps.all { it >= MonthSwipe.GAP_MS } && gaps.drop(2).all { it >= 450 }); assertTrue("${shifts.size}", shifts.size in 9..12)
    }

    @Test fun decemberToJanuaryAndBack() {
        val s = MonthSwipe(); var month = CalendarRules.day(2026, 12, 1)
        s.button(false, 360f, 10_000).forEach { month = CalendarRules.month(month, it) }; assertEquals(CalendarRules.day(2027, 1, 1), month)
        s.button(true, 360f, 11_000).forEach { month = CalendarRules.month(month, it) }; assertEquals(CalendarRules.day(2026, 12, 1), month)
    }
}

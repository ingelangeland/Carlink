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
        for (gap in listOf(350L, 400L, 700L)) { val s = MonthSwipe(); assertEquals("$gap ms", 10, (0 until 10).sumOf { s.button(false, 360f, 10_000 + it * gap).size }) }
    }
    /** Trykkene gjennom den ekte køen. Gir hvor mange sveip køen sendte, og når måneden skiftet. */
    private fun queued(asks: List<Pair<Long, Swipe>>, answer: Long = 232, released: Long = Long.MAX_VALUE): Pair<Int, List<Long>> {
        val q = ScrollQueue(); val s = MonthSwipe(); val shifts = ArrayList<Long>(); var end = -1L; var sent = 0; var let = false
        fun go(w: Swipe, t: Long) { sent++; if (s.button(w.up, 360f, t, w.share).isNotEmpty()) shifts += t; end = t + answer }
        fun until(t: Long) { while (end in 0..t) { val at = end; end = -1; if (at > released && !let) { let = true; q.released() }; q.finished(true, at)?.let { go(it, at) } } }
        for ((t, w) in asks) { until(t); q.ask(w, t)?.let { go(it, t) } }
        until(Long.MAX_VALUE - 1000); return sent to shifts
    }
    private fun presses(n: Int, gap: Long, up: Boolean = false) = List(n) { 10_000 + it * gap to Swipe(up, 0.3f) }

    @Test fun sixQuickPressesLoseNoneOfTheSwipes() {
        for (gap in listOf(100L, 170L, 232L, 250L, 300L)) for (up in listOf(false, true)) { val (sent, shifts) = queued(presses(6, gap, up)); assertEquals("$gap ms", sent, shifts.size); if (gap >= 232) assertEquals(6, sent) }
    }
    @Test fun afterAPauseTheRowStartsAgain() {
        val s = MonthSwipe(); fun at(t: Long) = s.button(false, 360f, t).size
        for (i in 0 until 6) assertEquals("nr. $i", 1, at(10_000 + i * 232L))                    // det siste 11 160
        assertEquals("det sjuende kom for fort", 0, at(11_392)); assertEquals(1, at(11_624)); assertEquals(0, at(11_856))
        // 350 ms etter det avviste sveipet: ny rekke, seks raske igjen. Litt før: fortsatt samme rekke
        for (i in 0 until 6) assertEquals("ny nr. $i", 1, at(12_206 + i * 232L)); assertEquals(0, at(13_598)); assertEquals(1, at(13_940)); assertEquals(0, at(14_280))
    }
    /** Avviste sveip teller ikke blant de seks, og flytter ikke grensen: måneden skifter så snart det har gått lenge nok siden forrige skift. */
    @Test fun aRefusedSwipeNeitherCountsNorMovesTheLimit() {
        val s = MonthSwipe(); fun at(t: Long) = s.button(false, 360f, t).size
        assertEquals(1, at(10_000)); for (i in 1..3) assertEquals(0, at(10_000 + i * 50L)); assertEquals(1, at(10_200))
        for (i in 2..5) assertEquals("nr. $i", 1, at(10_000 + i * 200L)); assertEquals(0, at(11_200)); assertEquals(0, at(11_400)); assertEquals(1, at(11_450))
    }
    @Test fun theOtherWayGoesAtOnce() {
        val s = MonthSwipe(); assertEquals(listOf(1), s.button(false, 360f, 10_000)); assertEquals(listOf(-1), s.button(true, 360f, 10_100)); assertEquals(listOf(1), s.button(false, 360f, 10_200))
        // Også midt i en holdt knapp
        val h = MonthSwipe(); repeat(9) { h.button(false, 360f, 20_000 + it * 232L) }; assertEquals(listOf(-1), h.button(true, 360f, 20_000 + 9 * 232L))
    }

    /** Knappen holdt i 5 s, med tidene i JoyMouseService.holdRun: rolig når farten er kommet opp, og aldri fort igjen, uansett hvor fort Android svarer. */
    @Test fun heldButtonGoesCalmly() {
        val asks = ArrayList<Pair<Long, Swipe>>(); asks += 10_000L to Swipe(false, 0.3f); var t = 10_420L; var n = 0
        while (t < 15_000) { n++; val k = (n / 6f).coerceAtMost(1f); asks += t to Swipe(false, 0.3f + 0.12f * k, hold = true); t += (320 - 90 * k).toLong() }
        for (answer in 221L..260L) { val shifts = queued(asks, answer, 15_000).second
            // Det første skiftet er trykket. Etter 0,42 s kommer holdet: seks skift, og fra det sjuende er det rolig
            val calm = shifts.drop(6).zipWithNext { a, b -> b - a }
            assertTrue("$answer: $calm", calm.size >= 5 && calm.all { it in 450..740 }); assertTrue("${shifts.size}", shifts.size in 11..14) }
    }

    @Test fun decemberToJanuaryAndBack() {
        val s = MonthSwipe(); var month = CalendarRules.day(2026, 12, 1)
        s.button(false, 360f, 10_000).forEach { month = CalendarRules.month(month, it) }; assertEquals(CalendarRules.day(2027, 1, 1), month)
        s.button(true, 360f, 11_000).forEach { month = CalendarRules.month(month, it) }; assertEquals(CalendarRules.day(2026, 12, 1), month)
    }
}

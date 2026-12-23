package no.carlink

import no.carlink.ScrollQueue.Swipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollQueueTest {
    private val down = Swipe(false, 0.3f); private val up = Swipe(true, 0.3f)

    @Test fun oneCalmPressGoesAtOnceAndNothingFollows() {
        val q = ScrollQueue(); assertEquals(down, q.ask(down, 1000)); assertNull(q.finished(true, 1225)); assertTrue(q.idle()); assertNull(q.summary())
    }
    @Test fun aPressDuringASwipeWaitsAndThenGoes() {
        val q = ScrollQueue(); q.ask(down, 1000); assertNull(q.ask(down, 1170)); assertEquals(down, q.finished(true, 1225)); assertNull(q.finished(true, 1450))
    }
    @Test fun onlyOneWaitsAndTheLastDirectionCounts() {
        val q = ScrollQueue(); q.ask(down, 1000); q.ask(down, 1050); q.ask(up, 1100); assertEquals(up, q.finished(true, 1225)); assertNull(q.finished(true, 1450))
        assertEquals("3 presses, 2 swipes, 0 interrupted", q.summary())
    }
    @Test fun aMissingAnswerNeverStopsTheScrolling() {
        val q = ScrollQueue(); q.ask(down, 1000); assertNull(q.ask(down, 1699)); assertEquals(down, q.ask(down, 1700))
    }
    @Test fun aWaitingHoldStepIsDroppedOnReleaseButAPressIsNot() {
        val q = ScrollQueue(); q.ask(down, 1000); q.ask(Swipe(false, 0.4f, hold = true), 1100); q.released(); assertNull(q.finished(true, 1225))
        q.ask(down, 2000); q.ask(down, 2100); q.released(); assertEquals(down, q.finished(true, 2225))
    }
    /** Trykker eieren med stikka mens lista ruller, avbryter det sveipet. Et ventende sveip ville avbrutt trykket. */
    @Test fun anInterruptedSwipeDropsTheWaitingOne() {
        val q = ScrollQueue(); q.ask(down, 1000); q.ask(down, 1100); assertNull(q.finished(false, 1150)); assertTrue(q.idle())
        assertEquals("2 presses, 1 swipes, 1 interrupted", q.summary()); assertEquals(down, q.ask(down, 1200))
    }
    @Test fun aLateAnswerForAnOldSwipeDoesNotCount() {
        val q = ScrollQueue(); q.ask(down, 1000); val old = q.id; assertEquals(down, q.ask(down, 1700)); assertNull(q.finished(true, 1710, old)); assertNull(q.ask(down, 1750))
    }

    /** De 80 trykkene fra bilen: ingen sveip overlapper, hvert sveip blir ferdig, og rolige trykk gir nøyaktig ett sveip hver. */
    @Test fun theOwnersEightyPresses() {
        val presses = javaClass.getResourceAsStream("/rulletrykk.txt")!!.bufferedReader().readLines().filter { !it.startsWith("#") }
            .map { it.split(' ') }.filter { it[2] == "1" }.map { (it[0].toDouble() * 1000).toLong() + 10_000 to (it[1] == "32") }
        assertEquals(80, presses.size)
        assertEquals(48, presses.zipWithNext().count { (a, b) -> b.first - a.first < 220 })     // så mange ble avbrutt før
        val q = ScrollQueue(); val starts = ArrayList<Long>(); var end = -1L; var lastWait = 0L
        fun runUntil(t: Long) { while (end in 0..t) { val at = end; end = -1; q.finished(true, at)?.let { starts += at; end = at + SWIPE } } }
        for ((t, isUp) in presses) { runUntil(t); q.ask(Swipe(isUp, 0.3f), t)?.let { starts += t; end = t + SWIPE } }
        lastWait = presses.last().first; runUntil(Long.MAX_VALUE - 1)
        assertTrue(starts.zipWithNext().all { (a, b) -> b - a >= SWIPE })                          // aldri to samtidig
        assertTrue(starts.size >= 70)                                                             // 70 av 80 trykk blir et helt sveip
        assertTrue(starts.last() <= lastWait + SWIPE)                                              // høyst ett sveip etter siste trykk
    }
    private companion object { const val SWIPE = 230L }
}

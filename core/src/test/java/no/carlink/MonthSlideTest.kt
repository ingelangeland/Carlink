package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthSlideTest {
    private val dec = CalendarRules.day(2026, 12, 1); private val jan = CalendarRules.day(2027, 1, 1)
    private fun run(s: MonthSlide, ms: Long): List<Pair<Float, Float>> { val l = ArrayList<Pair<Float, Float>>(); while (s.running) { l += s.new to s.old; s.step(ms) }; l += s.new to s.old; return l }

    @Test fun nextComesFromTheRightAndPreviousFromTheLeft() {
        val s = MonthSlide(); assertTrue(s.start(dec, jan)); assertEquals(1f, s.new, 0f); assertEquals(0f, s.old, 0f)
        run(s, 16).let { l -> assertEquals(0f, l.last().first, 0f); assertEquals(-1f, l.last().second, 0f); assertTrue("jevnt mot venstre", l.zipWithNext().all { (a, b) -> b.first < a.first && b.second < a.second }) }
        assertTrue(s.start(jan, dec)); assertEquals(-1f, s.new, 0f)
        run(s, 16).let { l -> assertEquals(0f, l.last().first, 0f); assertEquals(1f, l.last().second, 0f); assertTrue(l.zipWithNext().all { (a, b) -> b.first > a.first }) }
    }
    @Test fun theyAlwaysStandSideBySideAndNeverPassTheirPlace() {
        for ((a, b) in listOf(dec to jan, jan to dec)) { val s = MonthSlide(); s.start(a, b); val side = s.new - s.old
            for ((n, o) in run(s, 16)) { assertEquals(side, n - o, 0.0001f); assertTrue(kotlin.math.abs(n) <= 1f && n * side >= 0) } }
    }
    @Test fun stopsCalmly() { val s = MonthSlide(); s.start(dec, jan); val steps = run(s, 16).map { it.first }.zipWithNext { a, b -> a - b }; assertTrue("$steps", steps.zipWithNext().all { (a, b) -> b < a }); assertTrue(steps.last() < 0.01f) }
    @Test fun isDoneBeforeTheScrollButtonCanGiveTheNext() { val s = MonthSlide(); s.start(dec, jan); var t = 0L; while (s.running) { s.step(16); t += 16 }; assertTrue("$t", t in 200..220) }
    @Test fun aLatePictureNeverJumpsFar() { val s = MonthSlide(); s.start(dec, jan); s.step(400); assertTrue(s.running); assertTrue(s.new > 0.5f) }
    @Test fun aNewOneBeginsAtOnceAndManyMonthsAreOneSlide() {
        val s = MonthSlide(); s.start(dec, jan); s.step(16); s.step(16); assertTrue(s.start(jan, CalendarRules.day(2027, 2, 1))); assertEquals(1f, s.new, 0f)
        s.start(CalendarRules.day(2028, 8, 1), dec); assertEquals(-1f, s.new, 0f); s.stop(); assertFalse(s.running); assertEquals(0f, s.new, 0f)
        assertFalse(s.start(dec, dec))
    }
}

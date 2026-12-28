package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Kategoriene i menyen mot høyre: hevet på startbildet, og som før på den smale plassen. */
class MenuColumnTest {
    private val c = MenuColumn(8)

    @Test fun raisedOnTheFirstPage() {
        assertEquals(21f, c.top(0, 0f), 0f); assertEquals(711f, c.top(8, 0f), 0.001f); assertEquals(86.25f, c.pitch(0f), 0.001f)
        assertTrue("Music på høyde med «Settings» (62)", kotlin.math.abs(c.middle(0f, 0f) - 62f) < 3f)
    }

    @Test fun theNarrowColumnIsWhereItWas() {
        for (i in 0..7) { assertEquals(112f + i * 74f, c.top(i, 1f), 0f); assertEquals(112f + (i + 0.5f) * 74f, c.middle(i.toFloat(), 1f), 0f) }
    }

    /** Feltet følger navnet, uten hull og uten overlapp, også på vei. */
    @Test fun theFieldFollowsTheName() {
        for (p in 0..10) for (i in 0..7) {
            val at = p / 10f
            assertEquals((c.top(i, at) + c.top(i + 1, at)) / 2, c.middle(i.toFloat(), at), 0.001f)
            assertEquals(c.top(i, at) + c.pitch(at), c.top(i + 1, at), 0.001f)
            assertTrue(c.top(i, at) >= 0f && c.top(i + 1, at) <= 720f)
        }
    }

    /** Jevnt fra det ene stedet til det andre, uten hopp i endene, og også når dybden er utenfor. */
    @Test fun movesEvenly() {
        for (i in 0..7) {
            val a = c.middle(i.toFloat(), 0f); val b = c.middle(i.toFloat(), 1f)
            for (p in 0..100) assertEquals(a + (b - a) * p / 100, c.middle(i.toFloat(), p / 100f), 0.01f)
            assertEquals(a, c.middle(i.toFloat(), -1f), 0f); assertEquals(b, c.middle(i.toFloat(), 2f), 0f)
        }
    }

    /** Avbrutt midt i av Tilbake, et nytt trykk eller at menyen lukkes: plassen er alltid den nivået skal ha. */
    @Test fun interruptedItLandsRight() {
        for (t in 1..9) {
            val m = MenuSlide()
            m.press(0, 2); m.at(t / 10f); assertTrue(m.passed(0) in 0f..1f)
            m.back(); m.finish(); assertEquals(c.middle(2f, 0f), c.middle(2f, m.passed(0)), 0f)
            m.press(0, 2); m.at(t / 10f); m.press(0, 5); assertEquals("trykket gjelder den smale plassen", c.middle(5f, 1f), c.middle(5f, m.passed(0)), 0f)
            m.at(t / 10f); assertEquals("byttet flytter ikke kolonnen", c.middle(5f, 1f), c.middle(5f, m.passed(0)), 0f)
            m.finish(); m.back(); m.at(t / 10f); m.press(0, 1); m.finish(); assertEquals(c.middle(1f, 1f), c.middle(1f, m.passed(0)), 0f)
            m.jump(emptyList()); assertEquals(c.middle(1f, 0f), c.middle(1f, m.passed(0)), 0f)
        }
    }
}

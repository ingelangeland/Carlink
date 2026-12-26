package no.carlink

import no.carlink.SnapLogic.Box
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapLogicTest {
    private val a = Box(100f, 100f, 200f, 150f)
    private val b = Box(300f, 100f, 400f, 150f)

    @Test fun insideIsChosen() = assertEquals(1, SnapLogic.pick(listOf(a, b), 310f, 120f, 36f, 1f))
    @Test fun nearestIsChosen() = assertEquals(0, SnapLogic.pick(listOf(a, b), 220f, 120f, 36f, 1f))
    @Test fun tooFarIsNotChosen() = assertEquals(-1, SnapLogic.pick(listOf(a, b), 250f, 300f, 36f, 1f))
    @Test fun sidewaysReachesFurther() {
        assertEquals(-1, SnapLogic.pick(listOf(a), 280f, 120f, 36f, 1f))
        assertEquals(0, SnapLogic.pick(listOf(a), 280f, 120f, 36f, 0.4f))
        assertEquals(-1, SnapLogic.pick(listOf(a), 150f, 230f, 36f, 0.4f))     // opp og ned som før
    }
    @Test fun inTheMiddleOfTwoNoneIsChosen() = assertEquals(-1, SnapLogic.pick(listOf(a, b), 250f, 120f, 60f, 1f))
    @Test fun theCurrentOneIsKept() = assertEquals(0, SnapLogic.pick(listOf(a, b), 252f, 120f, 60f, 1f, current = 0))
    @Test fun standingOnAnotherButtonWins() = assertEquals(1, SnapLogic.pick(listOf(a, b), 301f, 120f, 60f, 1f, current = 0))
    @Test fun theSmallButtonInARow() {
        val row = Box(0f, 100f, 1000f, 200f); val button = Box(900f, 120f, 980f, 180f)
        assertEquals(1, SnapLogic.pick(listOf(row, button), 940f, 150f, 36f, 1f))
        assertEquals(0, SnapLogic.pick(listOf(row, button), 500f, 150f, 36f, 1f))
    }
    /** Snap to buttons på Off: det prikken står på, og aldri noe ved siden av (det lyser og vokser, men trykket er ikke endret). */
    @Test fun underTheDot() {
        val row = Box(0f, 100f, 1000f, 200f); val button = Box(900f, 120f, 980f, 180f); val both = listOf(row, button)
        assertEquals(1, SnapLogic.under(both, 940f, 150f)); assertEquals(0, SnapLogic.under(both, 500f, 150f)); assertEquals(-1, SnapLogic.under(both, 500f, 201f)); assertEquals(-1, SnapLogic.under(emptyList(), 1f, 1f))
        for (x in 0..1100 step 7) for (y in 80..220 step 7) { val u = SnapLogic.under(both, x.toFloat(), y.toFloat()); if (u >= 0) assertEquals(SnapLogic.pick(both, x.toFloat(), y.toFloat(), 36f, 0.4f), u) }
    }
    @Test fun noButtons() = assertEquals(-1, SnapLogic.pick(emptyList(), 10f, 10f, 36f, 1f))

    @Test fun theTapLandsInside() {
        val (x, y) = SnapLogic.land(a, 260f, 90f)
        assertTrue(x > 180f && x < 200f && y > 100f && y < 120f)
        assertEquals(150f to 120f, SnapLogic.land(a, 150f, 120f))
    }

    @Test fun spreadIsSmoothAndNeverGoesBackwards() {
        var last = 0f
        for (i in 0..2550) {
            val v = SnapLogic.spread(i / 10f)
            assertTrue("at ${i / 10f}", v >= last && v - last < 0.5f)
            last = v
        }
    }
    @Test fun spreadKeepsTheStopsAndWidensAroundThem() {
        for (d in SnapLogic.DETENTS) assertEquals(d, SnapLogic.spread(d), 0.01f)
        assertTrue(SnapLogic.spread(99f) - 96f > 4f)
        assertEquals(0f, SnapLogic.spread(0f), 0f); assertEquals(255f, SnapLogic.spread(255f), 0f)
    }
    @Test fun learningIsLimited() {
        val d = SnapLogic.DETENTS.copyOf()
        repeat(1000) { SnapLogic.learn(102f, d) }
        assertEquals(100f, d[3], 0.1f)
        assertEquals(false, SnapLogic.learn(58f, SnapLogic.DETENTS.copyOf()))
    }
}

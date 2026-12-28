package no.carlink

import org.junit.Assert.*
import org.junit.Test

/** Trykket i et felt som skyves ned av statuslinja (77 punkter), målt i bilen 28. desember. */
class FieldTapTest {
    private fun box(t: Float, h: Float = 50f) = SnapLogic.Box(80f, t, 1700f, t + h)
    private fun tap(top: Float = 15f, y: Float = 40f) = FieldTap(box(top), 322f, y, 1000)

    @Test fun thePressFollowsTheField() {
        val f = tap()
        assertFalse(f.ready(1040, box(15f))); assertFalse(f.ready(1080, box(15f))); assertFalse("not moved yet", f.ready(1120, box(15f)))
        assertFalse("on its way", f.ready(1160, box(60f))); assertFalse("moved again", f.ready(1200, box(92f))); assertTrue(f.ready(1240, box(92f)))
        assertEquals(322f to 117f, f.point()); assertEquals(77, f.movedY); assertEquals(0, f.movedX)
    }
    @Test fun aFieldThatStaysIsPressedWhereItIs() {
        val f = tap(400f, 420f); var ms = 1040L
        while (!f.ready(ms, box(400f))) ms += 40
        assertEquals(1320L, ms); assertEquals(322f to 420f, f.point())
    }
    @Test fun neverBeforeTheAppHasTheFocus() { val f = tap(); assertFalse(f.ready(1040, box(92f))); assertFalse(f.ready(1080, box(92f))); assertTrue(f.ready(1120, box(92f))) }
    @Test fun neverWaitsForEver() {
        val f = tap(); var t = 15f; var ms = 1040L
        while (!f.ready(ms, box(t))) { ms += 40; t += 5f }
        assertEquals(1600L, ms); val g = tap(); assertFalse(g.ready(1500, null)); assertTrue("no answer", g.ready(1600, null)); assertEquals(322f to 40f, g.point())
    }
    /** Chrome: søkeboksen blir mindre når den flytter seg. Trykket er alltid inne på feltet. */
    @Test fun alwaysInsideTheField() {
        val f = tap(15f, 64f); f.ready(1200, SnapLogic.Box(400f, 92f, 900f, 120f)); val (x, y) = f.point()
        assertTrue("$x $y", x in 400f..900f && y in 92f..120f)
    }
    @Test fun aSecondPressOnTheSamePlaceIsTheSameWish() { val f = tap(); assertTrue(f.same(330f, 50f)); assertFalse(f.same(500f, 40f)) }
}

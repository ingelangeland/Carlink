package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Glidningen i menyen (Showroom): raske trykk og Tilbake skal aldri havne feil eller bli borte. */
class MenuSlideTest {
    private fun MenuSlide.state() = Triple(path.toList(), goal, depth)

    @Test fun downAndUpTheSameWay() {
        val m = MenuSlide()
        assertTrue(m.press(0, 2)); assertTrue(m.running); assertEquals(1, m.goal); assertEquals(0f, m.depth)
        m.at(0.5f); assertEquals(0.5f, m.depth, 0.001f)
        m.at(1f); assertFalse(m.running); assertEquals(Triple(listOf(2), 1, 1f), m.state())
        assertTrue(m.press(1, 0)); m.at(1f); assertEquals(Triple(listOf(2, 0), 2, 2f), m.state())
        assertTrue(m.back()); assertEquals(1, m.goal)
        assertEquals("det som glir bort, tegnes til det er borte", listOf(2, 0), m.path)
        m.at(1f); assertEquals(Triple(listOf(2), 1, 1f), m.state())
        assertTrue(m.back()); m.at(1f); assertEquals(Triple(emptyList<Int>(), 0, 0f), m.state())
        assertFalse("øverst: menyen skal lukkes", m.back())
    }

    @Test fun pressWhileGlidingFinishesFirst() {
        val m = MenuSlide()
        m.press(0, 2); m.at(0.3f)
        assertTrue(m.press(1, 1))              // trykket gjelder linjen som er på vei inn
        assertEquals(listOf(2, 1), m.path); assertEquals(2, m.goal); assertEquals(1f, m.depth)
        m.finish(); assertEquals(Triple(listOf(2, 1), 2, 2f), m.state())
    }

    @Test fun backWhileGliding() {
        val m = MenuSlide()
        m.press(0, 3); m.at(0.4f)
        assertTrue(m.back()); assertEquals(0, m.goal)
        m.at(0.2f); assertFalse("andre Tilbake rett etter: øverst", m.back())
        assertEquals(Triple(emptyList<Int>(), 0, 0f), m.state())
        m.jump(listOf(3, 1)); m.back(); m.at(0.1f); assertTrue(m.back()); m.finish()
        assertEquals("to raske Tilbake = to nivåer", Triple(emptyList<Int>(), 0, 0f), m.state())
    }

    @Test fun lineAtTheTop() {
        val m = MenuSlide()
        m.jump(listOf(2, 0))
        assertTrue(m.press(1, 2)); assertEquals(listOf(2, 2), m.path); assertEquals(1.45f, m.depth, 0.001f)
        m.finish()
        assertTrue("det som alt er valgt = tilbake", m.press(1, 2)); assertEquals(1, m.goal); m.finish()
        assertTrue(m.press(0, 5)); assertEquals(listOf(5), m.path); m.finish()
        assertFalse("en linje som ikke vises", m.press(3, 0)); assertFalse(m.press(-1, 0))
        assertEquals(Triple(listOf(5), 1, 1f), m.state())
    }

    @Test fun placesMatchTheDrawing() {
        val m = MenuSlide(); m.jump(listOf(2))
        assertEquals(-306f, m.y(0, 306f)); assertEquals(0f, m.y(1, 306f)); assertEquals(250f, m.y(2, 306f))
        assertEquals(1f, m.alpha(0)); assertEquals(0f, m.alpha(2)); assertEquals(0f, m.cardsAlpha(0)); assertEquals(1f, m.cardsAlpha(1))
        assertEquals(0f, m.carAlpha()); assertEquals(1f, m.crumbAlpha(1)); assertEquals(0f, m.crumbAlpha(0))
        m.jump(emptyList()); assertEquals(1f, m.carAlpha())
        m.jump(listOf(2, 0)); assertEquals("to nivåer opp: borte", 0f, m.alpha(0))
        assertEquals(0f, MenuSlide.ease(0f)); assertEquals(0.5f, MenuSlide.ease(0.5f), 0.0001f); assertEquals(1f, MenuSlide.ease(1f))
        // Aldri bakover underveis
        var last = -1f; for (i in 0..100) { val e = MenuSlide.ease(i / 100f); assertTrue(e >= last); last = e }
    }

    @Test fun sameButton() {
        val a = intArrayOf(36, 150, 251, 376)
        assertTrue(HotPick.same(a, 36, 150, 252, 375)); assertFalse(HotPick.same(a, 36, 150, 251, 390)); assertFalse(HotPick.same(a, 269, 150, 484, 376))
    }

    @Test fun framesInTheLog() {
        val s = SlideFrames("Settings → Joystick", 1000, 90)
        s.add(900, 500)                    // før glidningen: telles ikke
        s.add(1000, 40, longArrayOf(1, 2, 3, 4, 30)); s.add(1000, 40)   // samme bilde meldt to ganger
        s.add(1017, 12); s.add(1034, 18)
        s.end(1420); s.add(1500, 300)      // etter: telles ikke
        assertEquals("menu glide Settings → Joystick: drawn in 90 ms, 3 pictures in 420 ms, longest 40 ms (no. 1: wait 1, layout 2, draw 3, upload 4, gpu 30), 2 late (over 17 ms), 1 over 34 ms", s.line())
    }
}

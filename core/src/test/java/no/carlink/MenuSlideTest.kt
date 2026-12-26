package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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

    /** «An app …» i valgene for en knapp: appene kommer inn på det samme stedet i menyen, og ett hakk tilbake derfra er ikke ut av valgene. */
    @Test fun aListInsideTheChoices() {
        val m = MenuSlide(); val functions = PickState(PickWay.LINES, 11, 4); val apps = PickState(PickWay.LINES, 47, -1)
        m.press(0, 2); m.at(1f); assertFalse("ingen valg er åpne", m.swap(apps)); assertFalse(m.running)
        m.press(1, 5, functions); m.at(1f); functions.press(4, 1000)
        assertTrue(m.swap(apps)); assertSame(apps, m.choice); assertTrue(m.switching)
        assertFalse("det første valget lukker ikke lenger menyen", functions.due(9000))
        assertEquals(1f, m.oldAlpha()); assertEquals(0f, m.newAlpha()); assertEquals("dybden står", 2f, m.depth)
        m.at(1f); assertEquals(Triple(listOf(2, 5), 2, 2f), m.state()); assertFalse(m.running)
        assertTrue(m.swap(functions)); m.at(0.4f)
        assertTrue("Tilbake midt i byttet", m.back()); assertNull(m.choice); m.at(1f); assertEquals(Triple(listOf(2), 1, 1f), m.state())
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
        assertTrue(m.press(1, 2)); assertEquals(listOf(2, 2), m.path); assertEquals(2f, m.depth, 0f)
        m.finish()
        assertTrue("det som alt er valgt = tilbake", m.press(1, 2)); assertEquals(1, m.goal); m.finish()
        assertTrue(m.press(0, 5)); assertEquals(listOf(5), m.path); m.finish()
        assertFalse("en linje som ikke vises", m.press(3, 0)); assertFalse(m.press(-1, 0))
        assertEquals(Triple(listOf(5), 1, 1f), m.state())
    }

    /** Eieren, 25. desember: linjen kom ned og forsvant igjen ved bytte av kategori. Den skal stå helt stille; bare innholdet byttes. */
    @Test fun theLineStandsStillWhenSwitching() {
        for ((path, level) in listOf(listOf(2) to 0, listOf(3, 0) to 1)) {
            val m = MenuSlide(); m.jump(path)
            val y = m.y(level, 306f); val a = m.alpha(level)
            assertTrue(m.press(level, 5)); assertTrue(m.running); assertTrue(m.switching); assertEquals(path.size, m.goal)
            assertEquals("det gamle vises først", 1f, m.oldAlpha(), 0f); assertEquals(0f, m.newAlpha(), 0f); assertEquals(0f, m.underline(), 0f)
            var old = 1f; var new = 0f; var line = 0f; var up = MenuSlide.SWITCH_RISE
            for (i in 0..99) {
                m.at(i / 100f)
                assertEquals("linjen står stille", y, m.y(level, 306f), 0f); assertEquals(a, m.alpha(level), 0f)
                assertEquals("bilen glimter ikke til", 0f, m.carAlpha(), 0f); assertEquals(1f, m.crumbAlpha(m.goal), 0f)
                assertTrue("aldri fram og tilbake", m.oldAlpha() <= old && m.newAlpha() >= new && m.underline() >= line && m.newY() <= up)
                old = m.oldAlpha(); new = m.newAlpha(); line = m.underline(); up = m.newY()
            }
            m.at(1f); assertFalse(m.running); assertFalse(m.switching)
            assertEquals(0f, m.oldAlpha(), 0f); assertEquals(1f, m.newAlpha(), 0f); assertEquals(0f, m.newY(), 0f); assertEquals(1f, m.underline(), 0f)
        }
    }

    /** Inn til og tilbake fra en kategori er som før. */
    @Test fun inAndBackStillGlide() {
        val m = MenuSlide()
        m.press(0, 2); assertFalse(m.switching); assertEquals(0f, m.depth); assertEquals(1f, m.newAlpha(), 0f); m.at(0.5f); assertEquals(0.5f, m.depth, 0.001f); m.finish()
        m.press(0, 2); assertFalse("det valgte igjen = tilbake", m.switching); assertEquals(0, m.goal); m.at(0.5f); assertEquals(0.5f, m.depth, 0.001f); m.finish()
        m.jump(listOf(2)); m.press(0, 4); m.at(0.3f); assertTrue(m.back()); assertFalse("Tilbake midt i byttet", m.switching); m.finish(); assertEquals(0f, m.depth)
    }

    private fun pick() = PickState(PickWay.SLIDER, 11, 4)

    /** Kategori → underkategori → innstilling → valgene, og ett hakk tilbake om gangen fra hvert nivå. */
    @Test fun threeLevelsDownAndUp() {
        val m = MenuSlide(); val p = pick()
        assertTrue(m.press(0, 3)); m.at(1f); assertTrue(m.press(1, 0)); m.at(1f); assertNull(m.choice)
        assertTrue(m.press(2, 5, p)); assertSame(p, m.choice); assertEquals(3, m.goal); m.at(0.5f); assertEquals(2.5f, m.depth, 0.001f); m.at(1f)
        for (goal in listOf(2, 1, 0)) { assertTrue(m.back()); assertNull(m.choice); assertEquals(goal, m.goal); m.at(1f); assertEquals(listOf(3, 0).take(goal), m.path); assertEquals(goal.toFloat(), m.depth, 0f) }
        assertFalse(m.back())
    }

    /** Et trykk midt i glidningen inn til valgene gjør den ferdig først. */
    @Test fun pressWhileTheChoiceGlidesIn() {
        val m = MenuSlide(); m.jump(listOf(3, 0)); m.press(2, 5, pick()); m.at(0.3f)
        assertTrue(m.back()); assertEquals(3f, m.depth, 0f); assertEquals(2, m.goal); m.at(0.2f)
        assertTrue(m.press(2, 6, pick())); assertEquals(listOf(3, 0, 6), m.path); assertEquals(2f, m.depth, 0f); m.finish(); assertEquals(3f, m.depth, 0f)
    }

    /** Med et valg åpent: underkategorien som alt er valgt = ett hakk tilbake (ikke to), en annen bytter. */
    @Test fun theLineAtTheTopWithAChoiceOpen() {
        val m = MenuSlide(); m.jump(listOf(3, 0)); m.press(2, 5, pick()); m.finish()
        assertTrue(m.press(1, 0)); assertEquals("ett hakk", 2, m.goal); assertNull(m.choice); m.finish(); assertEquals(listOf(3, 0), m.path)
        m.press(2, 5, pick()); m.finish()
        assertTrue(m.press(1, 2)); assertEquals(listOf(3, 2), m.path); assertEquals(2, m.goal); assertTrue(m.switching); assertEquals(2f, m.depth, 0f); assertNull(m.choice)
    }

    /** Rett fra én innstilling til en annen (Classic): kolonnen står, og bare valgene byttes. */
    @Test fun fromOneChoiceToAnother() {
        val m = MenuSlide(); m.jump(listOf(3, 0)); val a = pick(); m.press(2, 5, a); m.finish(); a.press(1, 1000)
        val b = pick(); assertTrue(m.press(2, 6, b)); assertTrue(m.switching); assertEquals(3, m.goal); assertEquals(3f, m.depth, 0f); assertSame(b, m.choice)
        assertFalse("den gamle tiden gjelder ikke det nye valget", m.due(Long.MAX_VALUE)); assertNull(a.closesAt)
    }

    /** Tilbake av seg selv etter et valg, men ikke når brukeren har gått videre. */
    @Test fun goesBackByItselfUnlessTheUserMovesOn() {
        fun open() = MenuSlide().apply { jump(listOf(3, 0)); press(2, 5, pick()); finish() }
        val m = open(); assertFalse("ingenting valgt", m.due(Long.MAX_VALUE)); m.choice!!.press(2, 1000)
        assertFalse(m.due(2999)); assertTrue(m.due(3000)); m.choice!!.press(3, 2900); assertFalse("regnet fra siste valg", m.due(4899)); assertTrue(m.due(4900))
        for (go in listOf<(MenuSlide) -> Unit>({ it.back() }, { it.press(1, 0) }, { it.press(1, 2) }, { it.press(2, 7, pick()) }, { it.jump(listOf(1)) })) {
            val n = open(); val p = n.choice!!; p.press(2, 1000); go(n); assertFalse(n.due(Long.MAX_VALUE)); assertNull(p.closesAt) }
    }

    /** Underkategoriene blir liggende øverst når valgene kommer inn (Showroom); uten [stays] ville de tonet ut. */
    @Test fun theLineStaysWhenAChoiceOpens() {
        val m = MenuSlide(); m.jump(listOf(3, 0)); val y = m.y(1, 306f)
        m.press(2, 5, pick())
        for (i in 0..100) { m.at(i / 100f); val d = m.depthOf(1, true); assertEquals(y, m.y(1, 306f, d), 0f); assertEquals(1f, m.alpha(1, d), 0f) }
        assertEquals(0f, m.alpha(1), 0f); assertEquals(m.depth, m.depthOf(1, false), 0f); assertEquals(0f, m.cardsAlpha(2), 0f); assertEquals(1f, m.cardsAlpha(3), 0f)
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

    /** Mot høyre: kolonnen med de andre innstillingene synes først når den er nesten framme, og er helt klar når valgene står. */
    @Test fun theColumnOfTheOtherSettings() {
        val m = MenuSlide(); m.jump(listOf(3, 0)); assertEquals("innstillingene vises", 0f, m.columnAlpha(2), 0f)
        m.press(2, 4, PickState(PickWay.LINES, 4, 0)); var last = 0f
        for (i in 0..100) { m.at(i / 100f); val a = m.columnAlpha(2); if (m.passed(2) < 0.42f) assertEquals(0f, a, 0f); assertTrue(a >= last); last = a }
        assertEquals(1f, last, 0f); assertEquals("kolonnen før er borte", 0f, m.alpha(1), 0f)
        // Rett til en annen innstilling: kolonnen står
        m.press(2, 6, PickState(PickWay.SLIDER, 6, 1)); assertTrue(m.switching); assertEquals(listOf(3, 0, 6), m.path)
        for (i in 0..100) { m.at(i / 100f); assertEquals(1f, m.columnAlpha(2), 0f) }
        m.back(); m.at(1f); assertEquals(0f, m.columnAlpha(2), 0f)
    }

    /** Streken er svakest midt mellom to navn, og hel når den er framme. */
    @Test fun theStreakIsFaintOnTheWay() {
        val m = MenuSlide(); m.jump(listOf(3, 0)); assertEquals(1f, m.streakAlpha(), 0f); m.press(1, 2); assertEquals(1f, m.streakAlpha(), 0.001f)
        m.at(0.5f); assertEquals(0.2f, m.streakAlpha(), 0.001f); m.at(1f); assertEquals(1f, m.streakAlpha(), 0f)
    }
}

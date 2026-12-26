package no.carlink

import no.carlink.CoverRules.Back
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverRulesTest {
    private fun near(want: Float, got: Float, by: Float = 0.001f) = assertEquals(want, got, by)

    @Test fun `0 percent is the same as Classic`() { near(0.25f, CoverRules.overBack(0)); near(0f, CoverRules.overCover(0)) }
    @Test fun `standard and full dimming follow the drawing`() {
        near(0.40f, CoverRules.overBack(30)); near(0.12f, CoverRules.overCover(30))
        near(0.75f, CoverRules.overBack(100)); near(0.40f, CoverRules.overCover(100))
    }
    @Test fun `values outside the scale stop at the ends`() { near(0.25f, CoverRules.overBack(-20)); near(0.75f, CoverRules.overBack(400)) }

    @Test fun `a cover is shown at once`() { for (song in listOf(true, false)) for (shown in listOf(true, false)) assertEquals(Back.COVER, CoverRules.back(true, song, shown, false)) }
    @Test fun `a new song keeps the old cover until the wait is over`() {
        assertEquals(Back.KEEP, CoverRules.back(cover = false, song = true, shown = true, waited = false))
        assertEquals(Back.NONE, CoverRules.back(cover = false, song = true, shown = true, waited = true))
    }
    @Test fun `no music gives the logo at once`() = assertEquals(Back.NONE, CoverRules.back(cover = false, song = false, shown = true, waited = false))
    @Test fun `nothing to keep gives the logo at once`() = assertEquals(Back.NONE, CoverRules.back(cover = false, song = true, shown = false, waited = false))

    @Test fun `phone status gets a third of the room, at most 40 more than today`() {
        assertEquals(60, CoverRules.statusGap(180, 34, 40))
        assertEquals(74, CoverRules.statusGap(600, 34, 40))
        assertEquals(34, CoverRules.statusGap(60, 34, 40))
        assertEquals(34, CoverRules.statusGap(-50, 34, 40))
    }

    private fun even(l: Float) = CoverLight(0.375f, 0.42f) { _, _ -> l }
    @Test fun `a dark cover needs no field, a bright one does`() {
        // Hurtigknappene, favorittene til høyre og farten øverst til høyre
        for ((x, y) in listOf(0.62f to 0.1f, 0.5f to 0.4f, 0.95f to 0.34f)) {
            near(0f, CoverRules.field(even(0.25f).at(x, y, 30)))
            assertTrue("$x", CoverRules.field(even(0.95f).at(x, y, 0)) > 0.6f)
        }
    }
    @Test fun `more dimming never needs more field`() {
        for (x in listOf(0.3f, 0.5f, 0.7f, 0.95f)) {
            val f = (0..100 step 5).map { CoverRules.field(even(0.9f).at(x, 0.3f, it)) }
            assertEquals(f.sortedDescending(), f)
        }
        assertTrue(CoverRules.field(even(0.9f).at(0.5f, 0.4f, 100)) < CoverRules.field(even(0.9f).at(0.5f, 0.4f, 0)))
    }
    @Test fun `the right side follows the sharp cover, the left side the blurred one`() {
        // Coveret er lyst bare helt oppe til høyre
        val c = CoverLight(0.375f, 0.42f) { u, v -> if (u > 0.8f && v < 0.2f) 1f else 0f }
        assertTrue(c.at(0.96f, 0.1f, 0) > 0.4f)
        assertTrue(c.at(0.3f, 0.1f, 0) < 0.1f)
        assertTrue(c.brightest(0.9f, 0f, 1f, 0.2f, 0) >= c.at(0.96f, 0.1f, 0) - 0.2f)
    }
}

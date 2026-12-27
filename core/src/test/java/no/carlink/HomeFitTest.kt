package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hjemmeskjermen på bilskjermen (1920×720), i dp for hver tekststørrelse, med skiltet på alle plasser og i alle størrelser. Målene er de samme som
 * HomeView bruker. Tekstbreddene er målt på Android 9.
 */
class HomeFitTest {
    private val sizes = listOf(0.85f, 1f, 1.15f, 1.3f)
    private val signs = listOf(0.7f, 0.85f, 1f, 1.25f, 1.5f, 1.8f)
    private fun dp(px: Float, size: Float) = px / (230 * size / 160)
    private fun signW(s: Float) = 64 * s * 1.08f + 12
    private fun signH(s: Float) = 64 * s * 1.475f + 12
    /** Første og siste knapp i raden midt på skjermen, uten og med All apps i den. */
    private fun first(w: Float, n: Int) = w / 2 - (n * 58 - 14) / 2f
    private val name = 105f
    /** Høyden under toppstripen, til klokka og favorittene. */
    private fun middle(size: Float) = dp(720f, size) - 16 - 56 - 24 - 88 - 18

    @Test fun `room enough changes nothing`() {
        assertEquals(1f, HomeFit.scale(100f, 100f, 0.7f), 0f); assertEquals(1f, HomeFit.scale(0f, 0f, 0.7f), 0f)
        assertEquals(1f, HomeFit.scale(90f, 200f, 0.7f, 30f), 0f); assertEquals(1f, HomeFit.scale(30f, 10f, 0.7f, 30f), 0f)
    }
    @Test fun `only the part that can shrink pays, and never below the least`() {
        assertEquals(0.5f, HomeFit.scale(130f, 80f, 0.3f, 30f), 0.001f); assertEquals(0.7f, HomeFit.scale(100f, 10f, 0.7f), 0f)
        for (need in 10..300 step 7) for (room in 0..300 step 11) { val k = HomeFit.scale(need.toFloat(), room.toFloat(), 0.7f, 8f); assertTrue(k in 0.7f..1f); if (k > 0.7f && need > room) assertEquals(room.toFloat(), 8 + (need - 8) * k, 0.01f) }
    }

    @Test fun `the phone name never reaches the buttons or the sign`() {
        var helped = 0
        for (size in sizes) for (s in signs) { val w = dp(1920f, size)
            val left = first(w, 9) - 22 - signW(s) - 52                     // øverst til venstre: All apps står i raden
            val over = first(w, 8) - 116 - signW(s) + 4                      // mellom statusen og knappene
            for (room in listOf(left, over)) { val k = HomeFit.scale(name, room, HomeFit.TEXT); val wide = minOf(name * k, maxOf(room, 0f)); assertTrue("$size $s", wide <= maxOf(room, 0f) + 0.01f); if (name > room) helped++ }
            // Det eieren har: Large med skiltet øverst til venstre i vanlig størrelse
            if (size == 1.15f && s <= 1f) assertEquals(1f, HomeFit.scale(name, left, HomeFit.TEXT), 0f) }
        assertTrue("uten rettingen går det galt et sted", helped > 0)
    }

    @Test fun `all six favourites have a place when the sign is above them`() {
        val lost = ArrayList<String>(); val before = ArrayList<String>()
        for (size in sizes) for (s in signs) { val room = (middle(size) - maxOf(0f, 8 + signH(s) - 82)).toInt(); val r = HomeFit.rows(6, 3, room, 66, 46)
            assertTrue(r.rows * r.pitch <= room || r.rows == 1); assertTrue(r.pitch in 46..66)
            if (room / 66 >= 2) assertEquals("likt som før $size $s", 66, r.pitch)
            if (r.rows < 2) lost += "$size $s"; if (room / 66 < 2) before += "$size $s" }
        assertEquals(listOf("1.15 1.8", "1.3 1.25", "1.3 1.5", "1.3 1.8"), before)
        assertEquals(listOf("1.3 1.8"), lost)
    }
    @Test fun `only the largest sign with the largest text gets smaller, by a tenth`() {
        val changed = ArrayList<String>(); val per = 64 * 1.475f
        for (size in sizes) for (s in signs) { fun room(k: Float) = middle(size) - maxOf(0f, 8 + signH(k) - 82)
            val k = HomeFit.sign(s, 92 - room(s), per)
            if (k != s) { changed += "$size $s"; assertEquals(0.9f, k / s, 0.02f) }
            assertEquals("$size $s", 2, HomeFit.rows(6, 3, Math.round(room(k)), 66, 46).rows.coerceAtMost(2)) }
        assertEquals(listOf("1.3 1.8"), changed)
        assertEquals(1.8f, HomeFit.sign(1.8f, 0f, per), 0f); assertEquals("hjelper det ikke, som valgt", 1.8f, HomeFit.sign(1.8f, 60f, per), 0f)
    }
    @Test fun `rows stay as they were when closer rows do not help`() {
        assertEquals(66, HomeFit.rows(6, 3, 90, 66, 50).pitch); assertEquals(1, HomeFit.rows(6, 3, 0, 66, 50).rows)
        assertEquals(66, HomeFit.rows(3, 3, 60, 66, 50).pitch); assertEquals(3, HomeFit.rows(6, 3, 200, 66, 50).rows)
    }

    @Test fun `the box gives way only when it reaches the corner`() {
        assertTrue(HomeFit.meets(330, 20, 340, 80, 60))
        assertEquals(false, HomeFit.meets(250, 20, 340, 80, 60)); assertEquals(false, HomeFit.meets(330, 60, 340, 80, 60)); assertEquals(false, HomeFit.meets(330, 0, 340, 0, 60))
        assertEquals(false, HomeFit.meets(330, 0, 340, 80, -5))
    }
}

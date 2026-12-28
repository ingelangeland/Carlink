package no.carlink

import org.junit.Assert.*
import org.junit.Test

/** Tastaturet slik det legges ut på bilskjermen (1920×720, 1,73 punkter per dp målt i bildet 28. desember 16:47:27). */
class KeyGridTest {
    private val dp = 1.73f; private val w = 1920f; private val h = 720f
    private val gap = 6 * dp; private val left = w * (1 - KeyGrid.WIDTH) / 2; private val right = w - left
    private val rowTop = h * (1 - KeyGrid.HEIGHT) + KeyGrid.TOP_DP * dp; private val rowBottom = rowTop + 41 * dp
    private val top = rowBottom + gap; private val bottom = h - 6 * dp
    private val sideW = (right - left - 2 * gap) / 4; private val keyW = (sideW * 3 - 2 * gap) / 3; private val rowH = (bottom - top) / 4
    private val keys = ArrayList<SnapLogic.Box>().apply {
        for (r in 0..3) for (c in 0..3) { val l = if (c < 3) left + c * (keyW + gap) else right - sideW
            add(SnapLogic.Box(l, top + r * rowH, l + if (c < 3) keyW else sideW, top + (r + 1) * rowH - gap)) }
    }
    private val margin = KeyGrid.MARGIN_DP * dp
    private val g = KeyGrid(keys, margin, (rowBottom + top) / 2)

    @Test fun theMiddleOfEveryKeyIsThatKey() { keys.forEachIndexed { i, b -> for (words in listOf(true, false)) assertEquals(i, g.key((b.l + b.r) / 2, (b.t + b.b) / 2, words)) } }

    /** Hvert punkt på flaten, og like utenfor den: en tast, og den nærmeste. Trykket lander inne på den. */
    @Test fun everyPointIsAKey() {
        var n = 0; var gaps = 0
        for (y in top.toInt()..719) for (x in (left - margin + 1).toInt()..(right + margin - 1).toInt()) {
            val i = g.key(x.toFloat(), y.toFloat(), true); assertTrue("$x,$y", i >= 0); n++
            val d = keys[i].distance(x.toFloat(), y.toFloat()); if (d > 0f) { gaps++; assertEquals(keys.minOf { it.distance(x.toFloat(), y.toFloat()) }, d, 0f) }
            val (px, py) = KeyGrid.inside(keys[i], x.toFloat(), y.toFloat()); assertTrue(px >= keys[i].l && px < keys[i].r && py >= keys[i].t && py < keys[i].b)
        }
        println("KEYS $n points, $gaps of them gave nothing before; key ${keyW.toInt()}x${(rowH - gap).toInt()}, side ${sideW.toInt()}, top of the words ${rowTop.toInt()}")
        assertTrue(gaps > 50_000)
    }
    @Test fun wordsAndKeysNeverTakeFromEachOther() {
        for (x in left.toInt()..right.toInt()) {
            for (y in rowTop.toInt()..rowBottom.toInt()) { assertTrue(g.onWords(y.toFloat(), true)); assertEquals(-1, g.key(x.toFloat(), y.toFloat(), true)) }
            for (y in top.toInt() + 1..(top + rowH).toInt()) assertFalse(g.onWords(y.toFloat(), true))
            assertTrue("no words: the top row", g.key(x.toFloat(), rowTop + 1, false) in 0..3)
        }
    }
    @Test fun farOutsideIsNothing() { assertEquals(-1, g.key(left - margin - 5, 600f, true)); assertEquals(-1, g.key(right + margin + 5, 600f, false)); assertEquals(-1, g.key(100f, rowTop + 5, false)) }

    /** Feltene i bilen med statuslinja framme: YouTube Music til 155, Play til ca. 161, Chrome til ca. 150. */
    @Test fun theSearchFieldIsAboveTheKeyboard() { assertTrue("$rowTop", rowTop > 161 + 100) }
    @Test fun insideStaysPut() { val b = keys[5]; assertEquals(b.l + 1 to b.t + 1, KeyGrid.inside(b, b.l + 1, b.t + 1)) }
}

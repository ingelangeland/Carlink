package no.carlink

import org.junit.Assert.*
import org.junit.Test

class MenuListTest {
    private fun row(tall: Float, text: Float, name: Float = 35f) = listOf(MenuList.Item(tall, text, text, name))
    private fun nameEnd(p: MenuList.Plan, rows: List<List<MenuList.Item>>, i: Int) = p.y[i] + rows[i][0].textAt(p.tall[i][0]) + rows[i][0].name

    @Test fun shortListsAreAsBefore() {
        val rows = List(4) { row(118f, 60f) }; val p = MenuList.place(rows, 150f, 720f)
        assertEquals(listOf(150f, 284f, 418f, 552f), p.y.toList()); assertTrue(p.tall.all { it[0] == 118f }); assertEquals(150f + 4 * 134 + 14, p.end, 0.01f)
    }

    /** Navnet på neste rad synes alltid, og radene skyves ikke mer sammen enn det trengs. */
    @Test fun theNextNameIsAlwaysSeen() {
        for (top in listOf(112f, 150f)) for (first in 100..200) {
            val rows = listOf(row(first.toFloat(), 60f)) + List(7) { row(118f, 60f) }; val p = MenuList.place(rows, top, 720f)
            val i = rows.indices.first { p.y[it] + p.tall[it][0] > 720f }
            assertTrue("$top $first: ${nameEnd(p, rows, i)}", nameEnd(p, rows, i) <= 712f)
            for (n in 0 until 7) { val gap = p.y[n + 1] - p.y[n] - p.tall[n][0]; assertTrue(gap in 1.99f..16.01f); assertTrue(p.tall[n][0] >= rows[n][0].tall - 12.01f) }
        }
    }

    /** Teksten har alltid 16 punkter ekstra, og glideren krympes aldri. */
    @Test fun nothingIsCut() {
        val rows = List(5) { row(118f, 104f) } + listOf(listOf(MenuList.Item(206f, 206f, 70f, 35f, 20f))) + List(3) { row(118f, 60f) }
        val p = MenuList.place(rows, 150f, 720f)
        rows.forEachIndexed { i, r -> assertTrue(p.tall[i][0] >= if (r[0].fixed != null) 206f else r[0].inside + 14f) }
        assertEquals(206f, p.tall[5][0], 0f)
    }

    @Test fun rowsOutsideAreFaint() {
        assertEquals(1f, MenuList.clear(150f, 268f, 0f, 720f), 0f); assertEquals(1f, MenuList.clear(150f, 268f, 150f, 720f), 0f); assertEquals(0.71f, MenuList.clear(150f, 268f, 180f, 720f), 0.001f)
        assertEquals(0.42f, MenuList.clear(150f, 268f, 210f, 720f), 0.001f); assertEquals(0.42f, MenuList.clear(150f, 268f, 500f, 720f), 0.001f)
        assertEquals("likt nederst", 0.71f, MenuList.clear(632f, 750f, 0f, 720f), 0.001f); assertEquals(0.42f, MenuList.clear(700f, 818f, 0f, 720f), 0.001f)
    }

    @Test fun whatIsAboveTheListFollows() {
        assertEquals(1f, MenuList.line(0f, true), 0f); assertEquals(0f, MenuList.line(60f, true), 0f); assertEquals(1f, MenuList.line(150f, false), 0f); assertEquals(0f, MenuList.line(350f, false), 0f)
        assertEquals(0.5f, MenuList.path(55f), 0.001f); assertEquals(0f, MenuList.path(110f), 0f)
    }

    /** Fra en rullet side til valgene og tilbake: jevnt, uten hopp. */
    @Test fun theLineComesBackWhenAChoiceOpens() {
        val m = MenuSlide(); m.jump(listOf(3, 0)); val y = { l: Int -> if (l == 2) 200f else 0f }
        assertEquals(200f, m.scrolled(y, 0f), 0f); m.press(2, 5, PickState(PickWay.LINES, 3, 0)); var last = 200f
        for (i in 0..100) { m.at(i / 100f); val s = m.scrolled(y, 0f); assertTrue(s <= last && last - s < 20f); last = s }
        assertEquals(0f, last, 0f); m.back(); for (i in 0..100) { m.at(i / 100f); val s = m.scrolled(y, 0f); assertTrue(s >= last); last = s }; assertEquals(200f, last, 0f)
        // Bytte øverst: fra den gamle sidens plass til den nyes
        m.jump(listOf(3, 0)); m.press(1, 2); assertEquals(200f, m.scrolled({ 0f }, 200f), 0f); m.at(1f); assertEquals(0f, m.scrolled({ 0f }, 200f), 0f)
    }

    @Test fun `the line under a row stays with its own row when they are close`() {
        for (g in listOf(6.9f, 9f, 16f, Float.MAX_VALUE)) assertEquals(7f, MenuList.line(g), 0f)          // som før
        assertEquals(2.5f, MenuList.line(2f), 0f)
        for (g in 0..160) assertTrue(MenuList.line(g / 10f) <= g / 10f + 0.5f)
    }
}

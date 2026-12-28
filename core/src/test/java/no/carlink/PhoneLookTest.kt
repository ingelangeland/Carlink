package no.carlink

import no.carlink.PhoneLook.Card
import no.carlink.PhoneLook.Rows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tallene er fra tegningen eieren valgte (BYGG-kombo-3-B.md). */
class PhoneLookTest {
    private val texts = listOf(0.85f, 1f, 1.15f, 1.3f)
    private fun box(b: SnapLogic.Box) = listOf(b.l, b.t, b.r, b.b).map { it.toInt() }

    @Test fun theWindowsStandWhereTheyWereDrawn() {
        PhoneLook.sheet(false).let { assertEquals(listOf(370, 26, 1550, 694, 44), listOf(it.l, it.t, it.r, it.b, it.radius)) }
        PhoneLook.sheet(true).let { assertEquals(listOf(0, 0, 1920, 720, 32, 56, 1864), listOf(it.l, it.t, it.r, it.b, it.radius, it.left, it.right)) }
    }

    @Test fun soManyRowsAreSeenWithoutScrolling() {
        for (t in texts) for (full in listOf(false, true)) {
            val s = "tekst $t, hel $full"; val small = t < 1.2f
            assertEquals(s, if (full) 4 else 5, PhoneLook.rows(Rows.FAVOURITES, t, full))
            assertEquals(s, if (small) 6 else 5, PhoneLook.rows(Rows.RECENT, t, full))
            assertEquals(s, 5, PhoneLook.rows(Rows.TALKS, t, full))
            assertEquals(s, if (small) 6 else 5, PhoneLook.rows(Rows.NOTIFS, t, full))
        }
        assertEquals(12, PhoneLook.rows(Rows.FAVOURITES, 1f, true) * PhoneLook.across(true, false))
        assertEquals(10, PhoneLook.rows(Rows.FAVOURITES, 1f, false) * PhoneLook.across(false, false))
        // Uten siste anrop: én til i bredden, og navnet har minst like mye plass som ellers
        assertEquals(3, PhoneLook.across(false, true)); assertEquals(4, PhoneLook.across(true, true))
        assertTrue(PhoneLook.sheet(false).inner / 3 >= 664 / 2); assertTrue(PhoneLook.sheet(true).inner / 4 >= 1200 / 3)
    }

    /** To linjer tekst (33 og 22 er de største i hver rad) får plass i raden, også i «Full screen» med største tekst. */
    @Test fun theTextFitsInTheRows() {
        val lines = mapOf(Rows.FAVOURITES to 52f, Rows.RECENT to 49f, Rows.CONTACTS to 56f, Rows.TALKS to 52f, Rows.NOTIFS to 55f)
        for (t in texts) for (full in listOf(false, true)) for ((k, px) in lines)
            assertTrue("$k tekst $t hel $full", px * 1.2f * PhoneLook.size(t, full) <= PhoneLook.step(k, t, full) - 4)
    }

    @Test fun theCardsStandOnTopInTheMiddle() {
        assertEquals(listOf(575, 22, 1345, 158), box(PhoneLook.place(Card.NOTIF, 1f)))
        assertEquals(listOf(565, 22, 1355, 162), box(PhoneLook.place(Card.RING, 1.15f)))
        assertEquals(listOf(635, 22, 1285, 162), box(PhoneLook.place(Card.TALK, 1f)))
        assertEquals(listOf(495, 16, 1425, 146), box(PhoneLook.place(Card.NOTIF, 1.3f)))
        assertEquals(listOf(455, 16, 1465, 146), box(PhoneLook.place(Card.RING, 1.3f)))
        assertEquals(listOf(580, 16, 1340, 146), box(PhoneLook.place(Card.TALK, 1.3f)))
    }

    /** Begynner pilboksen over y 160, brukes 16–146. */
    @Test fun aHighArrowBoxMakesTheCardThinner() {
        fun arrow(y: Float) = SnapLogic.Box(1242f, y, 1716f, 460f)
        assertEquals(listOf(565, 22, 1355, 162), box(PhoneLook.place(Card.RING, 1f, arrow(172f))))
        assertEquals(listOf(565, 16, 1355, 146), box(PhoneLook.place(Card.RING, 1f, arrow(159f))))
    }

    @Test fun nothingCoversTheArrowBoxOrTheSign() {
        for (t in texts) for (k in Card.values()) for (top in 60..200 step 4) for (left in 900..1500 step 60) for (sx in 0..1700 step 20) for (sw in listOf(110, 180, 250)) {
            val arrow = SnapLogic.Box(left.toFloat(), top.toFloat(), left + 400f, 480f)
            val sign = SnapLogic.Box(sx.toFloat(), 12f, (sx + sw).toFloat(), 260f)
            if (sign.l < arrow.r && sign.r > arrow.l) continue          // de to dekker aldri hverandre
            val c = PhoneLook.place(k, t, arrow, sign)
            fun over(o: SnapLogic.Box) = c.l < o.r && c.r > o.l && c.t < o.b && c.b > o.t
            // Finnes det plass til det smaleste kortet i det hele tatt?
            fun clear(l: Float, o: SnapLogic.Box) = l + 560 <= o.l - 12 || l >= o.r + 12 || o.t >= c.b
            if ((16..1344 step 4).none { clear(it.toFloat(), arrow) && clear(it.toFloat(), sign) }) continue
            assertTrue("$k $t pil $left,$top skilt $sx+$sw: ${box(c)}", !over(arrow) && !over(sign) && c.l >= 16 && c.r <= 1904)
        }
    }

    /** Skiltet over favorittene står der kortet ellers ville stått. Kortet flyttes ikke lenger enn det må. */
    @Test fun theCardMovesNoFurtherThanItMust() {
        val sign = SnapLogic.Box(500f, 11f, 620f, 160f)
        assertEquals(listOf(632, 22, 1402, 158), box(PhoneLook.place(Card.NOTIF, 1f, null, sign)))
    }

    @Test fun everyKindHasItsColour() {
        assertEquals(0xFF4AA8FF.toInt(), PhoneLook.color("", true))
        for (p in listOf("com.samsung.android.dialer", "com.google.android.dialer", "com.android.server.telecom", "com.android.phone"))
            assertEquals(p, 0xFFFF8F84.toInt(), PhoneLook.color(p, false))
        for (p in listOf("com.google.android.calendar", "com.google.android.gm", "com.microsoft.phonelink", "")) assertEquals(p, 0xFF2FD6C4.toInt(), PhoneLook.color(p, false))
        assertEquals(listOf(0xFF5FE07A, 0xFF32D26E, 0xFF2FA8C8).map { it.toInt() }, listOf(PhoneLook.PHONE, PhoneLook.RING, PhoneLook.TALK))
    }
}

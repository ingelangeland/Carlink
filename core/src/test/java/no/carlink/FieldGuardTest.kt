package no.carlink

import no.carlink.FieldGuard.At
import no.carlink.FieldGuard.Do
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldGuardTest {
    private fun FieldGuard.at(now: Long, at: At, up: Boolean = true, inText: Boolean = true, startedAt: Long = 0, closed: Boolean = false) = look(now, up, inText, startedAt, at, closed)

    /** YouTube Music 17:26:17,794: tastaturet var oppe fra før. Før kom laget tilbake etter 1,35 s, og Tab kom etter 1,13 s. */
    @Test fun theSameFieldAgain() {
        val g = FieldGuard(1000, true)
        for (t in 1050L..1190L step 50) assertEquals("the press is not sent yet", Do.WAIT, g.at(t, At.FIELD))
        g.sent(1197)
        assertEquals("the app may still change the page", Do.WAIT, g.at(1350, At.FIELD))
        assertEquals(Do.TAKE, g.at(1400, At.FIELD))
    }

    /** Play 17:23:10,751: appen åpnet tastaturet selv etter 109 ms, før trykket. */
    @Test fun theAppOpensItItself() = assertEquals(Do.TAKE, FieldGuard(10_751, true).at(10_860, At.FIELD, startedAt = 10_860))

    /** Et nytt felt som ikke er det du trykket på, tas bare når tastaturet har begynt på nytt. */
    @Test fun anotherField() {
        val g = FieldGuard(1000, true); g.sent(1200)
        assertEquals("the keyboard still writes in the old one", Do.WAIT, g.at(1600, At.NEW_FIELD))
        for (t in 1650L..2000L step 50) assertEquals("the one you came from is let go", Do.WAIT, g.at(t, At.ELSEWHERE, inText = false))
        assertEquals(Do.TAKE, g.at(2050, At.NEW_FIELD, startedAt = 2020))
    }

    /** YouTube Music 17:26:18,925: Tab flyttet markøren til krysset, og tastaturet ble stående. */
    @Test fun cursorMoved() {
        val g = FieldGuard(1000, true); g.sent(1200)
        assertEquals(Do.WAIT, g.at(1250, At.FIELD))
        assertEquals("the app may be changing the page", Do.WAIT, g.at(1300, At.ELSEWHERE, inText = false, startedAt = 1290))
        assertEquals(Do.FOCUS, g.at(1400, At.ELSEWHERE, inText = false, startedAt = 1290))
        assertEquals("never taken there", Do.WAIT, g.at(1450, At.FIELD, inText = false, startedAt = 1290))
        assertEquals(Do.TAKE, g.at(1500, At.FIELD, startedAt = 1480))
    }

    /** Play 17:23:11,476: Tab, og 29 ms senere var tastaturet borte. */
    @Test fun keyboardGoneWithTheCursor() {
        val g = FieldGuard(1000, true); g.sent(1200); g.at(1250, At.FIELD)
        g.at(1300, At.ELSEWHERE, up = false); assertEquals(Do.CLICK, g.at(1400, At.ELSEWHERE, up = false))
    }

    /** Chrome 17:23:43,658: feltet hadde markøren, men tastaturet kom ikke. */
    @Test fun neverUp() {
        val g = FieldGuard(1000, true); g.sent(1200)
        for (t in 1250L..1850L step 50) assertEquals(Do.WAIT, g.at(t, At.FIELD, up = false))
        assertEquals(Do.CLICK, g.at(1900, At.FIELD, up = false)); assertEquals(Do.WAIT, g.at(1950, At.FIELD, up = false))
        val own = FieldGuard(1000, false); own.sent(1200); assertEquals("only a field you pressed", Do.WAIT, own.at(1950, At.FIELD, up = false))
    }

    /** Aldri mer enn to forsøk, også når laget slipper for å prøve igjen, og alltid slutt. */
    @Test fun atMostTwice() {
        val g = FieldGuard(1000, true); g.sent(1200); g.at(1250, At.FIELD)
        var asked = 0; var ended = false
        for (t in 1300L..5000L step 50) { val d = g.at(t, At.ELSEWHERE); if (d == Do.FOCUS || d == Do.CLICK) asked++; if (d == Do.STOP) { ended = true; break } }
        assertEquals(2, asked); assertTrue(ended); assertFalse(g.again(6000))
        val h = FieldGuard(1000, true); h.at(1050, At.FIELD); assertTrue(h.again(2000)); assertEquals("at once: it is known to be gone", Do.FOCUS, h.at(2050, At.ELSEWHERE, inText = false))
        assertTrue(h.again(3000)); assertEquals(Do.FOCUS, h.at(3050, At.ELSEWHERE)); assertFalse(h.again(4000))
    }

    @Test fun leftAlone() {
        val g = FieldGuard(1000, true); g.sent(1200); g.at(1250, At.FIELD)
        for (t in 1300L..1700L step 50) assertEquals("the page is changing", Do.WAIT, g.at(t, At.UNKNOWN))
        assertEquals("you closed it", Do.STOP, g.at(1750, At.FIELD, up = false, closed = true))
        val new = FieldGuard(1000, true); new.sent(1200)
        for (t in 1250L..3500L step 50) assertEquals("the field has not had the cursor yet", Do.WAIT, new.at(t, At.ELSEWHERE, up = false))
        assertEquals(Do.STOP, new.at(3550, At.FIELD))
    }
}

package no.carlink

import org.junit.Assert.*
import org.junit.Test

/** Den lille prikken over ikonene på hjemmeskjermen: liten bare der, og aldri liggende igjen. */
class HoverNowTest {
    private class Thing(val small: Boolean) { var under = false }
    private val icon = Thing(true); private val other = Thing(true); private val button = Thing(false)
    private var small = false; private var told = 0
    private val h = HoverNow<Thing>({ it.small }, { t, on -> t.under = on }).also { it.dot = { s -> small = s; told++ } }

    @Test fun smallOnlyOverTheIcons() {
        h.set(icon); assertTrue(small); assertTrue(icon.under)
        h.set(other); assertTrue(small); assertFalse(icon.under)
        h.set(button); assertFalse(small); assertTrue(button.under)
        h.set(icon); h.set(null); assertFalse(small); assertFalse(icon.under)
    }

    @Test fun neverLeftSmallWhenTheIconIsGone() {
        h.set(icon); assertFalse(h.gone(button)); assertTrue(small)
        assertTrue(h.gone(icon)); assertFalse(small); assertNull(h.now)
    }

    /** Prikken lages på nytt når et vindu kommer oppå: den nye er riktig fra første bilde, og den gamle får ikke mer. */
    @Test fun aNewDotIsRightAtOnce() {
        h.set(icon); var next: Boolean? = null; h.dot = { next = it }; assertEquals(true, next)
        val n = told; h.set(null); assertEquals(false, next); assertEquals(n, told)
        h.dot = { next = it }; assertEquals(false, next)
    }

    /** Musa i ro på samme knapp: ingen beskjed, så ingenting tegnes. */
    @Test fun nothingWhenNothingChanged() { h.set(icon); val n = told; repeat(100) { h.set(icon) }; assertEquals(n, told) }
}

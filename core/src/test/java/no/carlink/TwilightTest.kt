package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TwilightTest {
    /** Standardvalget (0 og 0) skal være nøyaktig som før: natt etter 30 min, dag igjen ved soloppgang. */
    @Test fun withoutTheNewChoicesNothingChanges() {
        val t = Twilight(0, 0, 30)
        for (since in 0..900 step 2) { val until = 900 - since
            assertEquals((minOf(since, until) / 30.0).coerceIn(0.0, 1.0), t.sunDown(since, until).dark, 1e-9); assertEquals(until < since, t.sunDown(since, until).dawn) }
        assertEquals(0.0, t.sunUp(null, null).dark, 0.0); assertEquals(0.0, t.sunUp(0, null).dark, 0.0); assertEquals(0.0, t.sunUp(null, 0).dark, 0.0)
    }

    @Test fun startsBeforeSunsetAndEndsAfter() {
        val t = Twilight(60, 0, 30)
        assertEquals(0.0, t.sunUp(60, null).dark, 1e-9); assertEquals(1 / 3.0, t.sunUp(30, null).dark, 1e-9)
        assertEquals(1.0, t.sunDown(30, 800).dark, 1e-9); assertFalse(t.sunUp(30, null).dawn)
    }

    @Test fun endsAfterSunrise() {
        val t = Twilight(0, 45, 45)
        assertEquals(1.0, t.sunDown(800, 45).dark, 1e-9); assertEquals(0.5, t.sunUp(null, 0).dark, 1e-9); assertEquals(0.0, t.sunUp(null, 45).dark, 1e-9)
        assertTrue(t.sunUp(null, 10).dawn); assertTrue(t.sunDown(800, 20).dawn)
    }

    /** Ingen hopp i lyset i det sola går ned eller står opp, uansett valg. */
    @Test fun noJumpAtSunsetOrSunrise() {
        for (b in intArrayOf(0, 15, 60, 120)) for (a in intArrayOf(0, 30, 120)) for (g in intArrayOf(30, 120)) { val t = Twilight(b, a, g)
            assertEquals(t.sunUp(0, null).dark, t.sunDown(0, 900).dark, 1e-9); assertEquals(t.sunDown(900, 0).dark, t.sunUp(null, 0).dark, 1e-9) }
    }

    /** Midtvinters: dagen er kortere enn valgene. Den mørkeste av de to gjelder. */
    @Test fun shortDay() { val t = Twilight(120, 120, 30); assertEquals(80 / 150.0, t.sunUp(40, 80).dark, 1e-9) }
}

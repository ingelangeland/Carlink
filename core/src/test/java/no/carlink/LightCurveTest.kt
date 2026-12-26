package no.carlink

import org.junit.Assert.*
import org.junit.Test

class LightCurveTest {
    /** Slik lyset ble regnet ut til og med 3.11.0-beta-rettet, skrevet av derfra. */
    private fun old(curve: Int, x: Double) = when (curve) { 1 -> x * x; 2 -> 1 - (1 - x) * (1 - x); 3 -> x * x * (3 - 2 * x); else -> x }
    private fun before(x: Double, dawn: Boolean, curve: Int, same: Boolean) = if (dawn && same) 1 - old(curve, 1 - x) else old(curve, x)

    @Test fun likeBeforeUntilAMorningIsChosen() {
        for (dawn in listOf(false, true)) for (same in listOf(false, true)) for (evening in 0..3) for (i in 0..1000) {
            val x = i / 1000.0
            assertEquals("$dawn $same $evening $x", before(x, dawn, evening, same), LightCurve.dark(x, dawn, evening, LightCurve.morning(null, evening, same)), 1e-9)
        }
    }

    @Test fun morningIsFreeOfTheEvening() {
        for (m in 0..3) for (e in 0..3) for (same in listOf(false, true)) assertEquals(m, LightCurve.morning(m, e, same))
        for (e in 0..3) for (m in 0..3) for (i in 0..20) assertEquals(old(e, i / 20.0), LightCurve.dark(i / 20.0, false, e, m), 0.0)      // kvelden røres aldri
    }

    /** Kurven som tegnes i menyen (fra natt til dag) er det lyset gjør: «Slow, then fast» har kommet kort halvveis, «Fast, then slow» langt. */
    @Test fun theDrawnMorningIsTheRealOne() {
        for (m in 0..3) for (i in 0..100) { val t = i / 100.0; assertEquals(LightCurve.shape(m, t), 1 - LightCurve.dark(1 - t, true, 0, m), 1e-9) }
        assertEquals(0.25, 1 - LightCurve.dark(0.5, true, 0, 1), 1e-9); assertEquals(0.75, 1 - LightCurve.dark(0.5, true, 0, 2), 1e-9)
    }

    @Test fun names() = assertEquals(listOf("Steady", "Slow, then fast", "Fast, then slow", "Soft at both ends"), LightCurve.names)
}

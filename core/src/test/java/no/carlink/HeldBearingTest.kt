package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Retningen til kartet (PLAN 2.70). Forløpet og farten er fra ryggingen 22. desember 2026 kl. 21:59; stedet er oppdiktet. */
class HeldBearingTest {
    private val said = ArrayList<String>()
    private val h = HeldBearing { said += it }
    private var t = 400_000_000L
    private var north = 0.0
    /** Ett sekund. [b] null = telefonen oppgir ingen retning. */
    private fun go(b: Int?, speed: Float, r: Boolean? = false, acc: Float = 6f, move: Double = 0.0, wait: Long = 1000): Int? {
        t += wait; north += move
        return h.next(Hub.Loc(60.0 + north / 111_320, 5.0, (b ?: 0).toFloat(), speed, b != null, acc, 10.0), r, t).bearing?.toInt()
    }
    private fun drive(b: Int, s: Int = 3) { repeat(s) { assertEquals(b, go(b, 12f)) } }

    @Test fun drivingIsAsBefore() { for (b in listOf(10, 40, 90, 350, 5)) assertEquals(b, go(b, 12f)); assertEquals(emptyList<String>(), said) }

    @Test fun reversingAndForwardAgain() {
        drive(0); assertEquals(3, go(3, 2.85f)); assertEquals(3, go(5, 0.37f))
        assertEquals(3, go(9, 0.95f, true)); for (b in listOf(173, 175, 153, 146, 148, 155)) assertEquals(3, go(b, 1.6f, true))
        assertEquals(3, go(null, 0f)); assertEquals(3, go(null, 0f))
        assertEquals(3, go(170, 0.8f))                                  // telefonen henger etter
        assertEquals(3, go(170, 1.6f)); assertEquals(8, go(8, 1.6f)); assertEquals(20, go(20, 4f))
        assertEquals(listOf("direction to the map: held – the car stands still", "direction to the map: held – the car is in reverse", "direction to the map: the phone's again"), said)
    }
    /** Ut av en plass: rygger med 90° sving, og kjører fremover den nye veien. Rettes med første sikre posisjon. */
    @Test fun reversingWithATurn() {
        drive(0); go(null, 0f)
        for (b in listOf(180, 200, 225, 250, 270)) assertEquals(0, go(b, 1.4f, true))
        assertEquals(0, go(null, 0f)); assertEquals(0, go(85, 0.9f)); assertEquals(90, go(90, 1.7f)); assertEquals(92, go(92, 5f))
    }
    /** Svinger så brått at nesen snart peker dit den rygget: slippes senest etter 5 s. */
    @Test fun neverHeldForLong() {
        drive(0); go(null, 0f); go(180, 1.4f, true); go(null, 0f)
        for (i in 1..4) assertEquals(0, go(170, 3f)); assertEquals(170, go(170, 3f))
    }
    @Test fun queue() {
        drive(45)
        repeat(5) { repeat(20) { assertEquals(45, go(null, 0f)) }; assertEquals(47, go(47, 0.8f)); assertEquals(45, go(45, 2f)) }
    }
    @Test fun noDirectionInMotionIsHeld() { drive(45); assertEquals(45, go(null, 3f, move = 3.0)) }

    /** I tunnelen er bare nettets posisjon igjen: unøyaktig og uten fart. Den sier ikke at bilen står. */
    @Test fun tunnelWithoutGps() {
        drive(45); repeat(20) { assertNull(go(null, 0f, acc = 300f, move = 20.0)) }
        assertNull("flyttet 400 m usett", go(null, 0f)); assertEquals(120, go(120, 20f)); assertEquals(120, go(null, 0f))
    }
    @Test fun tunnelWithoutAnything() { drive(45); assertNull(go(null, 0f, move = 900.0, wait = 45_000)) }
    @Test fun phoneAwayForAWhile() { drive(45); assertNull(go(null, 0f, wait = 61_000)) }

    @Test fun nothingToHold() {
        assertNull(go(null, 0f)); assertEquals(170, go(170, 1.2f, true)); assertNull(go(null, 0f, true)); assertNull(go(null, 0f)); assertEquals(emptyList<String>(), said)
        assertEquals(170, go(170, 1f)); assertNull("for sakte til å huskes", go(null, 0f))
    }
    /** CarLink startet på nytt mens bilen rygget, og R ble kjent litt senere: retningen bakover må ikke beholdes som fremover. */
    @Test fun restartInReverse() {
        assertEquals(175, go(175, 1.8f, false)); assertEquals(175, go(175, 1.8f, false))
        assertEquals(170, go(170, 1.7f, true)); assertNull(go(null, 0f, true)); assertNull(go(null, 0f))
        assertEquals(5, go(5, 2f)); assertEquals(5, go(null, 0f))
    }
    @Test fun restartInReverseAlreadyKnown() { assertEquals(175, go(175, 1.8f, true)); assertNull(go(null, 0f, true)); assertNull(go(null, 0f)) }

    @Test fun tooOld() {
        drive(45); repeat(600) { assertEquals(45, go(null, 0f)) }; assertNull(go(null, 0f))
    }
    /** Bilens signaler mangler: alt som uten regelen. */
    @Test fun reverseUnknown() { drive(45); assertNull(go(null, 0f, null)); assertEquals(170, go(170, 1.5f, null)); assertNull(go(null, 0f, null)) }
    @Test fun straightBackIn() { drive(0); go(null, 0f); go(180, 1.4f, true); assertEquals(0, go(null, 0f)); assertEquals(0, go(182, 1.4f, true)); assertEquals(0, go(null, 0f)) }

    /** Rask giring: telefonens fart henger etter, og bilen ser ut til å være i fart når den settes i R. */
    @Test fun quickShift() { drive(0, 40); assertEquals(0, go(0, 2.8f, true)); assertEquals(0, go(180, 1.4f, true)) }

    @Test fun honestAccuracy() {
        fun acc(b: Float?, v: Float, r: Boolean): Float { t += 1000; return h.next(Hub.Loc(60.0, 5.0, b ?: 0f, v, b != null, 6f, 0.0), r, t).accuracy }
        assertEquals(10f, acc(0f, 12f, false)); assertEquals(20f, acc(null, 0f, false)); assertEquals(45f, acc(180f, 1f, true)); assertEquals(45f, acc(null, 0f, false)); assertEquals(10f, acc(0f, 3f, false))
    }
}

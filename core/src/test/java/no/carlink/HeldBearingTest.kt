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
    /**
     * 28. desember 2026 22:24, rammene fra bilen: N 18,34, D 18,74, signalet av 21,55, kameraprogrammet «ute» 21,9. Farten er fra loggen, retningen regnet av
     * posisjonene etterpå (snudd til 0 = der nesen sto). Sekundene 20 og 21 mangler i loggen og er satt inn.
     */
    private fun quickOut(gear: Boolean): List<Int?> {
        val b = HeldBearing.Backing(); fun r(known: Boolean) = b.now(known)
        drive(0, 8); go(null, 0f, r(false)); b.gear(CarFrames.gear(CarFrames.bytes("51 8 0 20 1 0 81 0 0 0".split(' ')))); b.camera()
        go(null, 0f, r(true)); for (x in listOf(181, 180, 178)) assertEquals("i R", 0, go(x, 1.21f, r(true)))
        if (gear) for (f in listOf("51 8 0 30 1 0 81 0 0 0", "51 8 0 40 1 0 81 0 0 0")) b.gear(CarFrames.gear(CarFrames.bytes(f.split(' '))))
        assertEquals(0, go(null, 0f, r(true))); assertEquals("for sakte ennå", 0, go(290, 0.6f, r(true))); assertEquals(0, go(291, 1.2f, r(true)))
        return listOf(291 to 1.78f, 292 to 2.24f, 291 to 3.27f, 290 to 3.76f, 291 to 3.36f, 296 to 2.59f, 316 to 2.91f).map { (x, v) -> go(x, v, r(false)) }
    }
    @Test fun forwardInDIsNeverTakenForBackwards() {
        assertEquals("uten giret, som i bilen: holdt i 6 s", listOf(0, 0, 0, 0, 0, 296, 316), quickOut(false)); t += 700_000; said.clear()
        assertEquals("med giret: første sikre posisjon", listOf(291, 292, 291, 290, 291, 296, 316), quickOut(true))
    }
    @Test fun onlyDEndsTheReversing() {
        val b = HeldBearing.Backing(); val r = { b.now(true) }
        assertEquals(true, r()); for (g in listOf(CarFrames.GEAR_R, CarFrames.GEAR_N, CarFrames.GEAR_P, 0)) { b.gear(g); assertEquals("$g", true, r()); assertEquals(false, b.now(false)) }
        b.gear(CarFrames.GEAR_D); assertEquals(false, r()); b.gear(CarFrames.GEAR_R); assertEquals("i R igjen", true, r())
        b.gear(CarFrames.GEAR_D); assertEquals(false, r()); b.camera(); assertEquals("ny rygging, R falt bort", true, r())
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

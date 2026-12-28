package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Byttet mellom telefonens og skjermens egen GPS (PLAN 2.70 del 2), med en Android 9 som oppfører seg som i bilen. */
class GpsHandoverTest {
    private var t = 400_000_000L
    private val said = ArrayList<String>()

    /** Skjermens Android: den ekte GPS-en, og telefonens når den er lagt inn. Lever videre når CarLink stoppes. */
    private inner class Android : GpsHandover.Os {
        var phones = false
        var ownOnAt = Long.MIN_VALUE / 2
        /** Kortest den ekte har vært på før den ble slått av. Under 3,3 s stoppet den ikke alltid i bilen. */
        var shortest = Long.MAX_VALUE
        var frees = 0; var denials = 0; val errors = ArrayList<Exception>()
        var freeThrows: Exception? = null; var takeThrows: Exception? = null
        /** Feilen kommer etter at den er lagt inn. */
        var takeThrowsLate: Exception? = null
        var freeFails = 0
        override fun free(): Boolean {
            frees++
            if (freeFails > 0) { freeFails--; throw IllegalStateException("free") }
            freeThrows?.let { throw it }
            if (!phones) return false
            phones = false; ownOnAt = t; return true
        }
        override fun take() {
            takeThrows?.let { throw it }
            check(!phones) { "already exists" }
            phones = true; shortest = minOf(shortest, t - ownOnAt)
            takeThrowsLate?.let { throw it }
        }
        override fun denied() { denials++ }
        override fun failed(e: Exception) { errors += e }
    }
    private val os = Android()
    private var h = GpsHandover(os, { t }) { said += it }
    private var pushed = 0
    private var on = true
    private var sending = true
    private var pushThrows: Exception? = null

    /** [s] sekunder: telefonen sender hvert sekund, og sjekken går hvert femte. */
    private fun go(s: Int) = repeat(s) {
        t += 1000
        if (sending) h.phone(on) { pushThrows?.let { e -> throw e }; check(os.phones); pushed++ }
        if (t / 1000 % 5 == 0L) h.check(on)
    }
    private fun away(s: Int) { sending = false; go(s); sending = true }
    private fun newCarLink() { h = GpsHandover(os, { t }) { said += it }; h.start(on) }
    /** Sekunder til telefonens er inne igjen. */
    private fun untilPhone(): Int { var n = 0; while (!os.phones) { go(1); n++; assertTrue("aldri", n < 200) }; return n }
    private fun clean() = assertTrue("byttet etter ${os.shortest} ms", os.shortest >= GpsHandover.OWN_MIN_MS)

    @Test fun ordinaryStart() {
        h.start(true); go(4); assertFalse(os.phones); go(1); assertTrue(os.phones); assertEquals(1, pushed)
        go(600); assertTrue(os.phones); assertEquals(601, pushed)
        assertEquals(listOf("GPS for the other apps: the phone's – the screen's own was in use for 5.0 s"), said)
    }

    @Test fun carLinkRestartsWhileDriving() {
        h.start(true); go(30); assertTrue(os.phones)
        newCarLink(); assertFalse("det som lå igjen, er borte med en gang", os.phones)
        assertEquals("GPS for the other apps: the screen's own – what was left from before is removed", said.last())
        assertEquals(5, untilPhone()); clean()
    }

    @Test fun leftoverIsRemovedAlsoWhenTheSettingIsOff() { os.phones = true; on = false; h.start(false); assertFalse(os.phones); go(60); assertFalse(os.phones); assertEquals(0, pushed) }

    @Test fun phoneNeverComes() { os.phones = true; h.start(true); away(600); assertFalse(os.phones); assertEquals(1, os.frees) }

    @Test fun phoneGoesQuiet() {
        h.start(true); go(20); val last = t; away(9); assertTrue(os.phones)
        away(6); assertFalse(os.phones); assertTrue(os.ownOnAt - last in 10_000L..15_000L)
        assertTrue(said.last(), said.last().startsWith("GPS for the other apps: the screen's own – no position from the phone for 1"))
    }

    /** Hullet etter en tunnel: hvor lenge telefonens posisjon mangler etter at den er tilbake. Prøvd for alle fem plasseringer av sjekken. */
    @Test fun gapAfterATunnel() {
        for (shift in 0..4) for (gone in listOf(9, 11, 14, 20)) {
            newCarLink(); go(20 + shift); assertTrue(os.phones)
            val before = pushed; away(gone)
            // Første posisjon kommer etter ett sekund, så den som ikke måtte vente, bruker 1
            var n = 0; while (pushed == before) { go(1); n++ }
            assertTrue("borte $gone s, plass $shift: $n s", (n - 1) * 1000 <= GpsHandover.OWN_MIN_MS)
            if (gone == 9) assertEquals(1, n)
            h.release("test"); go(30); clean()
        }
    }

    @Test fun phoneDropsOutAgainAndAgain() {
        h.start(true); go(10)
        repeat(40) { h.release("network error"); go(it % 9); away(it % 13) }
        repeat(20) { away(11); go(3) }
        clean(); go(20); assertTrue(os.phones)
    }

    /** Lang tunnel: skjermens egen er inne, og et enkelt livstegn fra telefonen er ikke nok. */
    @Test fun longTunnel() {
        h.start(true); go(20); away(60); assertFalse(os.phones)
        repeat(5) { go(1); assertFalse(os.phones); away(20) }
        assertEquals(2, untilPhone()); clean()
    }

    @Test fun exactlyOnTheLimits() {
        val push = { pushed++; Unit }
        h.start(true); t += 1; h.phone(true, push); t += 4998; h.phone(true, push); assertFalse(os.phones)
        t += 1; h.phone(true, push); assertTrue(os.phones)
        t += 9_999; h.check(true); assertTrue(os.phones)
        t += 1; h.phone(true, push); h.check(true); assertTrue("posisjonen kom først", os.phones)
        t += 10_000; h.check(true); assertFalse(os.phones)
    }

    /** Ved tilkobling kommer den siste telefonen husker, fra GPS og nett i samme øyeblikk. De kan være gamle. */
    @Test fun rememberedPositionsAreNotFresh() {
        h.start(true); t += 60_000; h.phone(true) { pushed++ }; t += 5; h.phone(true) { pushed++ }; assertFalse(os.phones)
        t += 995; h.phone(true) { pushed++ }; assertTrue(os.phones); assertEquals(1, pushed)
    }

    @Test fun settingOffAndOn() {
        h.start(true); go(20); on = false; go(1); assertFalse(os.phones); assertTrue(said.last().endsWith("turned off in Settings"))
        go(1); on = true; assertEquals(4, untilPhone()); clean()
        on = false; away(5); assertFalse("også uten posisjoner", os.phones)
    }

    @Test fun carOffAndOn() {
        h.start(true); go(20); h.release("car switched off"); assertFalse(os.phones); assertEquals("GPS for the other apps: the screen's own – car switched off", said.last())
        val n = os.frees; repeat(3) { h.release("CarLink stopped") }; assertEquals(n, os.frees)
        go(2); assertFalse(os.phones); t += 3_600_000; assertEquals(2, untilPhone()); clean()
    }

    @Test fun clockNearZero() { t = 0; h.start(true); go(4); assertFalse(os.phones); go(1); assertTrue(os.phones); away(15); assertFalse(os.phones) }
    @Test fun clockNearZeroWithoutPhone() { t = 0; h.check(true); assertEquals(1, os.frees); away(30); assertEquals(1, os.frees) }

    @Test fun removingFailsOnce() { h.start(true); go(20); os.freeFails = 1; h.release("network error"); assertFalse(os.phones); assertTrue(os.errors.isEmpty()) }
    @Test fun removingFailsForAWhile() {
        h.start(true); go(20); os.freeFails = 4; h.release("network error"); assertTrue(os.phones)
        assertTrue(said.last(), said.last().contains("could not be let in yet")); assertEquals(1, os.errors.size)
        away(200); assertFalse("prøves igjen av sjekken", os.phones); untilPhone(); clean()
    }

    @Test fun addingFails() {
        os.takeThrows = IllegalStateException(); h.start(true); go(50); assertFalse(os.phones); assertEquals(1, os.errors.size)
        go(60); assertEquals("ett forsøk i minuttet", 2, os.errors.size)
        os.takeThrows = null; go(60); assertTrue(os.phones)
    }
    @Test fun addingFailsHalfway() { os.takeThrowsLate = IllegalStateException(); h.start(true); go(20); assertFalse("skjermens egen er fri", os.phones); assertEquals(0, pushed) }
    @Test fun sendingFails() {
        h.start(true); go(20); pushThrows = IllegalArgumentException(); go(5); assertFalse(os.phones); assertEquals(1, os.errors.size)
        assertTrue(said.last().endsWith("Android refused the phone's")); pushThrows = null; go(61); assertTrue(os.phones); clean()
    }

    /** Ny installasjon: CarLink er ikke valgt ennå. Første nei ber om lov, og da kommer telefonens inn litt etter. */
    @Test fun notAllowedYet() {
        os.freeThrows = SecurityException(); os.takeThrows = SecurityException(); h.start(true); assertEquals(1, os.denials)
        os.freeThrows = null; os.takeThrows = null; assertTrue(untilPhone() <= 11); assertEquals(1, os.denials); assertTrue(os.errors.isEmpty())
    }
    @Test fun neverAllowed() { os.freeThrows = SecurityException(); h.start(true); go(600); assertTrue("${os.denials}", os.denials in 2..12); assertFalse(os.phones) }
    @Test fun notAllowedAndTurnedOffIsSilent() { on = false; os.freeThrows = SecurityException(); h.start(false); go(600); assertEquals(0, os.denials); assertTrue(os.errors.isEmpty() && said.isEmpty()) }
}

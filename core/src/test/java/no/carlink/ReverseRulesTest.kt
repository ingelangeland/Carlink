package no.carlink

import no.carlink.ReverseRules.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Meldingene og tidene er fra bilen 20.–23. desember 2026 (sekunder etter hele minuttet). */
class ReverseRulesTest {
    private fun b(s: String) = CarFrames.bytes(s.split(' '))

    /** 22. desember 11:44:31–11:45:15: D → N → R, 42 s i revers, → P. Kameraprogrammet: inn 32,894, ut 75,395. */
    private val drive = listOf(
        31.13 to "12 8 80 0 ff 10 0 0", 28.57 to "51 8 0 40 1 0 81 0", 31.772 to "51 8 0 30 1 0 81 0", 32.296 to "51 8 0 30 1 0 80 0",
        32.381 to "12 8 0 40 ff 10 0 0", 32.675 to "51 8 0 20 1 0 80 0", 32.878 to "a 4 e0 0 80 0", 32.985 to "12 8 0 0 ff 10 0 0",
        33.53 to "12 8 80 0 ff 10 0 0", 33.88 to "12 8 c0 0 ff 10 0 0", 66.78 to "51 8 0 20 1 0 81 0", 68.08 to "12 8 40 0 ff 10 0 0",
        69.29 to "a 4 e0 0 0 0", 71.075 to "51 8 0 10 1 0 81 0", 72.78 to "12 8 0 0 ff 10 0 0", 75.031 to "a 4 a0 0 0 0").sortedBy { it.first }

    @Test fun frame12IsNotReverse() {
        // Mens bilen rygget (33–71 s) sto «12» på 0 0, 80 0, c0 0 og 40 0. «40 0» som «ute av revers» ville dekket kameraet 3 s for tidlig
        val at40 = drive.first { it.second.startsWith("12 8 40 0") }.first
        val gear = drive.last { it.first <= at40 && it.second.startsWith("51") }.second
        val signal = drive.last { it.first <= at40 && it.second.startsWith("a ") }.second
        assertEquals(CarFrames.GEAR_R, CarFrames.gear(b(gear)))
        assertEquals(true, CarFrames.reverseSignal(b(signal)))
        // «0 40» er fri (N), før revers
        assertEquals(CarFrames.GEAR_N, CarFrames.gear(b(drive.last { it.first <= 32.381 && it.second.startsWith("51") }.second)))
    }

    @Test fun gearAndSignalOnRealFrames() {
        assertEquals("PRND", listOf("51 8 0 10 1 0 81 0", "51 8 0 20 1 0 80 0", "51 8 0 30 1 0 81 0", "51 8 0 40 1 2 80 0").joinToString("") { CarFrames.gearName(CarFrames.gear(b(it))) })
        for (s in listOf("51 8 0 0 1 0", "51 8 0 zz 1 0", "51 7 0 20 1 0", "12 8 0 20 1 0")) assertEquals(s, 0, CarFrames.gear(b(s)))
        assertEquals(true, CarFrames.reverseSignal(b("a 4 e0 0 80 0")))
        for (s in listOf("a 4 a0 0 0 0", "a 4 80 40 0 0", "a 4 0 0 0 0", "a 4 20 0 0 0")) assertEquals(s, false, CarFrames.reverseSignal(b(s)))
        for (s in listOf("a 4 zz 0", "a 5 e0 0", "12 8 e0 0")) assertNull(s, CarFrames.reverseSignal(b(s)))
        // Dørene leses som før av samme melding
        assertEquals(0x40, CarFrames.doors(b("a 4 e0 40 0 0")))
    }

    @Test fun traceTellsWhoWasLate() {
        val t = ReverseTrace(); val log = ArrayList<String>()
        for ((s, f) in drive) {
            val ms = (s * 1000).toLong(); val x = b(f)
            CarFrames.gear(x).let { if (it != 0) t.gear(it, ms)?.let(log::add) }
            CarFrames.reverseSignal(x)?.let { t.signal(it, ms)?.let(log::add) }
        }
        assertEquals(listOf("gear N → R", "the car's reverse signal on", "gear R → P", "the car's reverse signal off"), log)
        assertEquals("gear P 4.3 s before, car's signal off 0.4 s before", t.cameraOut(75_395))
    }

    @Test fun traceWithoutSignals() {
        val t = ReverseTrace()
        assertEquals("gear not seen, car's signal not seen", t.cameraOut(1000))
        assertNull(t.signal(false, 1)); assertNull(t.gear(CarFrames.GEAR_D, 1)); assertNull(t.gear(CarFrames.GEAR_P, 2))
        t.gear(CarFrames.GEAR_R, 3); t.signal(true, 3)
        assertEquals("gear still R, car's signal still on", t.cameraOut(1000))
    }

    @Test fun afterReversingAsBefore() {
        // Uten Hjem-trykk: nøyaktig regelen fra før, i alle tilfeller
        for (i in 0 until 16) {
            val front = i and 1 != 0; val before = i and 2 != 0; val asked = i and 4 != 0; val call = i and 8 != 0
            val old = if (!front || before || asked || call) After.STAY else After.BACK
            assertEquals("$front $before $asked $call", old, ReverseRules.after(front, false, before, asked, call))
        }
    }

    @Test fun homePressedWhileReversing() {
        // 23. desember 15:54:28 og :35: ett trykk over kameraet gjorde ingenting. Nå kommer hjemmeskjermen når bilen er ute av revers …
        assertEquals(After.HOME, ReverseRules.after(true, true, false, false, false))
        // … også når bilens system sto fremme fra før eller nettopp ble bedt om, men ikke midt i en samtale der, eller når noe annet er fremme
        assertEquals(After.HOME, ReverseRules.after(true, true, true, true, false))
        assertEquals(After.STAY, ReverseRules.after(true, true, false, false, true))
        assertEquals(After.STAY, ReverseRules.after(false, true, false, false, false))
    }

    @Test fun forwardAndBackQuickly() {
        // Bilens system fremme i over 4 s før ryggingen: det skal stå etterpå
        assertTrue(ReverseRules.carBefore(true, false, 60_000, 1_000_000))
        assertFalse(ReverseRules.carBefore(true, false, 300, 1_000_000))
        assertFalse(ReverseRules.carBefore(true, true, 60_000, 1_000_000))
        assertFalse(ReverseRules.carBefore(false, false, 60_000, 1_000_000))
        // CarLink ble nettopp bedt fram, men ryggebildet står ennå da det rygges igjen: det er ikke bilens system «fra før»
        assertFalse(ReverseRules.carBefore(true, false, 42_000, 400))
        assertNotEquals(After.STAY, ReverseRules.after(true, false, ReverseRules.carBefore(true, false, 42_000, 400), false, false))
    }
}

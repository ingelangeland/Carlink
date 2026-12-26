package no.carlink

import no.carlink.ReverseFlow.Do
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

    // ---- ReverseFlow (PLAN 2.39)
    private val R = CarFrames.GEAR_R; private val P = CarFrames.GEAR_P; private val N = CarFrames.GEAR_N; private val D = CarFrames.GEAR_D
    private fun inReverse() = ReverseFlow().apply { gear(P); signal(false); gear(R); signal(true); assertEquals(Do.BEGIN, camera(true)) }

    /** Kjør ekte tider (ms). Gir hva som skjedde og når. */
    private fun run(vararg ev: Pair<Int, String>): List<Pair<Int, Do>> {
        val f = ReverseFlow().apply { gear(P); signal(false) }
        return ev.map { (t, e) -> t to when (e) {
            "R" -> f.gear(R); "P" -> f.gear(P); "N" -> f.gear(N); "D" -> f.gear(D)
            "on" -> f.signal(true); "off" -> f.signal(false); "cam1" -> f.camera(true); else -> f.camera(false)
        } }.filter { it.second != Do.NOTHING }
    }

    @Test fun realReversalsComeBackAtTheSignal() {
        // 25. desember 00:36 (signal, kamera, gir), 18:26 (gir, signal, kamera) og 21:25:39; 00:28 ut gjennom N til D
        assertEquals(listOf(32837 to Do.BEGIN, 102739 to Do.BACK_EARLY),
            run(32836 to "on", 32837 to "cam1", 33046 to "R", 101637 to "P", 102739 to "off", 103737 to "cam0"))
        assertEquals(listOf(908 to Do.BEGIN, 3117 to Do.BACK_EARLY), run(692 to "R", 884 to "on", 908 to "cam1", 2490 to "P", 3117 to "off", 3485 to "cam0"))
        assertEquals(listOf(39601 to Do.BEGIN, 42390 to Do.BACK_EARLY), run(39594 to "on", 39601 to "cam1", 39694 to "R", 41790 to "P", 42390 to "off", 43480 to "cam0"))
        assertEquals(listOf(38123 to Do.BEGIN, 45022 to Do.BACK_EARLY),
            run(38122 to "on", 38123 to "cam1", 38307 to "R", 43701 to "N", 43900 to "D", 45022 to "off", 45585 to "cam0"))
    }

    @Test fun cameraFirstDoesNotCountOldValuesAsOut() {
        // Kameraprogrammet først, mens gir og signal ennå sier P/av fra før: ingen retur
        assertEquals(listOf(0 to Do.BEGIN, 900 to Do.BACK_EARLY), run(0 to "cam1", 20 to "on", 200 to "R", 500 to "P", 900 to "off", 1500 to "cam0"))
        assertEquals(listOf(0 to Do.BEGIN, 1500 to Do.BACK), run(0 to "cam1", 100 to "P", 200 to "off", 1500 to "cam0"))
    }

    @Test fun signalBeforeGearAndGearBeforeSignal() {
        val a = inReverse(); assertEquals(Do.NOTHING, a.signal(false)); assertTrue(a.active); assertEquals(Do.BACK_EARLY, a.gear(D))
        val b = inReverse(); assertEquals(Do.NOTHING, b.gear(P)); assertTrue(b.active); assertEquals(Do.BACK_EARLY, b.signal(false))
    }

    @Test fun straightIntoReverseAgain() {
        for (first in listOf("R", "on")) {
            assertEquals(first, listOf(0 to Do.BEGIN, 1000 to Do.BACK_EARLY, 1300 to Do.REOPEN),
                run(-9 to "R", -5 to "on", 0 to "cam1", 600 to "P", 1000 to "off", 1300 to first))
            // … og den sene «ute»-meldingen kommer mens bilen står i R: kameraet står. Så melder kameraprogrammet revers selv, og ferdig
            assertEquals(first, listOf(0 to Do.BEGIN, 1000 to Do.BACK_EARLY, 1300 to Do.REOPEN, 1600 to Do.KEEP, 4000 to Do.BACK_EARLY),
                run(-9 to "R", -5 to "on", 0 to "cam1", 600 to "P", 1000 to "off", 1300 to first, 1500 to (if (first == "R") "on" else "R"),
                    1600 to "cam0", 2200 to "cam1", 3500 to "P", 4000 to "off", 4600 to "cam0"))
        }
        // R → D → R og P → R → P → R raskt, kameraprogrammet sier aldri «ute» imellom
        assertEquals(listOf(0 to Do.BEGIN, 500 to Do.BACK_EARLY, 700 to Do.REOPEN, 1200 to Do.BACK_EARLY, 1500 to Do.REOPEN),
            run(-9 to "R", -5 to "on", 0 to "cam1", 300 to "N", 400 to "D", 500 to "off", 700 to "R", 800 to "on", 1000 to "P", 1200 to "off", 1500 to "R", 1600 to "on"))
    }

    @Test fun cameraProgramOutWhileCarSaysR() {
        val f = inReverse()
        assertEquals(Do.KEEP, f.camera(false)); assertTrue(f.held)
        assertEquals(Do.NOTHING, f.gear(P)); assertTrue(f.active)          // signalet sier fortsatt R
        assertEquals(Do.BACK, f.signal(false)); assertFalse(f.active); assertFalse(f.early)
        assertEquals(Do.NOTHING, f.camera(false))
        // Bare giret kjent
        val g = ReverseFlow(); g.gear(R); g.camera(true)
        assertEquals(Do.KEEP, g.camera(false)); assertEquals(Do.BACK, g.gear(P))
        // Bilen blir stille: kameraprogrammet bestemmer
        val h = inReverse(); assertEquals(Do.NOTHING, h.carSilent()); assertTrue(h.active); assertEquals(Do.BACK, h.camera(false))
        val i = inReverse(); i.camera(false); assertEquals(Do.BACK, i.carSilent()); assertFalse(i.carSaysR)
    }

    @Test fun missingOrOldSignalsWaitForTheCameraProgram() {
        val noGear = ReverseFlow(); noGear.signal(true); noGear.camera(true)
        assertEquals(Do.NOTHING, noGear.signal(false)); assertEquals(Do.BACK, noGear.camera(false))
        val noSignal = ReverseFlow(); noSignal.gear(R); noSignal.camera(true)
        assertEquals(Do.NOTHING, noSignal.gear(P)); assertEquals(Do.BACK, noSignal.camera(false))
        val nothing = ReverseFlow(); nothing.camera(true); assertEquals(Do.BACK, nothing.camera(false))
        // «Ute av R» som kom for sent gis som ukjent
        val late = inReverse(); late.gear(0); assertEquals(Do.NOTHING, late.signal(false)); assertEquals(Do.BACK_EARLY, late.gear(P))
        val late2 = inReverse(); late2.gear(P); assertEquals(Do.NOTHING, late2.signal(null)); assertEquals(Do.BACK, late2.camera(false))
        // Uten kameraprogrammet gjør girspaken ingenting
        val idle = ReverseFlow(); assertEquals(Do.NOTHING, idle.gear(R)); assertEquals(Do.NOTHING, idle.signal(true)); assertFalse(idle.active)
    }

    /** Alle rekkefølger av 7 hendelser (8 mulige, over 2 millioner): kameraet mangler aldri mens bilen er i revers, og det kommer aldri to returer på rad. */
    @Test fun noOrderLeavesTheCarInReverseWithoutTheCamera() {
        var n = 0
        val ev = IntArray(7)
        while (true) {
            val f = ReverseFlow().apply { gear(P); signal(false) }
            var gear = P; var signal: Boolean? = false; var cam = false; var shown = false
            for (e in ev) {
                val was = shown
                val d = when (e) {
                    0 -> { gear = R; f.gear(R) }; 1 -> { gear = P; f.gear(P) }; 2 -> { gear = 0; f.gear(0) }
                    3 -> { signal = true; f.signal(true) }; 4 -> { signal = false; f.signal(false) }; 5 -> { signal = null; f.signal(null) }
                    6 -> { cam = true; f.camera(true) }; else -> { cam = false; f.camera(false) }
                }
                when (d) {
                    Do.BEGIN, Do.REOPEN, Do.KEEP -> shown = true
                    Do.BACK, Do.BACK_EARLY -> { if (!was) throw AssertionError("two returns ${ev.toList()}"); shown = false }
                    Do.NOTHING -> Unit
                }
                val r = gear == R || signal == true
                if (shown != f.active) throw AssertionError("shown ${ev.toList()}")
                if (r && (cam || was) && !shown) throw AssertionError("no camera in reverse ${ev.toList()}")
                if (d == Do.BACK_EARLY && (gear != P || signal != false || !cam)) throw AssertionError("back on uncertain signals ${ev.toList()}")
                if (!r && !cam && shown) throw AssertionError("camera left behind ${ev.toList()}")
            }
            n++
            var i = 0
            while (i < ev.size) { if (++ev[i] < 8) break; ev[i++] = 0 }
            if (i == ev.size) break
        }
        assertEquals(2_097_152, n)
    }

    @Test fun logTellsHowLongItTook() {
        val t = ReverseTrace(); assertEquals("gear not seen, signal not seen", t.since(5))
        t.gear(R, 100); t.signal(true, 100); t.gear(P, 38_408); t.signal(false, 39_217)      // 26. desember 13:10
        assertEquals("809 ms after gear P, 0 ms after the reverse signal went off", t.since(39_217))
    }

    /** Hele opptaket fra bilen 20. desember (samme fil som avspillingen på GitHub), med kameraprogrammets meldinger fra CarLinks logg lagt inn. */
    @Test fun recordingFromTheCar() {
        val at0 = 1797791624.0 - (19 * 3600 + 33 * 60 + 44)          // 19:33:44 i loggen
        fun clock(h: Int, m: Int, s: Double) = at0 + h * 3600 + m * 60 + s
        val frames = java.io.File("../tools/simulering/bilsignaler-20261220.txt").readLines().filter { "rxData:" in it }.map { it.substringBefore(' ').toDouble() to it }
        assertTrue(frames.size > 2500)
        val all = (frames + listOf(clock(19, 40, 35.097) to "cam1", clock(19, 40, 41.533) to "cam0")).sortedBy { it.first }
        val f = ReverseFlow(); val out = ArrayList<Pair<Double, Do>>(); val doors = ArrayList<Int>()
        for ((t, l) in all) {
            if (l == "cam1" || l == "cam0") { f.camera(l == "cam1").let { if (it != Do.NOTHING) out += t to it }; continue }
            val x = CarFrames.bytes(CarFrames.payload(l)!!.split(' ')); if (x.size < 4) continue
            CarFrames.gear(x).let { if (it != 0) f.gear(it).let { d -> if (d != Do.NOTHING) out += t to d } }
            CarFrames.reverseSignal(x)?.let { f.signal(it).let { d -> if (d != Do.NOTHING) out += t to d } }
            CarFrames.doors(x).let { if (it >= 0 && doors.lastOrNull() != it) doors += it }
        }
        assertEquals(listOf(Do.BEGIN, Do.BACK_EARLY), out.map { it.second })
        assertEquals("s før kameraprogrammet", 1.08, clock(19, 40, 41.533) - out[1].first, 0.02)
        assertTrue("dørene leses som før", doors.size > 5)
        assertFalse(f.active)
    }

    // ---- Stripen over støyen (PLAN 2.40)
    @Test fun noiseIsCoveredOnlyOverTheCameraInReverse() {
        assertEquals(6, ReverseRules.NOISE_PX)
        assertTrue(ReverseRules.coverNoise(true, true, 1920, 720))
        assertFalse(ReverseRules.coverNoise(false, true, 1920, 720))      // bilens system uten revers
        assertFalse(ReverseRules.coverNoise(true, false, 1920, 720))      // CarLink eller en app
        assertFalse(ReverseRules.coverNoise(true, true, 1280, 720)); assertFalse(ReverseRules.coverNoise(true, true, 1920, 1080))
    }

    @Test fun noiseCoverIsGoneAfterEveryReversal() {
        fun up(f: ReverseFlow) = ReverseRules.coverNoise(f.active, true, 1920, 720)
        val f = inReverse(); assertTrue(up(f))
        f.gear(P); assertTrue(up(f)); f.signal(false); assertFalse(up(f))
        f.gear(R); assertTrue(up(f)); f.camera(false); assertTrue(up(f)); f.gear(P); assertFalse(up(f))      // R–P–R, sen «ute»
        assertFalse(up(ReverseFlow().apply { gear(R); signal(true) }))                                         // CarLink startet på nytt i revers
        val off = inReverse(); off.camera(false); assertTrue(up(off)); off.carSilent(); assertFalse(up(off))   // bilen av i revers
    }
}

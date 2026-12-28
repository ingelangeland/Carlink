package no.carlink

import no.carlink.ReverseFlow.Do
import no.carlink.ReverseRules.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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
        assertEquals(listOf("gear N → R", "the car's reverse signal on", "gear R → P", "the car's reverse signal off, 3956 ms after gear P"), log)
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

    @Test fun realReversalsComeBackAtTheGear() {
        // 25. desember 00:36 (signal, kamera, gir), 18:26 (gir, signal, kamera) og 21:25:39; 00:28 ut gjennom N til D
        assertEquals(listOf(32837 to Do.BEGIN, 101637 to Do.BACK_EARLY),
            run(32836 to "on", 32837 to "cam1", 33046 to "R", 101637 to "P", 102739 to "off", 103737 to "cam0"))
        assertEquals(listOf(908 to Do.BEGIN, 2490 to Do.BACK_EARLY), run(692 to "R", 884 to "on", 908 to "cam1", 2490 to "P", 3117 to "off", 3485 to "cam0"))
        assertEquals(listOf(39601 to Do.BEGIN, 41790 to Do.BACK_EARLY), run(39594 to "on", 39601 to "cam1", 39694 to "R", 41790 to "P", 42390 to "off", 43480 to "cam0"))
        assertEquals(listOf(38123 to Do.BEGIN, 43701 to Do.BACK_EARLY),
            run(38122 to "on", 38123 to "cam1", 38307 to "R", 43701 to "N", 43900 to "D", 45022 to "off", 45585 to "cam0"))
    }

    @Test fun cameraFirstDoesNotCountOldValuesAsOut() {
        // Kameraprogrammet først, mens gir og signal ennå sier P/av fra før: ingen retur
        assertEquals(listOf(0 to Do.BEGIN, 500 to Do.BACK_EARLY), run(0 to "cam1", 20 to "on", 200 to "R", 500 to "P", 900 to "off", 1500 to "cam0"))
        assertEquals(listOf(0 to Do.BEGIN, 1500 to Do.BACK), run(0 to "cam1", 100 to "P", 200 to "off", 1500 to "cam0"))
    }

    @Test fun signalBeforeGearAndGearBeforeSignal() {
        val a = inReverse(); assertEquals(Do.NOTHING, a.signal(false)); assertTrue(a.active); assertEquals(Do.BACK_EARLY, a.gear(D))
        val b = inReverse(); assertEquals(Do.BACK_EARLY, b.gear(P)); assertEquals(Do.NOTHING, b.signal(false)); assertFalse(b.active)
    }

    @Test fun straightIntoReverseAgain() {
        for (first in listOf("R", "on")) {
            assertEquals(first, listOf(0 to Do.BEGIN, 600 to Do.BACK_EARLY, 1300 to Do.REOPEN),
                run(-9 to "R", -5 to "on", 0 to "cam1", 600 to "P", 1000 to "off", 1300 to first))
            // … og den sene «ute»-meldingen kommer mens bilen står i R: kameraet står. Så melder kameraprogrammet revers selv, og ferdig
            assertEquals(first, listOf(0 to Do.BEGIN, 600 to Do.BACK_EARLY, 1300 to Do.REOPEN, 1600 to Do.KEEP, 3500 to Do.BACK_EARLY),
                run(-9 to "R", -5 to "on", 0 to "cam1", 600 to "P", 1000 to "off", 1300 to first, 1500 to (if (first == "R") "on" else "R"),
                    1600 to "cam0", 2200 to "cam1", 3500 to "P", 4000 to "off", 4600 to "cam0"))
        }
        // R → D → R og P → R → P → R raskt, kameraprogrammet sier aldri «ute» imellom
        assertEquals(listOf(0 to Do.BEGIN, 300 to Do.BACK_EARLY, 700 to Do.REOPEN, 1000 to Do.BACK_EARLY, 1500 to Do.REOPEN),
            run(-9 to "R", -5 to "on", 0 to "cam1", 300 to "N", 400 to "D", 500 to "off", 700 to "R", 800 to "on", 1000 to "P", 1200 to "off", 1500 to "R", 1600 to "on"))
    }

    @Test fun cameraProgramOutWhileCarSaysR() {
        val f = inReverse()
        assertEquals(Do.KEEP, f.camera(false)); assertTrue(f.held)
        assertEquals(Do.BACK, f.gear(P)); assertFalse(f.active); assertFalse(f.early)
        assertEquals(Do.NOTHING, f.signal(false)); assertFalse(f.watch)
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
        val late2 = inReverse(); late2.signal(null); assertEquals(Do.NOTHING, late2.gear(P)); assertEquals(Do.BACK, late2.camera(false))
        // Uten kameraprogrammet gjør girspaken ingenting
        val idle = ReverseFlow(); assertEquals(Do.NOTHING, idle.gear(R)); assertEquals(Do.NOTHING, idle.signal(true)); assertFalse(idle.active)
    }

    /** Alle rekkefølger av 7 hendelser (10 mulige, 10 millioner): kameraet mangler aldri mens giret er i R, sikringen er alltid klar etter en tur tilbake med signalet på, den henter kameraet høyst én gang per tur, og det kommer aldri to returer på rad. */
    @Test fun noOrderLeavesTheCarInReverseWithoutTheCamera() {
        var n = 0
        val ev = IntArray(7)
        while (true) {
            val f = ReverseFlow().apply { gear(P); signal(false) }
            var gear = P; var signal: Boolean? = false; var cam = false; var shown = false; var saved = 0
            for (e in ev) {
                val was = shown; var edge = false
                val d = when (e) {
                    0 -> { gear = R; f.gear(R) }; 1 -> { gear = P; f.gear(P) }; 2 -> { gear = 0; f.gear(0) }
                    3 -> { edge = signal != true; signal = true; f.signal(true) }; 4 -> { signal = false; f.signal(false) }; 5 -> { signal = null; f.signal(null) }
                    6 -> { cam = true; f.camera(true) }; 7 -> { cam = false; f.camera(false) }; 8 -> f.overdue(null, ReverseFlow.RESCUE_MS); else -> f.beats()
                }
                when (d) {
                    Do.BEGIN, Do.REOPEN, Do.KEEP -> shown = true
                    Do.BACK, Do.BACK_EARLY -> { if (!was) throw AssertionError("two returns ${ev.toList()}"); shown = false }
                    Do.NOTHING -> Unit
                }
                if (gear == R || d == Do.BEGIN) saved = 0
                if (d == Do.REOPEN && gear != R && ++saved > 1) throw AssertionError("rescued twice ${ev.toList()}")
                if (d == Do.REOPEN && gear != R && !edge && e < 8) throw AssertionError("rescued on an old signal ${ev.toList()}")
                if ((d == Do.BACK || d == Do.BACK_EARLY) && signal == true && gear != 0 && saved == 0 && !f.watch) throw AssertionError("no safety ${ev.toList()}")
                val r = gear == R || signal == true
                if (shown != f.active) throw AssertionError("shown ${ev.toList()}")
                if (gear == R && (cam || was) && !shown) throw AssertionError("no camera in reverse ${ev.toList()}")
                if (d == Do.BACK_EARLY && (!cam || saved == 0 && (signal == null || gear != P) || saved > 0 && gear != P && signal != false)) throw AssertionError("back on uncertain signals ${ev.toList()}")
                if (!r && !cam && shown) throw AssertionError("camera left behind ${ev.toList()}")
            }
            n++
            var i = 0
            while (i < ev.size) { if (++ev[i] < 10) break; ev[i++] = 0 }
            if (i == ev.size) break
        }
        assertEquals(10_000_000, n)
    }

    /** Som [run], med klokka, bremsen («foot», «nofoot») og rattvinkelen («24») til sikringen slik JoyMouseService bruker dem. Bremsen er ukjent til den nevnes. */
    private fun timed(vararg ev: Pair<Int, String>): List<Pair<Int, Do>> {
        val f = ReverseFlow().apply { gear(P); signal(false) }; val out = ArrayList<Pair<Int, Do>>(); var due = Int.MAX_VALUE
        var left = 0; var foot: Boolean? = null; val steering = ReverseSteering(); var angle = ""
        fun did(t: Int, d: Do) {
            if (d == Do.NOTHING) return
            out += t to d; due = Int.MAX_VALUE
            if (f.watch) { left = t; steering.left(t.toLong()); due = t + ReverseFlow.RESCUE_MS.toInt() }
        }
        for ((t, e) in ev.toList() + (1_000_000 to "end")) {
            while (due <= t) {
                val at = due; due = Int.MAX_VALUE
                if (!f.watch || f.active || f.sure) break
                val d = f.overdue(foot, (at - left).toLong())
                if (d == Do.NOTHING) due = at + ReverseFlow.AGAIN_MS.toInt() else did(at, d)
            }
            when (e) {
                "R" -> did(t, f.gear(R)); "P" -> did(t, f.gear(P)); "N" -> did(t, f.gear(N)); "D" -> did(t, f.gear(D))
                "on" -> did(t, f.signal(true)); "off" -> did(t, f.signal(false)); "cam1" -> did(t, f.camera(true)); "cam0" -> did(t, f.camera(false))
                "foot" -> foot = true; "unknown" -> foot = null; "nofoot" -> foot = false
                else -> if (e.startsWith("24")) {          // «24» = rattet dreies, «24:81» = vinkelen er 81
                    val same = e == angle && ':' in e; angle = e
                    if (f.watch && !f.active && steering.message(t.toLong(), same, f.sure)) { why = steering.why(f.sure); did(t, f.beats()) }
                }
            }
            if (e in "PND" && f.sure) steering.confirmed(t.toLong())
        }
        return out
    }
    private var why = ""
    private val start = arrayOf(0 to "R", 100 to "on", 120 to "cam1")

    @Test fun oneWrongGearMessageBringsTheCameraBack() {
        // Bilen står i R hele tiden: signalet er på, og neste girmelding sier R igjen. Så ut på vanlig vis
        assertEquals(listOf(120 to Do.BEGIN, 5000 to Do.BACK_EARLY, 6500 to Do.REOPEN, 30_000 to Do.BACK_EARLY),
            timed(*start, 5000 to "P", 22_000 to "R", 30_000 to "P", 30_700 to "off", 31_200 to "cam0"))
        // R meldes på nytt før de 1,5 s er gått: med en gang, og sikringen er ikke brukt opp
        assertEquals(listOf(120 to Do.BEGIN, 5000 to Do.BACK_EARLY, 5400 to Do.REOPEN, 9000 to Do.BACK_EARLY, 10_500 to Do.REOPEN),
            timed(*start, 5000 to "P", 5400 to "R", 9000 to "P"))
        // Signalet går av og på mens CarLink vises: med en gang
        assertEquals(listOf(120 to Do.BEGIN, 5000 to Do.BACK_EARLY, 5900 to Do.REOPEN, 8000 to Do.BACK_EARLY),
            timed(*start, 5000 to "P", 5700 to "off", 5900 to "on", 8000 to "off", 8500 to "cam0"))
    }

    @Test fun aHangingSignalNeverMakesTheScreenAlternate() {
        // 22. desember 11:45:11: signalet av først etter 3,96 s. Kameraet vises én gang, så er CarLink tilbake
        assertEquals(listOf(120 to Do.BEGIN, 5000 to Do.BACK_EARLY, 6500 to Do.REOPEN, 8960 to Do.BACK_EARLY),
            timed(*start, 5000 to "P", 8960 to "off", 9040 to "P", 9500 to "cam0"))
        // Signalet henger for godt: giret meldt en gang til (gjentas hvert 17. sekund) avgjør, og sikringen er brukt
        assertEquals(listOf(120 to Do.BEGIN, 5000 to Do.BACK_EARLY, 6500 to Do.REOPEN, 22_000 to Do.BACK_EARLY),
            timed(*start, 5000 to "D", 22_000 to "D", 39_000 to "D", 40_000 to "off", 41_000 to "on", 56_000 to "D"))
    }

    @Test fun aHangingSignalWithTheFootOnTheBrakeKeepsCarLink() {
        val foot = arrayOf(0 to "foot", *start); val usual = listOf(120 to Do.BEGIN, 5000 to Do.BACK_EARLY)
        // 27. desember 11:49:34: av først etter 4,79 s, én gjentatt rattvinkel 3,44 s etter giret
        assertEquals(usual, timed(*foot, 5000 to "P", 8442 to "24", 9791 to "off", 10_400 to "cam0"))
        // 22. desember 11:45:11 og 22:01:51
        assertEquals(usual, timed(*foot, 5000 to "P", 8956 to "off", 9040 to "P", 9500 to "cam0")); assertEquals(usual, timed(*foot, 5000 to "P", 7477 to "off", 8000 to "cam0"))
        // 26. desember 23:38:13: én rattvinkel til etter 0,38 s, og bremsen slippes med giret i P: da er P bekreftet
        assertEquals(usual, timed(*foot, 5000 to "P", 5376 to "24", 6011 to "nofoot", 6011 to "P", 7836 to "off", 8300 to "cam0"))
    }

    @Test fun aLostReverseMessageStillBringsTheCamera() {
        val foot = arrayOf(0 to "foot", *start); val usual = listOf(120 to Do.BEGIN, 5000 to Do.BACK_EARLY)
        // P, så R uten melding etter 0,6 s: signalet rekker aldri å gå av. Bremsen slippes: bilen sender giret på nytt
        assertEquals(usual + (6500 to Do.REOPEN), timed(*foot, 5000 to "P", 6500 to "nofoot", 6500 to "R"))
        // Foten blir stående, eller meldingen om bremsen faller også bort: rattvinkelen avslører R
        assertEquals(usual + (7600 to Do.REOPEN), timed(*foot, 5000 to "P", 5600 to "24", 7600 to "24", 9600 to "24"))
        assertEquals("rattet i bevegelse", usual + (6600 to Do.REOPEN), timed(*foot, 5000 to "P", *Array(20) { 5600 + it * 100 to "24" }))
        // P er bekreftet, og så R uten melding
        assertEquals(usual + (8600 to Do.REOPEN), timed(*foot, 4000 to "24:81", 5000 to "P", 5700 to "nofoot", 5700 to "P", 6600 to "24:81", 8600 to "24:81"))
        // Ingenting mer fra bilen: den lengste grensen
        assertEquals(usual + (13_000 to Do.REOPEN), timed(*foot, 5000 to "P"))
        // Bremsen av eller ukjent: som før
        assertEquals(usual + (6500 to Do.REOPEN), timed(0 to "nofoot", *start, 5000 to "P")); assertEquals(usual + (6500 to Do.REOPEN), timed(*start, 5000 to "P"))
        // P bekreftet på forrige tur gjelder ikke for den neste
        assertEquals(usual + listOf(7000 to Do.REOPEN, 9000 to Do.BACK_EARLY, 10_500 to Do.REOPEN),
            timed(*foot, 5000 to "P", 5400 to "nofoot", 5400 to "P", 7000 to "R", 9000 to "P"))
        // Bremsen blir ukjent underveis (en gammel melding): innen et halvt sekund
        assertEquals(usual + (7500 to Do.REOPEN), timed(*foot, 5000 to "P", 7200 to "unknown"))
    }

    /** Rammene fra bilen 28. desember 2026 22:24:09–22:24:22 (ms fra 22:24:00), med kameraprogrammets meldinger. */
    private val steeredInD = arrayOf(9936 to "on", 9938 to "cam1", 10_052 to "R", 10_052 to "foot", 17_691 to "24:91", 17_776 to "24:90", 18_335 to "N", 18_736 to "D",
        19_642 to "24:8f", 19_664 to "24:8e", 19_710 to "24:8b", 19_793 to "24:88", 19_965 to "24:84", 20_070 to "nofoot", 20_070 to "D", 20_162 to "24:81", 20_187 to "24:2",
        20_230 to "24:4", 20_292 to "24:7", 20_397 to "24:a", 20_480 to "24:d", 20_587 to "24:10", 20_693 to "24:13", 20_803 to "24:15", 21_037 to "24:17", 21_130 to "24:19",
        21_199 to "24:1b", 21_553 to "off", 21_900 to "cam0")

    @Test fun turningTheWheelInDNeverBringsTheCamera() {
        val usual = listOf(9938 to Do.BEGIN, 18_335 to Do.BACK_EARLY)
        assertEquals(usual, timed(*steeredInD))
        // Bilen settes i R igjen etterpå: straks, på girets ord
        assertEquals(usual + (21_300 to Do.REOPEN), timed(*steeredInD.filter { it.first < 21_300 }.toTypedArray(), 21_300 to "R"))
    }

    /** Ute av R er bekreftet, og meldingen om ny R faller bort mens signalet henger. */
    @Test fun lostReverseAfterTheGearWasConfirmed() {
        val foot = arrayOf(0 to "foot", *start, 4000 to "24:81"); val usual = listOf(120 to Do.BEGIN, 5000 to Do.BACK_EARLY)
        val nd = arrayOf(*foot, 5000 to "N", 5400 to "D")
        assertEquals("stille ratt", usual + (8400 to Do.REOPEN), timed(*nd, 6400 to "24:81", 8400 to "24:81"))
        assertEquals("the steering messages the car sends in R: 2 with the same angle, the gear was confirmed", why)
        assertEquals("dreies, så stille", usual + (10_100 to Do.REOPEN), timed(*nd, *Array(20) { 6000 + it * 100 to "24:$it" }, 8000 to "24:19", 10_100 to "24:19"))
        // Rattet dreies hele tiden: rattet sier ingenting. Bremsen slippes, og bilen sender giret på nytt
        val turning = Array(60) { 6000 + it * 100 to "24:$it" }
        assertEquals(usual + (12_500 to Do.REOPEN), timed(*nd, *turning, 12_500 to "nofoot", 12_500 to "R"))
        assertEquals("og giret gjentas uansett", usual + (22_000 to Do.REOPEN), timed(*nd, *turning, 22_000 to "R"))
        // Signalet går av og på: som før
        assertEquals(usual + (7000 to Do.REOPEN), timed(*nd, 6500 to "off", 7000 to "on"))
        // Uendrede meldinger fra før bekreftelsen teller ikke
        assertEquals(usual, timed(*foot, 5000 to "N", 5600 to "24:81", 6300 to "D", 6700 to "24:81", 7000 to "off", 7400 to "cam0"))
    }

    @Test fun onlyOneGearMessageIsAsBefore() {
        val foot = arrayOf(0 to "foot", *start); val usual = listOf(120 to Do.BEGIN, 5000 to Do.BACK_EARLY)
        assertEquals("D er feil, foten på bremsen", usual + (6600 to Do.REOPEN), timed(*foot, 5000 to "D", *Array(20) { 5600 + it * 100 to "24:$it" }))
        assertEquals("the steering messages the car sends in R: 11, 0 of them with the same angle", why)
        assertEquals("D er feil, foten av bremsen", usual + (6500 to Do.REOPEN), timed(0 to "nofoot", *start, 5000 to "D"))
    }

    @Test fun steeringMessagesTellReverse() {
        fun first(vararg at: Long) = ReverseBeat().run { left(0); at.firstOrNull { beat(it) } }
        assertEquals(4100L, first(2050, 4100)); assertNull(first(145, 330)); assertNull(first(376, 3442)); assertNull(first(900, 923)); assertEquals(1500L, first(500, 1000, 1500))
        assertNull("etterslepet teller ikke", first(400, 1450)); assertNull("opphold", first(600, 3442))
        val b = ReverseBeat(); b.left(0); assertFalse(b.beat(2000)); b.left(3000); assertFalse(b.beat(3600))      // begynner på nytt ved neste tur
        assertTrue(CarFrames.steering(b("24 2 81 0"))); assertFalse(CarFrames.steering(b("51 8 0 20 1 0 81 0")))
    }

    @Test fun quickShiftsAlwaysHaveTheCameraInReverse() {
        for (gap in listOf(200, 500, 1400)) for (via in listOf("N", "D", "P")) for (lag in listOf(700, 1100)) {
            val ev = arrayListOf(*start); var t = 3000; val want = arrayListOf(120 to Do.BEGIN)
            repeat(3) {
                ev += t to via; want += t to Do.BACK_EARLY
                if (lag < gap) { ev += t + lag to "off" }                        // rekker å gå av før R igjen
                ev += t + gap to "R"; want += t + gap to Do.REOPEN
                if (lag < gap) ev += t + gap + 100 to "on"
                t += 4000
            }
            assertEquals("$gap $via $lag", want, timed(*ev.toTypedArray()))
        }
    }

    @Test fun outOfReverseBeforeTheCameraWindowIsSeen() {
        assertTrue(ReverseRules.cameraThere(carInFront = false, wasReversing = true, sinceOpened = 200))
        assertTrue(ReverseRules.cameraThere(true, true, 60_000)); assertTrue(ReverseRules.cameraThere(true, false, 60_000))
        assertFalse(ReverseRules.cameraThere(false, true, 1500))      // noe annet står fremme: la det være
        assertFalse(ReverseRules.cameraThere(false, false, 200))
    }

    @Test fun lostGearMessageWaitsAsBefore() {
        assertEquals(listOf(120 to Do.BEGIN, 6200 to Do.KEEP, 9000 to Do.BACK), timed(*start, 5700 to "off", 6200 to "cam0", 9000 to "P"))
    }

    @Test fun carLinkStartedInReverseKnowsItFromTheFirstMessage() {
        val f = ReverseFlow(); assertFalse(f.inR); f.signal(true); assertTrue(f.inR); f.gear(R); assertTrue(f.inR); assertFalse(f.active)
        f.gear(P); assertFalse(f.inR); assertEquals(Do.NOTHING, f.overdue(null, 1500))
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
        assertEquals("s før kameraprogrammet", 1.78, clock(19, 40, 41.533) - out[1].first, 0.02)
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
        f.gear(P); assertFalse(up(f)); f.signal(false); assertFalse(up(f))
        f.gear(R); assertTrue(up(f)); f.camera(false); assertTrue(up(f)); f.gear(P); assertFalse(up(f))      // R–P–R, sen «ute»
        assertFalse(up(ReverseFlow().apply { gear(R); signal(true) }))                                         // CarLink startet på nytt i revers
        val off = inReverse(); off.camera(false); assertTrue(up(off)); off.carSilent(); assertFalse(up(off))   // bilen av i revers
    }

    // ---- Den svarte flaten på vei tilbake (PLAN 2.41)
    private fun covers(b: ReverseBlack) = b.state == ReverseBlack.State.BLACK || b.state == ReverseBlack.State.FADING
    private fun black(at: Long) = ReverseBlack().apply { reverse(); ready(); out(); assertTrue(show(at)) }

    @Test fun blackIsGoneTheMomentTheCarSaysReverse() {
        for (again in listOf(50L, 100L, 200L, 300L, 500L)) {          // CarLink tegnet etter 280 ms, borte etter 480
            val b = black(0)
            if (again > 280) assertTrue(b.drawn())
            if (again > 480) assertTrue(b.away())
            assertEquals("$again", again <= 480, b.reverse()); assertFalse(covers(b))
            assertFalse(b.drawn()); assertFalse(b.show(again)); assertFalse(covers(b))      // sene beskjeder tar den ikke fram igjen
        }
    }

    @Test fun blackNeverComesUpInReverse() {
        val b = ReverseBlack(); assertFalse(b.show(0))                          // ikke klar
        b.reverse(); b.ready(); assertFalse(b.show(0))                          // på vei inn i R
        b.out(); b.reverse(); assertFalse(b.show(0)); assertFalse(covers(b))    // R igjen før skjermtråden rakk å vise den
        b.out(); assertTrue(b.show(0)); assertFalse(b.show(10))
    }

    @Test fun blackNeverLastsLongerThanTheLimit() {
        val b = black(5000)                                                     // CarLink blir aldri tegnet
        assertFalse(b.expired(5999)); assertTrue(covers(b)); assertTrue(b.expired(6000)); assertFalse(covers(b))
        val f = black(5000); assertTrue(f.drawn()); assertTrue(f.expired(6000)); assertFalse(covers(f))          // midt i en toning som henger
        val g = black(5000); g.away(); assertFalse(g.expired(9000))
    }

    // ---- Svart inn i R (CameraBlack)
    /** Står i P med bremsen [brake], signalet kjent av. */
    private fun parked(brake: Boolean? = true) = CameraBlack().apply { car(P, null, brake, false, 1000); car(0, false, null, false, 1000) }
    private fun into(at: Long = 10_000) = parked().apply { car(R, null, true, false, at - 200); car(0, true, null, false, at); assertTrue(show(false, at + 5)) }

    @Test fun brakeIsReadFromTheGearMessage() {
        fun br(s: String) = CarFrames.brake(b(s))
        assertEquals(true, br("51 8 0 20 1 0 81 0 0 0")); assertEquals(false, br("51 8 0 20 1 0 80 0 0 0")); assertEquals(true, br("51 8 0 10 1 0 1 0 0 0"))
        assertNull(br("51 8 0 20")); assertNull(br("a 4 e0 0 0 0"))
    }

    @Test fun blackBeforeTheCameraComesOnTheSignalOnly() {
        val b = parked(); b.car(R, null, true, false, 9800); assertFalse(b.show(false, 9801)); assertFalse(b.black)      // giret alene
        b.car(0, true, null, false, 10_000); assertTrue(b.show(false, 10_005)); assertFalse(b.show(false, 10_006))
        val first = parked(); first.car(0, true, null, false, 10_000); assertTrue(first.show(false, 10_005))            // signalet før giret
        assertNull(first.car(R, null, true, false, 10_100)); assertTrue(first.black)
        val busy = parked(); busy.car(0, true, null, false, 10_000); assertFalse(busy.show(false, 10_151))              // skjermtråden var sen
        val start = CameraBlack(); start.car(R, null, true, false, 9000); start.car(0, true, null, false, 9000); assertFalse(start.show(false, 9001))   // startet i R
        val again = into(); assertTrue(again.away()); again.car(0, true, null, false, 15_000); assertFalse(again.show(false, 15_001))      // signalet gjentas
    }

    @Test fun blackBeforeTheCameraIsNotShownWhenTheCarIsAlreadyOutAgain() {
        val b = parked(); b.car(R, null, true, false, 9900); b.car(P, null, true, false, 9950); assertFalse(b.show(true, 9951))
        val s = parked(); s.car(R, true, true, false, 9900); s.car(P, false, true, false, 9950); assertFalse(s.show(true, 9951)); assertFalse(s.show(false, 9951))
        val hanging = parked(); hanging.car(R, true, true, false, 9900); hanging.car(P, null, true, false, 9950); assertTrue(hanging.show(true, 11_400))     // sikringen: signalet er på
    }

    @Test fun blackBeforeTheCameraNeedsTheBrake() {
        for (brake in listOf(false, null)) {
            val b = if (brake == null) CameraBlack().apply { car(0, false, null, false, 0) } else parked(brake)
            b.car(0, true, null, false, 10_000); assertFalse("$brake", b.show(false, 10_001)); assertFalse(b.show(true, 10_001))
        }
        val old = parked(); old.car(0, true, null, false, 19_001); assertFalse(old.show(false, 19_001)); assertTrue(old.brake(19_001).startsWith("too old"))
        val just = parked(); just.car(0, true, null, false, 19_000); assertTrue(just.show(false, 19_000))
        val late = parked(); late.car(R, null, true, true, 9900); late.car(0, true, null, false, 10_000); assertFalse(late.show(false, 10_001))
    }

    @Test fun blackBeforeTheCameraIsGoneAtOnceWhenTheCarSaysSo() {
        val released = into(); assertNotNull(released.car(R, null, false, false, 10_100)); assertFalse(released.black)
        val late = into(); assertNotNull(late.car(R, null, false, true, 10_100)); assertFalse(late.black)
        val out = into(); assertNotNull(out.car(P, null, true, false, 10_100)); assertFalse(out.black)
        val off = into(); assertNotNull(off.car(0, false, null, false, 10_100)); assertFalse(off.black)
        val same = into(); assertNull(same.car(R, null, true, false, 10_100)); assertNull(same.car(0, true, null, false, 10_100)); assertTrue(same.black)
    }

    @Test fun blackBeforeTheCameraNeverLastsLongerThanTheLimit() {
        assertTrue(CameraBlack.LIMIT_MS < 800)
        val b = into(); assertFalse(b.expired(10_754)); assertTrue(b.black); assertTrue(b.expired(10_755)); assertFalse(b.black)
        assertFalse(b.show(true, 10_800)); b.car(0, false, null, false, 11_000); b.car(R, true, true, false, 11_200)
        assertFalse("ikke svart på nytt når kameraet ikke kom", b.show(false, 11_201)); assertTrue(b.show(true, 15_756))
        val seen = into(); assertTrue(seen.expired(10_755)); assertFalse(seen.camera()); assertTrue(seen.show(true, 11_000))
    }

    @Test fun reverseParkReverseFast() {
        for (gap in listOf(100L, 200L, 300L, 400L, 500L)) for (camera in listOf(true, false)) {
            val b = into()
            if (camera) { assertTrue(b.camera()); assertTrue(b.away()) }
            val out = 10_500L; b.car(P, null, true, false, out); assertFalse(b.black)
            b.car(R, null, true, false, out + gap); assertFalse("$gap", b.black)
            assertTrue(b.show(true, out + gap)); assertTrue(b.expired(out + gap + CameraBlack.LIMIT_MS)); assertFalse(b.black)
        }
    }

    // ---- vakten lever mens bilen er av
    @Test fun carSwitchedOffInReverse() {
        val g = GuardReverse()
        assertTrue(g.say(true, 1_000)); assertFalse("meldt før", g.say(true, 1_100))
        assertTrue(g.carOff(5_000)); assertFalse(g.on)
        assertTrue("neste ekte R meldes", g.say(true, 900_000)); assertTrue(g.on)
    }
    @Test fun reverseAfterTheCarCameOnIsKept() {
        val g = GuardReverse()
        g.say(true, 1_000)
        assertFalse("samme R meldt på nytt etter starten", g.say(true, 900_000))
        assertFalse("beskjeden om at bilen ble slått av kom for sent", g.carOff(5_000)); assertTrue(g.on)
        g.say(false, 901_000); assertFalse(g.carOff(902_000))
    }

    // ---- Er kameraet framme når hendelsen om vinduet uteble (CameraSeen)? Som i JoyMouseService, med tidene fra 27. desember 2026
    private val lexus = "com.spd.xhsntg"; private val carlink = "no.carlink.launcher"; private val maps = "com.google.android.apps.maps"
    /**
     * Én tur: gir hva som skjer når bilen er ute av R, og appen det går tilbake til. «R», «reopen», «out», «win:app» = vindushendelse,
     * «top:app» = det som virkelig står øverst. Kontrollen kommer 500 ms etter «reopen».
     */
    private var asks = 0          // spørsmål til Android fra kontrollen i vanlige turer
    private fun trip(start: String, vararg ev: Pair<Int, String>, home: Boolean = false, carBefore: Boolean = false, call: Boolean = false): List<Pair<After, String?>> {
        var unseen = Int.MAX_VALUE; asks = 0
        val seen = CameraSeen(); var shown = start; var before: String? = null; var top = start; var asked = -1_000_000; var began = -1_000_000; var check = Int.MAX_VALUE; var active = false
        val out = ArrayList<Pair<After, String?>>()
        for ((t, e) in ev) {
            if (check <= t) { check = Int.MAX_VALUE; if (active && top == lexus && seen.found() && shown != lexus) { before = shown; shown = lexus } }
            if (unseen <= t) { unseen = Int.MAX_VALUE; if (active && seen.missing(shown == lexus)) { asks++; if (top == lexus) { seen.foundUnseen(); before = shown; shown = lexus } } }
            val app = e.substringAfter(':', "")
            when (e.substringBefore(':')) {
                "R" -> { active = true; began = t; seen.forget(); unseen = t + CameraSeen.UNSEEN_MS.toInt() }
                "reopen" -> { active = true; unseen = Int.MAX_VALUE; asked = t; check = t + 500; seen.opened() }
                "top" -> top = app
                "win" -> {
                    if (app == lexus) { seen.reported(); if (shown != lexus) before = shown }
                    shown = app
                    if (app != lexus && active && seen.other()) { if (top == lexus) shown = lexus else seen.covered() }
                }
                "out" -> {
                    val front = seen.inFront(shown == lexus); seen.forget(); active = false; check = Int.MAX_VALUE; unseen = Int.MAX_VALUE
                    out += ReverseRules.after(ReverseRules.cameraThere(front, true, (t - maxOf(asked, began)).toLong()), home, carBefore, false, call) to (if (front) before else shown)
                }
            }
        }
        return out
    }
    private val back = After.BACK to carlink

    @Test fun theCameraIsLeftEvenWhenItsWindowWasNeverReported() {
        // 23:39:11.954–23:39:27.970: vanlig R fra kartsiden, P, R igjen med CarLinks egen åpning og uten vindushendelse, P 6 s etter
        val first = arrayOf(11_954 to "R", 12_123 to "top:$lexus", 12_323 to "win:$lexus", 18_885 to "out", 18_912 to "top:$carlink", 19_234 to "win:$carlink", 21_978 to "reopen", 22_123 to "top:$lexus")
        assertEquals(listOf(back, back), trip(carlink, *first, 27_970 to "out"))
        // Hendelsen som tok plassen, kom rett før eller rett etter kontrollen
        assertEquals(listOf(back, back), trip(carlink, *first, 22_460 to "win:$carlink", 27_970 to "out"))
        assertEquals(listOf(back, back), trip(carlink, *first, 22_520 to "win:$carlink", 27_970 to "out"))
        // Ute av R før kontrollen
        assertEquals(listOf(back, back), trip(carlink, *first, 22_300 to "out"))
        // Fra Google Maps i hele skjermen: dit skal det tilbake
        assertEquals(listOf(After.BACK to maps), trip(maps, 1000 to "reopen", 1150 to "top:$lexus", 7000 to "out"))
    }

    @Test fun theOtherKnownTripsAreAsBefore() {
        // 12:58:46–12:58:54 og 14:46:23–14:46:32: CarLinks egen åpning med vindushendelse. 23:40:07: vanlig
        assertEquals(listOf(back, back, back), trip(carlink, 46_017 to "R", 46_200 to "top:$lexus", 46_472 to "win:$lexus", 47_603 to "out", 47_700 to "top:$carlink", 47_899 to "win:$carlink",
            49_125 to "reopen", 49_260 to "top:$lexus", 49_451 to "win:$lexus", 50_618 to "out", 50_700 to "top:$carlink", 50_949 to "win:$carlink",
            52_004 to "reopen", 52_140 to "top:$lexus", 52_324 to "win:$lexus", 53_719 to "out"))
        assertEquals(listOf(back), trip(carlink, 27_533 to "reopen", 27_660 to "top:$lexus", 27_860 to "win:$lexus", 31_805 to "out"))
        assertEquals(listOf(back), trip(carlink, 7104 to "R", 7400 to "top:$lexus", 7610 to "win:$lexus", 10_086 to "out"))
    }

    @Test fun anOrdinaryTripWithoutTheWindowEvent() {
        // Tidene fra 23:41:42.417–23:41:47.395, uten hendelsen
        fun lost(from: String, home: Boolean = false, carBefore: Boolean = false, call: Boolean = false, vararg more: Pair<Int, String>) =
            trip(from, *(arrayOf(42_417 to "R", 42_700 to "top:$lexus", 47_395 to "out") + more).sortedBy { it.first }.toTypedArray(), home = home, carBefore = carBefore, call = call)
        assertEquals(listOf(back), lost(carlink)); assertEquals(1, asks)
        assertEquals(listOf(After.BACK to maps), lost(maps)); assertEquals(listOf(After.BACK to "com.spotify.music"), lost("com.spotify.music"))
        // Hendelsen kom i turen før, men ikke i denne
        assertEquals(listOf(back, back), trip(carlink, 2000 to "R", 2290 to "top:$lexus", 2476 to "win:$lexus", 6000 to "out", 6100 to "top:$carlink", 6300 to "win:$carlink",
            42_417 to "R", 42_700 to "top:$lexus", 47_395 to "out")); assertEquals(1, asks)
        // En sen hendelse fra noe under kameraet, før og etter kontrollen
        assertEquals(listOf(back), lost(carlink, more = arrayOf(42_950 to "win:$carlink"))); assertEquals(listOf(back), lost(carlink, more = arrayOf(43_300 to "win:$carlink")))
        // Reglene for Hjem i R, bilens system fra før og samtale er de samme som med hendelsen
        for (home in listOf(false, true)) for (carBefore in listOf(false, true)) for (call in listOf(false, true)) {
            val seen = trip(carlink, 42_417 to "R", 42_700 to "top:$lexus", 42_893 to "win:$lexus", 47_395 to "out", home = home, carBefore = carBefore, call = call)
            assertEquals(0, asks); assertEquals("$home $carBefore $call", seen, lost(carlink, home, carBefore, call))
        }
    }

    @Test fun ordinaryTripsAreNeverAskedAbout() {
        // 23:40–23:42, alle seks: rygging, vindushendelse, ute av R (ms etter hele minuttet)
        for ((r, win, out) in listOf(Triple(7104, 7610, 10_086), Triple(24_898, 25_462, 30_674), Triple(42_417, 42_893, 47_395), Triple(3000, 3473, 6981), Triple(15_206, 15_745, 19_577), Triple(24_600, 25_110, 28_549))) {
            assertEquals(listOf(back), trip(carlink, r to "R", r + 290 to "top:$lexus", win to "win:$lexus", out to "out")); assertEquals("$r", 0, asks)
            // P før kontrollen, uten hendelse: som før, uten å spørre
            assertEquals(listOf(back), trip(carlink, r to "R", r + 290 to "top:$lexus", r + 790 to "out", r + 5000 to "top:$carlink")); assertEquals(0, asks)
        }
        // Bilens system sto der fra før: ingen ny hendelse, og ikke noe å spørre om. CarLinks egen åpning har sin egen kontroll
        trip(lexus, 1000 to "R", 7000 to "out"); assertEquals(0, asks)
        trip(carlink, 1000 to "R", 1300 to "top:$lexus", 1500 to "out", 1700 to "reopen", 7000 to "out"); assertEquals(0, asks)
    }

    @Test fun somethingElseOverTheCameraIsLeftAlone() {
        val reopen = arrayOf(1000 to "reopen", 1150 to "top:$lexus", 1330 to "win:$lexus")
        assertEquals(listOf(After.STAY to maps), trip(carlink, *reopen, 3000 to "top:$maps", 3200 to "win:$maps", 7000 to "out"))
        assertEquals("kameraet kom aldri", listOf(After.STAY to carlink), trip(carlink, 1000 to "reopen", 7000 to "out"))
        assertEquals("heller ikke i en vanlig tur", listOf(After.STAY to carlink), trip(carlink, 1000 to "R", 7000 to "out")); assertEquals(1, asks)
        val s = CameraSeen(); assertFalse(s.found()); assertFalse(s.inFront(false)); assertTrue(s.inFront(true))
        s.opened(); assertFalse(s.inFront(false)); assertTrue(s.found()); assertFalse(s.found()); assertTrue(s.inFront(false)); s.opened(); assertFalse(s.inFront(false))
        s.found(); s.forget(); assertFalse(s.inFront(false)); assertFalse(s.other())
    }
}

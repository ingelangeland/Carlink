package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

/** Den smarte magneten slik musa bruker den: valg, trykk, dra, slipp, knappelister som mangler – og at av er musa som før. */
class MagnetPointerTest {
    private val both = listOf(1, 2)
    private fun pointer(way: Int, strength: Int = 25) = MagnetPointer(MagnetBench.W, MagnetBench.H, MagnetPointer.choice(way, strength))
    private val rows = (0 until 6).map { SnapLogic.Box(200f, 20f + it * 115f, 1700f, 125f + it * 115f) }

    /** Kjører bilder til [until]; gir lengste steg prikken tok på ett bilde. */
    private inner class Run(val p: MagnetPointer, var list: List<SnapLogic.Box>) {
        var t = 1000L; var jump = 0f; var frames = 0
        fun until(end: Long) { while (t < end) { val x = p.x; val y = p.y; p.frame(t, 0.5f, list, MagnetBench.stops); frames++; if (x >= 0) jump = maxOf(jump, hypot(p.x - x, p.y - y)); t += 16 } }
        fun stick(x: Float, y: Float) { p.stick(t, x, y); until(t + 48) }
        fun push(x0: Float, y0: Float, x1: Float, y1: Float, n: Int = 6) { for (i in 1..n) stick(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n) }
    }

    @Test fun storedChoices() {
        assertFalse(MagnetPointer.choice(0, 25).on)
        for (bad in listOf(-1, 3, 99, Int.MIN_VALUE)) assertFalse("$bad", MagnetPointer.choice(bad, 25).on)
        assertEquals(SmartMagnet.Way.NEXT, MagnetPointer.choice(1, 25).way); assertEquals(SmartMagnet.Way.NEAREST, MagnetPointer.choice(2, 25).way)
        assertEquals(listOf(0, 0, 5, 25, 50, 50), listOf(-7, 0, 5, 26, 50, 4000).map { MagnetPointer.choice(1, it).strength })
        assertEquals("off", MagnetPointer.choice(0, 25).label); assertEquals("Glide 25 %", MagnetPointer.choice(1, 25).label); assertEquals("Nearest 50 %", MagnetPointer.choice(2, 50).label)
        // 25 % i appen er det samme som 25 % i demonstrasjonen
        assertEquals(SmartMagnet.Tune(0.25f).range, 120f, 0.001f)
    }

    @Test fun turnedOnInUseTheDotStays() {
        for (w in both) {
            val r = Run(pointer(w), rows); r.p.startAt(r.t, 900f, 400f, 640f, 300f)
            assertEquals(640f, r.p.x, 0f); assertEquals(300f, r.p.y, 0f)
            r.until(r.t + 1000)
            assertEquals("way $w", 640f, r.p.x, 0.6f); assertEquals("way $w", 300f, r.p.y, 0.6f)
            assertFalse("way $w: still, so the pictures stop", r.p.moving(r.t))
        }
    }

    @Test fun pressHitsTheLitButtonAndTheSpringBackDoesNotCount() {
        for (w in both) {
            val r = Run(pointer(w), rows); r.p.place(r.t, 900f, 70f); r.push(900f, 70f, 900f, 310f); r.until(r.t + 600)
            val lit = r.p.target; assertTrue(lit >= 0)
            r.p.stick(r.t, 912f, 326f)                     // trykket flytter stikka litt
            val i = r.p.press(r.t); assertEquals("way $w", lit, i)
            assertTrue(r.p.landY > rows[lit].t && r.p.landY < rows[lit].b && r.p.landX > rows[lit].l && r.p.landX < rows[lit].r)
            r.stick(925f, 350f); r.stick(930f, 360f); r.until(r.t + 200)
            assertEquals("way $w: the dot stays on what is pressed", r.p.landY, r.p.y, 1f)
            val y = r.p.y; r.p.release(r.t + 250)
            r.stick(905f, 318f); r.until(r.t + 400)        // fjærer tilbake
            assertEquals("way $w", y, r.p.y, 1f)
            r.stick(906f, 319f); r.until(r.t + 400)        // første melding etterpå: ingen hopp
            assertEquals("way $w", lit, r.p.target); assertEquals("way $w", y, r.p.y, 20f)
        }
    }

    /** Trykk mens stikka er i fart: prikken skal bli på det som ble trykket, ikke gli videre. */
    @Test fun pressInFullSpeedStaysOnTheButton() {
        for (w in both) for (n in 2..6) {
            val r = Run(pointer(w), rows); r.p.place(r.t, 900f, 70f); r.until(r.t + 400)
            for (i in 1..n) r.stick(900f, 70f + 100f * i)
            val i = r.p.press(r.t); if (i < 0) continue
            val y = r.p.landY
            r.until(r.t + 300)
            assertEquals("way $w, $n", i, r.p.target); assertEquals("way $w, $n", y, r.p.y, 1f)
        }
    }

    @Test fun dragFollowsTheHandAndIgnoresButtons() {
        for (w in both) {
            val r = Run(pointer(w, 50), rows); r.p.place(r.t, 900f, 560f); r.until(r.t + 600)
            val y0 = r.p.y; r.p.press(r.t); val land = r.p.landY
            r.stick(900f, 500f); r.p.drag(r.t, 900f, 560f)
            var y = 500f
            while (y > 200f) { y -= 20f; r.stick(900f, y); assertEquals("no button while dragging", -1, r.p.target) }
            r.until(r.t + 300)
            // Minst like langt som i dag (dit hånden er, 200), høyst like langt som hånden dro (360) – også det før det ble til et drag
            assertTrue("way $w, from $y0: ${r.p.y}", r.p.y <= 200.6f && r.p.y >= land - 360.6f)
            val x = r.p.x; val end = r.p.y; r.p.release(r.t + 450); r.until(r.t + 100)
            assertEquals(end, r.p.y, 0f); assertEquals(x, r.p.x, 0f)
            r.until(r.t + 500); assertEquals("way $w: stands still after the drag", end, r.p.y, 0.6f)
            assertFalse(r.p.moving(r.t))
        }
    }

    @Test fun emptyOldAndFourHundredButtons() {
        val many = (0 until 400).map { val c = it % 25; val q = it / 25; SnapLogic.Box(c * 76f, q * 45f, c * 76f + 70f, q * 45f + 40f) }
        val old = List(12) { SnapLogic.Box(-500f + it, -500f, 5000f, 5000f) }     // fra et annet bilde: store flater utenfor skjermen
        val moves = MagnetBench.recording.moves
        for (w in both) for (s in listOf(0, 25, 50)) for ((name, lists) in listOf("empty" to listOf(emptyList()), "400" to listOf(many), "old" to listOf(old), "changing" to listOf(many, emptyList(), rows, old))) {
            val r = Run(pointer(w, s), lists[0]); var k = 0; var hand = 0f; var stuck = 0
            var last = moves[0]; r.t = moves[0].t; r.p.place(r.t, last.x, last.y)
            for (m in moves.drop(1).take(6000)) {
                r.until(m.t.coerceAtMost(r.t + 400)); r.t = m.t
                if (++k % 7 == 0) r.list = lists[k / 7 % lists.size]
                val x = r.p.x; val y = r.p.y
                r.p.stick(m.t, m.x, m.y); r.until(r.t + 32)
                assertTrue("$name", r.p.x in 0f..MagnetBench.W && r.p.y in 0f..MagnetBench.H)
                // Aldri låst: flytter hånden seg langt, må prikken med
                val d = hypot(m.x - last.x, m.y - last.y); last = m
                if (hypot(r.p.x - x, r.p.y - y) < 0.5f) hand += d else hand = 0f
                val edge = r.p.x < 1f || r.p.y < 1f || r.p.x > MagnetBench.W - 1 || r.p.y > MagnetBench.H - 1
                if (hand > 250f && !edge) stuck++
            }
            println("POINTER way $w $s % $name: longest step ${r.jump.toInt()} px, stuck $stuck")
            assertEquals("way $w $s % $name", 0, stuck)
            assertTrue("way $w $s % $name: ${r.jump}", r.jump < 700f)          // i dag: 698
        }
    }

    /** Uten kjente knapper: samme vei som stikka, med dagens utglatting. */
    @Test fun noButtonsIsAsToday() {
        for (w in both) {
            val r = Run(pointer(w), emptyList()); val today = MagnetBench.Today(emptyList(), false)
            var t = MagnetBench.recording.moves[0].t
            for (m in MagnetBench.recording.moves.take(3000)) {
                while (t < m.t) { r.p.frame(t, 0.5f, r.list, MagnetBench.stops); today.frame(t); t += 16
                    if (today.x >= 0) { assertEquals(today.x, r.p.x, 0.05f); assertEquals(today.y, r.p.y, 0.05f) } }
                r.p.stick(m.t, m.x, m.y); today.sample(m.t, m.x, m.y)
            }
        }
    }

    /** Kostnaden er magnetens eget arbeid: første bilde bruker 2 ms, de to neste 3 µs. */
    @Test fun costIsItsOwnWork() {
        val times = longArrayOf(0, 2_000_000, 5_000_000, 5_003_000, 9_000_000, 9_003_000); var i = 0
        val p = MagnetPointer(1919f, 719f, MagnetPointer.choice(1, 25)) { times[i++] }
        for (n in 0 until 3) p.frame(n * 16L, 0.5f, emptyList(), FloatArray(0))
        assertTrue(p.cost().startsWith("3 frames, avg 668 µs, most 2000 µs (frame 1), 1 over 1 ms, most with waiting "))
    }

    @Test fun stopsWhenStillAndCountsItsCost() {
        for (w in both) {
            val r = Run(pointer(w), rows); assertEquals("", r.p.cost())
            r.p.place(r.t, 300f, 60f); r.push(300f, 60f, 1200f, 500f)
            var n = 0; while (r.p.moving(r.t) && n < 500) { r.until(r.t + 16); n++ }
            assertTrue("way $w: $n pictures after the hand stopped", n < 90)
            val c = r.p.cost(); assertTrue(c, Regex("\\d+ frames, avg \\d+ µs, most \\d+ µs \\(frame \\d+\\), \\d+ over 1 ms, most with waiting \\d+ µs").matches(c)); assertEquals("", r.p.cost())
        }
    }

    /** Skjult til en bedre utgave er godkjent: det som er lagret fra før, er av, og musa spør ikke noe annet sted. */
    @Test fun savedChoiceIsOffWhileHidden() {
        for (way in 0..3) assertEquals("off", MagnetPointer.inUse(way, 50).label)
        try { MagnetPointer.trial = true; assertEquals("Glide 25 %", MagnetPointer.inUse(1, 25).label); assertEquals("Nearest 50 %", MagnetPointer.inUse(2, 50).label) } finally { MagnetPointer.trial = false }
        val src = File(generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "launcher/src/main").isDirectory }, "launcher/src/main/java/no/carlink")
        assertFalse("musa bruker bare inUse", "MagnetPointer.choice(" in File(src, "JoyMouseService.kt").readText())
        assertEquals("bare simuleringen slår den på", listOf("ReceiverActivity.kt"), src.listFiles()!!.filter { "MagnetPointer.trial =" in it.readText() }.map { it.name })
    }

    /**
     * Av er musa som før: tas linjene for den smarte magneten bort, skal koden som flytter prikken og trykker, være ord for ord den som var der
     * før den kom (mus-uten-smart.txt). Endres musa med vilje, lages fila på nytt fra den nye koden.
     */
    @Test fun offIsTheMouseAsBefore() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "launcher/src/main").isDirectory }
        val src = File(root, "launcher/src/main/java/no/carlink/JoyMouseService.kt").readText().replace("\r\n", "\n")
        val now = OFF_PARTS.joinToString("\n----\n") { (a, b) -> src.substring(src.indexOf(a).also { assertTrue("missing: $a", it >= 0) }, src.indexOf(b, src.indexOf(a)).also { assertTrue("missing: $b", it >= 0) }) }
        val without = now.replace("smart == null && fastResponse()", "fastResponse()").replace("s == null && fastResponse()", "fastResponse()")
            .replace("            val s = smart\n            if (s != null) {\n                val (px, py) = smartPress(s, now)\n                downX = px; downY = py; downAt = now\n                rawPressX = tx; rawPressY = ty\n" +
                "                log(\"PRESS aims at %.0f,%.0f (smart magnet)\".format(px, py))\n                kick(); dot?.setPressed(true)\n                return\n            }\n", "")
            .lines().filterNot { it.trim() in SMART_LINES }.joinToString("\n")
        val before = javaClass.getResource("/mus-uten-smart.txt")!!.readText().replace("\r\n", "\n")
        assertEquals(before.trimEnd(), without.trimEnd())
        assertTrue("made only when it is on", "smart = if (!want.on) null else MagnetPointer(" in src)
        // Et trykk bedømmes 1,6 s senere: om den smarte magneten var på, avgjøres da trykket ble gjort
        assertEquals("the only place that learns from taps", 1, Regex("tapResult\\(").findAll(src).count())
        assertTrue("smart taps teach nothing", "if (TapRules.learns(v, lastTapSmart)) learn?.tapResult(" in src)
        assertTrue("decided at the tap", "lastTapSmart = smart != null" in src.substringAfter("private fun judgeTap(").substringBefore("\n    }\n"))
        assertEquals("made in one place", 1, Regex("MagnetPointer\\(screenW").findAll(src).count())
    }

    private companion object {
        val OFF_PARTS = listOf("        val now = SystemClock.uptimeMillis()\n        motion.sample(" to "    /** Simuleringen: sett pekeren her",
            "    private val frame = object" to "    // ---- «Smart magnet»",
            "    private fun kick() {" to "    private val fade",
            "    /** Trykket treffer knappen som er valgt" to "    // Bom: nytt klikk",
            "    private fun choose(" to "    // ------------------------------------------------------------------ prikken")
        val SMART_LINES = setOf("smart?.stick(now, tx, ty)", "val s = smart", "s?.drag(now, rawPressX, rawPressY)", "if (s != null) { smartFrame(s, now); return }", "smart?.release(holdUntil)")
    }
}

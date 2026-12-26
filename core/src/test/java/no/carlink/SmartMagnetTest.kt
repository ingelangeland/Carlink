package no.carlink

import no.carlink.SmartMagnet.Way
import no.carlink.SnapLogic.Box
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Reglene for den smarte magneten, én om gangen, og alle opptakene fra bilen gjennom den. */
class SmartMagnetTest {
    /** Tre knapper på rad, med stikka i ro på den midterste. */
    private val row = listOf(Box(400f, 300f, 700f, 400f), Box(720f, 300f, 1020f, 400f), Box(1040f, 300f, 1340f, 400f))
    private inner class Hand(boxes: List<Box>, way: Way = Way.NEXT, var hx: Float = 870f, var hy: Float = 350f) {
        var t = 1000L; val m = SmartMagnet(1919f, 719f, way).also { it.setTargets(boxes, 0) }
        init { m.sample(t, hx, hy); wait(400) }
        fun wait(ms: Int) { repeat(ms / 16) { t += 16; m.frame(t, 0.5f) } }
        /** Flytt hånden ([dx],[dy]) på [ms], en melding hvert 48. ms. */
        fun move(dx: Float, dy: Float, ms: Int): Hand { val n = maxOf(1, ms / 48); repeat(n) { hx += dx / n; hy += dy / n; wait(48); m.sample(t, hx, hy) }; return this }
    }

    @Test fun aLightPushGoesToTheNextButton() {
        val h = Hand(row); assertEquals(1, h.m.target)
        h.move(60f, 0f, 150); assertEquals(2, h.m.target); h.wait(400)
        assertEquals(2, h.m.target); assertTrue("the dot is on the button: ${h.m.x}", h.m.x > 1040f && h.m.x < 1340f)
        h.move(-120f, 0f, 200).wait(400); assertEquals("changing your mind is easy", 1, h.m.target)
    }
    @Test fun aPressDoesNotMoveTheChoice() {
        val h = Hand(row); h.move(24f, 9f, 60); assertEquals(1, h.m.target); assertEquals(1, h.m.press(h.t))
        assertTrue(h.m.landX > 720f && h.m.landX < 1020f && h.m.landY > 300f && h.m.landY < 400f)
    }
    @Test fun aChangeNobodyCouldHaveSeenDoesNotCount() {
        val h = Hand(row); h.move(60f, 0f, 48); assertEquals(2, h.m.target); assertEquals(1, h.m.press(h.t + 20))
    }
    /** En ny knapp dukker opp over den som var valgt, lenge etter siste bevegelse: et trykk rett etter treffer den som lyste, aldri en fra bevegelsen før. */
    @Test fun aNewButtonOnTopNeverBringsBackAnOldChoice() {
        for (way in Way.entries) {
            val a = row[0]; val b = row[1]; val c = Box(800f, 330f, 940f, 370f)
            for (stays in listOf(true, false)) {
                val h = Hand(row, way, hx = 550f); assertEquals("$way: on A", 0, h.m.target)
                h.move(320f, 0f, 300).wait(400); assertEquals("$way: on B", 1, h.m.target)
                h.wait(5000); assertTrue("$way: C covers the dot", h.m.x > c.l && h.m.x < c.r && h.m.y > c.t && h.m.y < c.b)
                val list = if (stays) listOf(a, c, b) else listOf(a, c)
                h.m.setTargets(list, h.t); h.wait(48)
                val got = list.getOrNull(h.m.press(h.t + 2)); assertEquals("$way, B ${if (stays) "stays" else "is gone"}", if (stays) b else c, got)
            }
        }
    }
    @Test fun nothingThatWayLetsTheHandGo() {
        val h = Hand(row); h.move(0f, 200f, 400).wait(300); assertEquals(-1, h.m.target); assertTrue("the dot follows: ${h.m.y}", h.m.y > 500f)
    }
    @Test fun theWholeScreenCanBeReached() {
        for (way in Way.entries) for ((x, y) in listOf(0f to 0f, 1919f to 0f, 0f to 719f, 1919f to 719f)) {
            val corner = Box(if (x == 0f) 0f else 1880f, if (y == 0f) 0f else 690f, if (x == 0f) 39f else 1919f, if (y == 0f) 29f else 719f)
            val h = Hand(row + corner, way); h.move(100f, 0f, 200).wait(300); h.move(100f, 40f, 200).wait(300)
            h.move(x - h.hx, y - h.hy, 700).wait(400); assertEquals("$way corner $x,$y", 3, h.m.target)
        }
    }
    @Test fun scrollingAndEmptyListsDoNotMoveTheDot() {
        for (way in Way.entries) {
            val h = Hand(row, way); val x = h.m.x; val y = h.m.y
            h.m.setTargets(row.map { Box(it.l, it.t - 70, it.r, it.b - 70) }, h.t); h.wait(200)
            h.m.setTargets(emptyList(), h.t); h.wait(200); h.m.setTargets(row, h.t); h.wait(200)
            assertEquals("$way", x, h.m.x, 0.6f); assertEquals("$way", y, h.m.y, 0.6f); assertEquals(1, h.m.target)
        }
    }
    @Test fun draggingLetsGo() {
        val h = Hand(row); val x = h.m.x; h.m.press(h.t); h.m.drag(); h.wait(32); assertEquals(-1, h.m.target); assertEquals(x, h.m.x, 0.6f)
    }

    /** Uten kjente knapper: samme prikk som musa i dag, på punktet, over alle opptakene. */
    @Test fun noButtonsIsExactlyTheMouseOfToday() {
        for (way in Way.entries) {
            val a = MagnetBench.Today(emptyList(), false); val b = MagnetBench.Smart(emptyList(), way); var t = 0L
            for (s in MagnetBench.recording.moves) { while (t < s.t) { a.frame(t); b.frame(t); t += 16; assertEquals("$way at $t", a.x, b.x, 0.02f); assertEquals(a.y, b.y, 0.02f) }; a.sample(s.t, s.x, s.y); b.sample(s.t, s.x, s.y) }
        }
    }

    /**
     * Alle opptakene over alle skjermbildene, med lista byttet underveis: ingen feil, aldri et stort sprang, aldri mot hånden, trykket treffer alltid
     * knappen som lyser, og ingenting lages nytt per bilde.
     */
    @Test fun allRecordings() {
        var frames = 0L; var ns = 0L; var slowest = 0L; var calmStep = 0f
        for (way in Way.entries) for (strength in listOf(0f, 0.5f, 1f)) for (l in MagnetBench.all) {
            val other = MagnetBench.all[(MagnetBench.all.indexOf(l) + 1) % MagnetBench.all.size].boxes
            val m = SmartMagnet(MagnetBench.W, MagnetBench.H, way, SmartMagnet.Tune(strength)); m.stops = MagnetBench.stops; m.setTargets(l.boxes, 0)
            val mv = MagnetBench.recording.moves; val pr = MagnetBench.recording.presses; var p = 0; var t = 0L; var now = l.boxes; var swaps = 0
            for (i in mv.indices) {
                val s = mv[i]
                while (t < s.t) {
                    if (t - (if (i > 0) mv[i - 1].t else 0) > 3000) { t = s.t; break }
                    val x = m.x; val y = m.y
                    val n0 = System.nanoTime(); m.frame(t, 0.5f); val d = System.nanoTime() - n0
                    ns += d; frames++; slowest = maxOf(slowest, d)
                    // Hånden er i ro, og prikken glir på plass: da er hvert bilde et lite steg
                    if (x >= 0 && now.isNotEmpty() && i > 0 && t - mv[i - 1].t > 100) calmStep = maxOf(calmStep, hypot(m.x - x, m.y - y))
                    assertTrue(m.x in 0f..MagnetBench.W && m.y in 0f..MagnetBench.H && m.target < now.size)
                    t += 16
                }
                while (p < pr.size && pr[p] <= s.t) {
                    val lit = m.press(pr[p]); if (lit >= 0) assertEquals("the press hits the lit button ($way, ${l.name})", lit, MagnetBench.hit(now, m.landX, m.landY)); p++
                    if (p % 3 == 0) m.drag(); m.released(s.x, s.y)
                }
                if (i % 211 == 0) { now = when (swaps++ % 3) { 0 -> emptyList(); 1 -> other; else -> l.boxes }; m.setTargets(now, s.t) }
                val n0 = System.nanoTime(); m.sample(s.t, s.x, s.y); ns += System.nanoTime() - n0
            }
        }
        println("COST $frames frames, %.2f microseconds each (with the messages), longest step with the hand still %.0f px".format(java.util.Locale.US, ns / 1000.0 / frames, calmStep))
        assertTrue("jump with the hand still: $calmStep", calmStep <= 70f)
    }
    /** Går prikken motsatt vei av hånden i opptakene? Andel av bildene (%) mens hånden tydelig beveger seg, og hvor mange punkter det ble til sammen. */
    private fun against(l: MagnetBench.Layout, m: MagnetBench.Mouse): Triple<Double, Double, Float> {
        val mv = MagnetBench.recording.moves; var t = 0L; var bad = 0; var all = 0; var px = 0.0; var step = 0f
        for (i in 1 until mv.size) {
            val a = mv[i - 1]; val b = mv[i]; if (b.t - t > 3000) t = b.t - 3000
            m.sample(a.t, a.x, a.y); val dx = b.x - a.x; val dy = b.y - a.y; val d = hypot(dx, dy); val clear = d > 12 && b.t - a.t < 100
            while (t < b.t) { val x = m.x; val y = m.y; m.frame(t); t += 16; if (x >= 0) step = maxOf(step, hypot(m.x - x, m.y - y)); if (clear && x >= 0) { all++; val v = ((m.x - x) * dx + (m.y - y) * dy) / d; if (v < -1.5f) { bad++; px -= v } } }
        }
        return Triple(bad * 100.0 / all, px, step)
    }
    @Test fun neverAgainstTheHand() {
        for (l in MagnetBench.all) {
            val b = against(l, MagnetBench.Smart(l.boxes, Way.NEXT)); val a = against(l, MagnetBench.Today(l.boxes, false)); val f = against(l, MagnetBench.Today(l.boxes, true)); val n = against(l, MagnetBench.Smart(l.boxes, Way.NEAREST))
            println("AGAINST %-30s ".format(l.name) + listOf("today" to a, "fast" to f, "next" to b, "nearest" to n).joinToString(" | ") { (k, r) -> "%s %.1f %% %.0f px, longest step %.0f".format(java.util.Locale.US, k, r.first, r.second, r.third) })
            assertTrue("${l.name}: no more often against the hand than today", b.first <= a.first * 1.15)
            assertTrue("${l.name}: longest step when the hand is flicked: clearly shorter than today's", b.third <= a.third * 0.85f)
        }
    }

    /** Ingenting lages nytt per bilde: minnet tråden bruker, før og etter 40 000 bilder med meldinger (målt når koden er varm). */
    @Test fun nothingIsMadePerFrame() {
        val bean = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
        val f = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
        @Suppress("DEPRECATION") val me = Thread.currentThread().id
        for (way in Way.entries) for (l in MagnetBench.all) {
            val m = SmartMagnet(MagnetBench.W, MagnetBench.H, way); m.stops = MagnetBench.stops; m.setTargets(l.boxes, 0); val mv = MagnetBench.recording.moves
            var used = 0L
            for (round in 1..3) { val b0 = f.invoke(bean, me) as Long; var t = 0L; for (n in 0 until 40_000) { t += 16; if (n % 3 == 0) mv[n / 3 % mv.size].let { m.sample(t, it.x, it.y) }; m.frame(t, 0.5f) }; used = f.invoke(bean, me) as Long - b0 }
            assertTrue("$way ${l.name}: $used bytes in 40000 frames", used < 4000)
        }
    }
}

package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Magneten «lys, ikke dra»: eier, 25. desember 2026, om den forrige: «de hopper agresivt til tider». */
class LightMagnetTest {
    private val row = listOf(SnapLogic.Box(400f, 300f, 700f, 400f), SnapLogic.Box(720f, 300f, 1020f, 400f), SnapLogic.Box(1040f, 300f, 1340f, 400f))
    private fun still(m: LightMagnet, x: Float, y: Float, list: List<SnapLogic.Box> = row, from: Long = 0): Int { for (i in 0..5) m.frame(from + i * 16, list, x, y, false); return m.lit }

    @Test fun nearestWithinReachAndNothingBeyond() {
        val m = LightMagnet()
        assertEquals(0, still(m, 550f, 350f)); assertEquals(1, still(m, 870f, 430f))
        assertEquals("36 up and down, a little more while it is lit", 1, still(m, 870f, 400f + 42f)); assertEquals(-1, still(m, 870f, 400f + 46f)); assertEquals(-1, still(m, 870f, 400f + 38f))
        assertEquals("95 to the side", 2, still(m, 1340f + 90f, 350f)); m.reset(); assertEquals(-1, still(m, 1340f + 97f, 350f))
    }
    @Test fun nothingLightsInFullSpeed() { val m = LightMagnet(); still(m, 550f, 350f); assertEquals(-1, m.frame(200, row, 560f, 350f, true)) }

    /** Stikka glir litt når den trykkes ned: trykket treffer det som lyste, og prikken går tilbake dit, som i dag. */
    @Test fun aSlipDoesNotChangeWhatIsHit() {
        val m = LightMagnet(); still(m, 690f, 350f)
        assertEquals("a slip of two pictures", 0, m.frame(84, row, 730f, 350f, false)); assertTrue("the pictures must go on", m.pending); m.frame(100, row, 730f, 350f, false)
        assertEquals(0, m.press(105, 730f, 350f, 730f, 350f).button)
        m.frame(116, row, 690f, 350f, false); assertTrue(!m.pending); assertEquals(0, m.lit)
        for (t in listOf(132L, 148L, 164L)) assertEquals(0, m.frame(t, row, 730f, 350f, false)); assertEquals("three pictures later", 1, m.frame(180, row, 730f, 350f, false))
        m.press(200, 690f, 350f, 730f, 350f).let { assertEquals(0, it.button); assertEquals(690f, it.dotX, 0f) }
        // Lenge etterpå er det bare det som lyser
        m.press(400, 690f, 350f, 730f, 350f).let { assertEquals(1, it.button); assertEquals("the dot stays", 730f, it.dotX, 0f) }
    }
    @Test fun pressRules() {
        fun LightMagnet.at(x: Float, y: Float) = press(1000, x, y, x, y)
        val m = LightMagnet(); still(m, 550f, 420f)
        m.at(550f, 420f).let { assertEquals("beside: the lit one", 0, it.button); assertEquals("the dot is not moved", 420f, it.dotY, 0f); assertTrue(it.y < 400f && it.beside(row[0]) > 20f) }
        still(m, 870f, 398f); m.at(870f, 398f).let { assertEquals(1, it.button); assertEquals("the dot was on it itself", 0f, it.beside(row[1]), 0f) }
        still(m, 100f, 100f); m.at(100f, 100f).let { assertEquals("nothing lit: where the dot is", -1, it.button); assertEquals(100f, it.x, 0f) }
        m.frame(2000, row, 870f, 350f, true); assertEquals("in full speed: the one under the dot", 1, m.at(870f, 350f).button)
        // Tre prikker oppå enden av en rad: raden lyser, men stedet nærmest prikken er de tre prikkene. Da går trykket der prikken står
        val list = listOf(SnapLogic.Box(100f, 100f, 900f, 200f), SnapLogic.Box(840f, 100f, 900f, 200f)); m.reset()
        still(m, 500f, 150f, list); assertEquals(1, m.frame(100, list, 870f, 150f, false)); assertEquals("lit at once", 1, m.at(870f, 150f).button); m.reset()
        still(m, 870f, 230f, list); assertEquals(1, m.lit); assertEquals(1, m.at(870f, 230f).button)
        still(m, 500f, 230f, list); assertEquals(0, m.at(500f, 230f).button); assertEquals(-1, m.at(870f, 230f).button)
    }
    @Test fun aNewListKeepsTheSameButtonAndNeverAnother() {
        val m = LightMagnet(); still(m, 870f, 420f)
        m.frame(200, listOf(row[2], row[1]), 870f, 420f, false); assertEquals(1, m.lit)
        val gone = listOf(row[0], row[2]); m.frame(216, gone, 870f, 420f, false); assertEquals("the button is gone", -1, m.lit)
        m.frame(232, emptyList(), 870f, 420f, false); assertEquals(-1, m.press(240, 870f, 420f, 870f, 420f).button)
    }

    /** Prikkens vei bilde for bilde mot musa uten magnet, på alle opptakene, med trykkene. Ett punkt forskjell er for mye. */
    @Test fun theDotIsNeverMoved() {
        val mv = MagnetBench.recording.moves; val pr = MagnetBench.recording.presses; var worst = 0f; var n = 0
        for (l in MagnetBench.all) {
            val a = MagnetBench.Light(l.boxes, on = false); val b = MagnetBench.Light(l.boxes); var t = 0L; var p = 0
            for (s in mv) {
                if (s.t - t > 3000) t = s.t - 3000
                while (t < s.t) { a.frame(t); b.frame(t); worst = maxOf(worst, hypot(a.x - b.x, a.y - b.y)); n++; t += 16 }
                while (p < pr.size && pr[p] <= s.t) { a.press(pr[p]); b.press(pr[p]); a.released(pr[p] + 80, s.x, s.y); b.released(pr[p] + 80, s.x, s.y); p++ }
                a.sample(s.t, s.x, s.y); b.sample(s.t, s.x, s.y)
            }
        }
        println("LIGHT moved by the magnet: worst $worst px in $n pictures"); assertEquals(0f, worst, 0f); assertTrue(n > 100_000)
    }

    /** Trykk i ulike bilder av opptakene, også rett etter en melding og før neste bilde: treffer det noe som ikke lyser? */
    @Test fun aPressOnlyHitsWhatIsLit() {
        for (l in MagnetBench.all) {
            var all = 0; var helped = 0; var fast = 0; var dark = 0; var missed = 0; var none = 0; var justLit = 0
            for ((k, s) in MagnetBench.real.withIndex()) for (stop in k % 5 until 140 step 5) for (late in listOf(false, true)) {
                val m = MagnetBench.Light(l.boxes); var t = s.s[0].t - 400; m.sample(t, s.s[0].x, s.s[0].y); while (t < s.s[0].t) { m.frame(t); t += 16 }
                var i = 1; val seen = HashMap<Int, Long>(); repeat(stop) { while (i < s.s.size && s.s[i].t <= t) { val q = s.s[i++]; m.sample(q.t, q.x, q.y) }; m.frame(t); seen[m.lit] = t; t += 16 }
                if (late) { val q = s.s.getOrNull(i) ?: continue; if (q.t > t + 16) continue; t = q.t; m.sample(q.t, q.x, q.y) }
                val got = m.press(t); val b = m.last.button; all++
                if (b >= 0 && got != b) missed++
                if (b >= 0 && m.last.beside(l.boxes[b]) > 0f) { helped++; if (b != m.litThen) dark++ }
                else if (b < 0) { none++; if (got >= 0) dark++ } else if (b == m.litThen) Unit
                else if (m.litThen < 0) fast++ else if (t - (seen[b] ?: -9999L) < 160) justLit++ else dark++
            }
            println("LIGHT ${l.name}: $all presses, $helped decided by the magnet, $none where the dot is, $fast in full speed on the button under the dot, $justLit lit until just before, $dark not lit, $missed beside the chosen button")
            assertEquals(l.name, 0, dark); assertEquals(l.name, 0, missed)
        }
    }

    /** Samme sjåfør med korte blikk som sist (MagnetBench.Driver.drive), og samme knapper for musene. Linjene begynner med LOOK. */
    @Test fun shortLooks() {
        val jobs = listOf(0f, 1.5f).flatMap { shake -> MagnetBench.all.map { it to shake } }
        val r = jobs.parallelStream().map { (l, shake) -> listOf(
            MagnetBench.looks("today", l, shake, 1200) { MagnetBench.Today(l.boxes, false) },
            MagnetBench.looks("light", l, shake, 1200) { MagnetBench.Light(l.boxes) }) }.toList()
        for ((i, j) in jobs.withIndex()) { println("LOOK == ${j.first.name}, shake ${j.second}"); r[i].forEach { println("LOOK $it") } }
        for (shake in listOf(0f, 1.5f)) {
            println("LOOK == ALL, shake $shake")
            val s = r[0].indices.map { n -> MagnetBench.Looks(r[0][n].name, r.filterIndexed { i, _ -> jobs[i].second == shake }.flatMap { it[n].trips }) }
            s.forEach { println("LOOK $it") }; println("LOOK   " + s[1].against(s[0]))
            assertTrue("wrong presses: ${s[1].wrong}, today ${s[0].wrong}", s[1].wrong <= s[0].wrong); assertTrue("eyes: ${s[1].eyes}, today ${s[0].eyes}", s[1].eyes < s[0].eyes + 0.1)
        }
    }

    /** Lyset skal ikke hoppe mellom tette knapper: bytter i minuttet mens hånden går, og hvor ofte det går rett tilbake (A, B, A innen 0,3 s). */
    @Test fun theLightIsSteady() {
        for (l in MagnetBench.all) {
            fun count(m: MagnetBench.Mouse): String {
                var t = 0L; var lit = -1; var was = -1; var at = 0L; var n = 0; var back = 0; var ms = 0L
                for (s in MagnetBench.recording.moves) {
                    if (s.t - t > 1000) t = s.t - 1000
                    while (t < s.t) { m.frame(t); if (m.lit != lit) { n++; if (m.lit == was && t - at < 300 && m.lit >= 0) back++; was = lit; lit = m.lit; at = t }; t += 16; ms += 16 }
                    m.sample(s.t, s.x, s.y)
                }
                return "%.1f changes a minute, %.2f back again".format(java.util.Locale.US, n * 60_000.0 / ms, back * 60_000.0 / ms)
            }
            println("STEADY ${l.name}: today ${count(MagnetBench.Today(l.boxes, false))} | light ${count(MagnetBench.Light(l.boxes))}")
        }
    }

    @Test fun cost() {
        val boxes = MagnetBench.allApps.boxes
        fun run(f: (Long, Float, Float) -> Unit): Double { val r = java.util.Random(1); val xs = FloatArray(1000) { r.nextFloat() * 1919 }; val ys = FloatArray(1000) { r.nextFloat() * 719 }
            repeat(200_000) { f(it.toLong(), xs[it % 1000], ys[it % 1000]) }; val a = System.nanoTime(); repeat(400_000) { f(it.toLong(), xs[it % 1000], ys[it % 1000]) }; return (System.nanoTime() - a) / 400_000_000.0 }
        var cur = -1; val m = LightMagnet()
        println("LIGHT cost: today %.2f µs a picture, light %.2f µs (the choice alone, ${boxes.size} buttons)".format(java.util.Locale.US,
            run { _, x, y -> cur = SnapLogic.pick(boxes, x, y, 36f, 36f / 95f, cur) }, run { t, x, y -> m.frame(t * 16, boxes, x, y, false) }))
    }
}

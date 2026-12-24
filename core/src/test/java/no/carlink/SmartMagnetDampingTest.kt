package no.carlink

import no.carlink.SmartMagnet.Tune
import no.carlink.SmartMagnet.Way
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.math.max

/**
 * Demping: den smarte magneten skal gå roligere enn «Fast response» (eier, 23. desember 2026: «magneten må ha mer demping enn fast response»).
 * Alt måles på opptakene fra bilen (joystick-trykk-202612.txt), med samme bevegelser og samme knapper for alle musene, 16 ms per bilde.
 */
class SmartMagnetDampingTest {
    /**
     * [jump] = lengste steg prikken tar på ett bilde, [jump99] = steget bare 1 av 100 bilder går over mens hånden beveger seg.
     * [turns] = hvor mange ganger i minuttet (mens hånden beveger seg) prikken snur fra et bilde til det neste, begge steg over 1 punkt.
     * [dance] = hvor mye steget endrer seg fra bilde til bilde mens hånden beveger seg (samme mål som i PointerMotionTest), i punkter.
     * [still] = hvor langt prikken går per sekund når hånden har vært i ro (samlet under 16 punkter) i 0,3 s.
     * [past] = andel strøk der prikken går mer enn 12 punkter forbi stedet den ender på, og må tilbake, i prosent. [pastPx] = det lengste (9 av 10 er kortere).
     * [arrive] = tid fra strøket begynner til prikken er innen 20 punkter fra der den ender, i ms (midterste strøk).
     */
    class Calm(val jump: Float, val jump99: Float, val turns: Double, val dance: Double, val still: Double, val past: Double, val pastPx: Double, val arrive: Double) {
        override fun toString() = "jump %4.0f, 99 %% %4.0f | turns %5.1f/min, dance %5.2f, still %5.2f px/s | past %4.1f %%, %4.0f px | arrives %4.0f ms"
            .format(java.util.Locale.US, jump, jump99, turns, dance, still, past, pastPx, arrive)
    }

    private fun measure(make: (List<SnapLogic.Box>) -> MagnetBench.Mouse, layouts: List<MagnetBench.Layout> = MagnetBench.all): Calm {
        val mv = MagnetBench.recording.moves
        val steps = ArrayList<Float>(); var turns = 0; var dance = 0.0; var still = 0.0; var stillN = 0
        val over = ArrayList<Double>(); val arrive = ArrayList<Double>()
        for (l in layouts) {
            val m = make(l.boxes); var t = 0L; var dx = 0f; var dy = 0f
            for (i in 1 until mv.size) {
                val a = mv[i - 1]; val b = mv[i]; if (b.t - t > 3000) t = b.t - 3000
                m.sample(a.t, a.x, a.y)
                while (t < b.t) {
                    val x = m.x; val y = m.y; m.frame(t)
                    if (x >= 0) {
                        val ex = m.x - x; val ey = m.y - y
                        // Hånden beveger seg: siste melding er ny, og den før den også
                        if (t - a.t < 100 && i > 1 && a.t - mv[i - 2].t < 100) {
                            steps.add(hypot(ex, ey)); dance += hypot(ex - dx, ey - dy)
                            if (hypot(ex, ey) > 1f && hypot(dx, dy) > 1f && ex * dx + ey * dy < 0) turns++
                        }
                        // Hånden er i ro: alle meldingene de siste 0,3 s ligger innen 16 punkter fra den siste
                        var j = i - 1; var calm = true
                        while (j >= 0) { if (hypot(mv[j].x - a.x, mv[j].y - a.y) > 16f) { calm = false; break }; if (mv[j].t <= t - 300) break; j-- }
                        if (calm && j >= 0) { still += hypot(ex, ey); stillN++ }
                        dx = ex; dy = ey
                    }
                    t += 16
                }
            }
            for (tr in MagnetBench.real) {
                val m2 = make(l.boxes); val s = tr.s; var u = s[0].t - 600; m2.sample(u, s[0].x, s[0].y)
                while (u < s[0].t) { m2.frame(u); u += 16 }
                val xs = ArrayList<Float>(); val ys = ArrayList<Float>(); val x0 = m2.x; val y0 = m2.y; var i = 1
                while (u < tr.press + 250) { while (i < s.size && s[i].t <= u) { m2.sample(s[i].t, s[i].x, s[i].y); i++ }; m2.frame(u); xs.add(m2.x); ys.add(m2.y); u += 16 }
                val ex = xs.last(); val ey = ys.last(); val d = hypot(ex - x0, ey - y0); if (d < 40) continue
                var p = 0.0; for (n in xs.indices) p = max(p, (((xs[n] - ex) * (ex - x0) + (ys[n] - ey) * (ey - y0)) / d).toDouble())
                over.add(p); arrive.add((xs.indices.last { hypot(xs[it] - ex, ys[it] - ey) > 20f || it == 0 } + 1) * 16.0)
            }
        }
        steps.sort(); over.sort(); arrive.sort()
        return Calm(steps.last(), steps[steps.size * 99 / 100], turns / (steps.size * 16.0 / 60_000), dance / steps.size, still / (stillN * 0.016),
            over.count { it > 12 } * 100.0 / over.size, over[over.size * 9 / 10], arrive[arrive.size / 2])
    }

    @Test fun calmerThanFastResponse() {
        val today = measure({ MagnetBench.Today(it, false) }); val fast = measure({ MagnetBench.Today(it, true) })
        println("CALM today        $today"); println("CALM fast         $fast")
        for (way in Way.entries) for (s in listOf(0f, 0.25f, 0.5f, 1f)) {
            val r = measure({ MagnetBench.Smart(it, way, 0.5f, Tune(s)) }); println("CALM " + "$way $s".padEnd(12) + " $r")
            // Tydelig roligere enn Fast response, på hver styrke. Grensene ligger litt over det som er målt
            assertTrue("$way $s: longest step in one picture ${r.jump}, Fast response ${fast.jump}", r.jump < fast.jump * 0.85f)
            assertTrue("$way $s: 99 % of the steps ${r.jump99}, Fast response ${fast.jump99}", r.jump99 < fast.jump99 * 1.05f)
            assertTrue("$way $s: turns ${r.turns}, Fast response ${fast.turns}", r.turns < fast.turns * 0.5)
            assertTrue("$way $s: uneven steps ${r.dance}, Fast response ${fast.dance}", r.dance < fast.dance * 0.72)
            assertTrue("$way $s: moves with the hand still ${r.still}, Fast response ${fast.still}", r.still < fast.still * 0.65)
            assertTrue("$way $s: past the place it ends ${r.past}, Fast response ${fast.past}", r.past < fast.past * 0.6)
        }
    }
}

package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/**
 * «Fast response» (3.1.5) spilt av på ekte joystickbevegelser fra bilen: 1011 posisjoner med tid fra bil-økten 20. desember 2026
 * (stikka i ro, sakte sirkel, raskt fram og tilbake, sikte og trykke, hold og dra). Pekeren tegnes 60 ganger i sekundet, slik som
 * på skjermen, med den gamle og den nye beregningen. «Fasit» er stikkas vei mellom to meldinger (rett linje mellom dem).
 * Kravene: klart mindre etterslep, ikke mer dansing eller sprett mens den beveges, og ikke mer skjelving når stikka står i ro.
 */
class PointerMotionTest {
    private class S(val t: Long, val x: Float, val y: Float)

    private val samples: List<S> by lazy {
        javaClass.classLoader!!.getResource("joystick-20261220.txt")!!.readText().lines().filter { it.isNotBlank() }.map { l ->
            val (t, x, y) = l.trim().split(' ').map { it.toInt() }
            // Som JoyMouseService uten læring: 10–245 → skjermen 1920×720, y snudd
            S(t.toLong(), ((x - 10) / 235f).coerceIn(0f, 1f) * 1919f, (1f - ((y - 10) / 235f).coerceIn(0f, 1f)) * 719f)
        }
    }

    private class Result(val lag: Double, val lagMoving: Double, val jitterStill: Double, val worst: Double, val dance: Double, val against: Double)

    /** Spiller av hele opptaket. [fast] = den nye beregningen. [base] = lært utglatting (0,45–0,55 i bilen). */
    private fun replay(fast: Boolean, base: Float = 0.5f, m: PointerMotion = PointerMotion(), gain: Float = PointerMotion.FOLLOW_GAIN): Result {
        var cx = -1f; var cy = -1f
        var speed = 0f; var lastPx = 0f; var lastPy = 0f; var posAt = 0L
        var i = 0
        var px1 = Float.NaN; var py1 = Float.NaN; var px2 = Float.NaN; var py2 = Float.NaN
        var danceSum = 0.0; var againstN = 0
        var lagSum = 0.0; var lagN = 0; var movSum = 0.0; var movN = 0; var stillSum = 0.0; var stillN = 0; var worst = 0.0
        var t = samples.first().t
        var rawX = 0f; var rawY = 0f
        while (t <= samples.last().t) {
            while (i < samples.size && samples[i].t <= t) {
                val s = samples[i]; rawX = s.x; rawY = s.y
                // Som JoyMouseService.onPosition
                speed = speed * 0.4f + hypot(rawX - lastPx, rawY - lastPy) / (s.t - posAt).coerceIn(20, 200) * 0.6f
                lastPx = rawX; lastPy = rawY; posAt = s.t
                m.sample(s.t, rawX, rawY)
                i++
            }
            if (i > 0) {
                val (tx, ty) = if (fast) m.predict(t) else rawX to rawY
                if (cx < 0) { cx = tx; cy = ty }
                val f = if (fast) PointerMotion.follow(base, speed, gain) else base
                val ox = cx; val oy = cy
                cx += (tx - cx) * f; cy += (ty - cy) * f
                if (i < samples.size) {
                    // Fasit: stikkas vei mellom forrige og neste melding
                    val a = samples[i - 1]; val b = samples[i]
                    val k = ((t - a.t).toFloat() / (b.t - a.t).coerceAtLeast(1)).coerceIn(0f, 1f)
                    val trueX = a.x + (b.x - a.x) * k; val trueY = a.y + (b.y - a.y) * k
                    val lag = hypot(cx - trueX, cy - trueY).toDouble()
                    lagSum += lag; lagN++
                    val stickMoved = hypot(b.x - a.x, b.y - a.y)
                    // Etterslep mens stikka beveger seg jevnt (ikke over pauser i meldingene eller hopp tvers over skjermen)
                    if (stickMoved > 8f && stickMoved < 300f && b.t - a.t < 200) {
                        movSum += lag; movN++; worst = maxOf(worst, lag)
                        // Dansing: hvor mye prikkens bevegelse rykker fra bilde til bilde (andre-differansen), og bilder der prikken går
                        // motsatt vei av stikka (spretter tilbake)
                        if (!px2.isNaN()) danceSum += hypot(cx - 2 * px1 + px2, cy - 2 * py1 + py2)
                        if ((cx - ox) * (b.x - a.x) + (cy - oy) * (b.y - a.y) < -4f) againstN++
                    }
                    // Skjelving: stikka har stått (nesten) i ro i minst 0,3 s – da skal prikken også stå i ro
                    if (i >= 4 && (i - 4 until i).all { j -> hypot(samples[j + 1].x - samples[j].x, samples[j + 1].y - samples[j].y) < 4f } &&
                        b.t - samples[i - 4].t >= 300) { stillSum += hypot(cx - ox, cy - oy); stillN++ }
                }
            }
            px2 = px1; py2 = py1; px1 = cx; py1 = cy
            t += 16
        }
        return Result(lagSum / lagN, movSum / movN, stillSum / stillN, worst, danceSum / movN, againstN * 100.0 / movN)
    }

    @Test fun fastResponseFollowsTheStickCloserWithoutMoreShake() {
        assertTrue(samples.size > 1000)
        for (base in listOf(0.45f, 0.5f, 0.55f)) {
            val old = replay(false, base); val new = replay(true, base)
            println(("base $base · old: lag %.1f px (moving %.1f), dance %.2f, bounce back %.1f %%, shake when still %.2f px/frame, worst %.0f · " +
                "new: lag %.1f px (moving %.1f), dance %.2f, bounce back %.1f %%, shake %.2f, worst %.0f").format(old.lag, old.lagMoving, old.dance, old.against,
                old.jitterStill, old.worst, new.lag, new.lagMoving, new.dance, new.against, new.jitterStill, new.worst))
            assertTrue("lag while moving must drop by at least 12 %: ${old.lagMoving} → ${new.lagMoving}", new.lagMoving < old.lagMoving * 0.88)
            // 3.1.5 danset (eier: «sprettball»): 22 → 36. 3.2.0 (eier: «kan dempes litt til»): roligere enn den gamle pekeren
            assertTrue("calmer than before while moving: ${old.dance} → ${new.dance}", new.dance <= old.dance * 0.95)
            assertTrue("no more bouncing back: ${old.against} → ${new.against} %", new.against <= old.against + 2.0)
            assertTrue("overall lag must drop: ${old.lag} → ${new.lag}", new.lag < old.lag)
            assertTrue("no more shake when still: ${old.jitterStill} → ${new.jitterStill}", new.jitterStill <= old.jitterStill * 1.15 + 0.05)
            assertTrue("no big overshoot: worst ${old.worst} → ${new.worst}", new.worst <= old.worst * 1.1)
        }
    }

    @Test fun offIsExactlyTheOldBehaviour() {
        // Uten «Fast response»: målet er siste posisjon og utglattingen den lærte – ingen forutsigelse
        val m = PointerMotion()
        assertEquals(0f to 0f, m.predict(100))
        m.sample(0, 100f, 100f)
        assertEquals(100f to 100f, m.predict(500))                   // gammel melding: ingen forutsigelse
        assertEquals(0.5f, PointerMotion.follow(0.5f, 0.1f), 0f)    // sakte: samme utglatting som før
        assertEquals(0.5f, PointerMotion.follow(0.5f, 5f), 0f)      // fort: samme utglatting (3.2.0; 3.1.5 hadde 0,9 – danset)
        assertEquals(36f, PointerMotion.dragThreshold(60f), 0f)
        assertEquals(84f, PointerMotion.dragThreshold(140f), 0.01f)
    }
}

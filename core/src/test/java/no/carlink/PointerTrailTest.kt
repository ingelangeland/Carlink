package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.hypot

/**
 * «Hvor siktet du like før trykket» ble flyttet ut av JoyMouseService (3.1.3). Koden slik den var i 3.1.2 ligger her, og begge
 * kjøres på tusenvis av tilfeldige, men realistiske bevegelser (bilder hvert 8–40 ms, stikka i ro, sakte, raskt, hopp, trykk
 * når som helst). Ett eneste ulikt svar stopper bygget.
 */
class PointerTrailTest {
    /** JoyMouseService slik den var i 3.1.2 (bare feltene og funksjonene for sporet). */
    private class Old {
        val histT = LongArray(32); val histX = FloatArray(32); val histY = FloatArray(32)
        var histI = 0; var histN = 0
        val histRX = FloatArray(32); val histRY = FloatArray(32); val histTarget = arrayOfNulls<String>(32)
        var aimI = -1
        var tx = 0f; var ty = 0f; var cx = -1f; var cy = -1f; var snapTarget: String? = null

        fun record(now: Long) {
            histRX[histI] = tx; histRY[histI] = ty
            histT[histI] = now; histX[histI] = cx; histY[histI] = cy; histTarget[histI] = snapTarget
            histI = (histI + 1) % 32; if (histN < 32) histN++
        }

        fun aimBefore(now: Long): Triple<Float, Float, Float> {
            var prev = -1
            for (k in 0 until histN) {
                val i = (histI - 1 - k + 32) % 32
                val age = now - histT[i]
                if (age > 450) break
                if (age >= 40 && prev >= 0) {
                    val v = hypot(histRX[prev] - histRX[i], histRY[prev] - histRY[i])
                    if (v < 6f) { aimI = i; return Triple(histX[i], histY[i], hypot(tx - histRX[i], ty - histRY[i])) }
                }
                prev = i
            }
            val (x, y) = posBefore(now - 180)
            return Triple(x, y, -1f)
        }

        fun posBefore(t: Long): Pair<Float, Float> {
            var best = -1; var oldest = -1
            for (k in 0 until histN) {
                val i = (histI - 1 - k + 32) % 32
                oldest = i
                if (histT[i] <= t) { best = i; break }
            }
            val i = if (best >= 0) best else oldest
            aimI = i
            return if (i >= 0) histX[i] to histY[i] else cx to cy
        }
    }

    @Test fun sameAsBeforeOnRandomMovements() {
        val r = java.util.Random(20261220)
        var checks = 0
        repeat(400) { run ->
            val old = Old(); val new = PointerTrail<String>()
            var now = 1_000L + r.nextInt(100_000)
            // Trykk helt i starten også (tomt spor)
            if (run % 10 == 0) {
                assertEquals(old.aimBefore(now), new.aimBefore(now, old.tx, old.ty, old.cx, old.cy)); assertEquals(old.aimI, new.aim)
            }
            val steps = 5 + r.nextInt(150)
            for (s in 0 until steps) {
                now += 8 + r.nextInt(33) + (if (r.nextInt(30) == 0) r.nextInt(900) else 0)      // av og til en pause
                when (r.nextInt(4)) {
                    0 -> Unit                                                                     // i ro
                    1 -> { old.tx += r.nextFloat() * 6 - 3; old.ty += r.nextFloat() * 6 - 3 }    // skjelving
                    2 -> { old.tx += r.nextFloat() * 40 - 20; old.ty += r.nextFloat() * 40 - 20 } // bevegelse
                    else -> { old.tx = r.nextFloat() * 1920; old.ty = r.nextFloat() * 720 }        // hopp
                }
                old.cx = if (old.cx < 0) old.tx else old.cx + (old.tx - old.cx) * 0.45f
                old.cy = if (old.cy < 0) old.ty else old.cy + (old.ty - old.cy) * 0.45f
                old.snapTarget = if (r.nextInt(3) == 0) null else "button${r.nextInt(5)}"
                old.record(now); new.record(now, old.tx, old.ty, old.cx, old.cy, old.snapTarget)
                if (r.nextInt(6) == 0) {
                    val at = now + r.nextInt(300)
                    assertEquals("run $run step $s", old.aimBefore(at), new.aimBefore(at, old.tx, old.ty, old.cx, old.cy))
                    assertEquals(old.aimI, new.aim)
                    if (new.aim >= 0) {
                        assertEquals(old.histTarget[old.aimI], new.aimTarget())
                        assertEquals(old.histRX[old.aimI], new.aimRawX()); assertEquals(old.histRY[old.aimI], new.aimRawY())
                    }
                    val t = now - r.nextInt(600)
                    assertEquals(old.posBefore(t), new.posBefore(t, old.cx, old.cy)); assertEquals(old.aimI, new.aim)
                    checks++
                }
            }
        }
        org.junit.Assert.assertTrue("only $checks checks", checks > 2000)
    }
}

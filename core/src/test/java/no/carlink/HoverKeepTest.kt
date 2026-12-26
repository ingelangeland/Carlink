package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Én tur over en knapp med vekslende fart: den skal vokse én gang og slippe én gang (eieren, 25. desember: klokken vokste flere ganger). */
class HoverKeepTest {
    /** Klokken er 425 punkter bred. Musa velger den til 36 punkter utenfor, men ikke når den går fort. Gir (vokste, slapp, hvor den slapp). */
    private fun pass(phase: Int, keeps: Boolean = true): Triple<Int, Int, Float> {
        var grew = 0; var let = 0; var letAt = 0f
        var dot = 0f
        val now = HoverNow<String>({ false }, { _, on -> if (on) grew++ else { let++; letAt = dot } })
        val keep = HoverKeep()
        val left = 400f; val right = 825f
        var raw = 0f; dot = 0f; var t = 1000L
        repeat(150) {
            t += 16
            val fast = ((t + phase) / 130) % 2 == 0L
            if (raw < 1400f) raw += 16 * if (fast) 2.2f else 0.45f
            val picked = !fast && raw > left - 36 && raw < right + 36
            if (picked) { keep.chosen(t, dot, 50f); now.set("clock") }
            else if (!keeps || !keep.keep(t, dot, 50f, dot in left..right)) now.set(null)
            dot += (raw - dot) * 0.45f
        }
        return Triple(grew, let, letAt)
    }

    @Test fun onePassGrowsOnce() {
        for (phase in 0 until 260 step 10) {
            val (grew, let, at) = pass(phase)
            assertEquals("phase $phase", 1, grew); assertEquals("phase $phase", 1, let)
            assertTrue("let go at $at", at > 825f - 60 && at < 825f + 300)
        }
        // Slik var det: uten å holde den vokser den flere ganger
        assertTrue((0 until 260 step 10).maxOf { pass(it, keeps = false).first } >= 2)
    }

    @Test fun nothingStaysWhenTheDotRests() {
        val k = HoverKeep()
        k.chosen(1000, 10f, 10f)
        assertTrue(k.keep(1090, 10f, 10f, false)); assertFalse(k.keep(1100, 10f, 10f, false))
        assertTrue(k.keep(1140, 10f, 10f, true)); assertFalse(k.keep(1150, 10f, 10f, true))
        // Går den, holdes den; stopper den uten at noe er valgt, slipper den
        for (i in 1..20) assertTrue(k.keep(1150L + i * 16, 10f + i * 5, 10f, true))
        assertFalse(k.keep(1150L + 320 + 150, 110f, 10f, true))
    }

    @Test fun leavingLetsGo() {
        val k = HoverKeep()
        k.chosen(1000, 0f, 0f)
        assertTrue(k.keep(1300, 300f, 0f, true))
        assertFalse(k.keep(1316, 340f, 0f, false))
    }
}

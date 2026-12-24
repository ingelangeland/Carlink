package no.carlink

import no.carlink.TapRules.Verdict.HIT
import no.carlink.TapRules.Verdict.MISS
import no.carlink.TapRules.Verdict.NOT_COUNTED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class TapRulesTest {
    /** Slik JoyMouseService bruker reglene: et nytt trykk [ms] etter, flyttet [dx],[dy]. */
    private fun second(known: Boolean, ms: Long, dx: Int, dy: Int) =
        TapRules.verdict(known, TapRules.triedAgain(ms, hypot(dx.toFloat(), dy.toFloat())))

    /** Alle ti fra loggen 20.–22. desember 2026 der ingen knapper var kjent (åtte i YouTube Music, to i Android-innstillinger). */
    @Test fun realTapsWithNoButtonsKnownAreNotCounted() {
        val real = listOf(Triple(1004L, 15, -52), Triple(1112L, -77, -28), Triple(1264L, -69, 38), Triple(1169L, -46, 0), Triple(974L, 23, -69),
            Triple(777L, 46, 23), Triple(1190L, -14, 2), Triple(960L, 46, 22), Triple(871L, 63, 20), Triple(826L, -63, 2))
        for ((ms, dx, dy) in real) {
            assertTrue("$ms $dx $dy", TapRules.triedAgain(ms, hypot(dx.toFloat(), dy.toFloat())))   // ble regnet som bom før
            assertEquals(NOT_COUNTED, second(false, ms, dx, dy))
        }
    }

    /** Ekte bom fra samme logg, med kjente knapper: teller som før. */
    @Test fun realMissesWithKnownButtonsStillCount() {
        assertEquals(MISS, second(true, 862, 23, -95))     // 22. desember 16:55:47, 135 px fra nærmeste knapp
        assertEquals(MISS, second(true, 1406, -51, 11))    // 16:22:11, 59 px fra
        assertEquals(MISS, second(true, 1117, 0, -41))     // 16:14:54, på en knapp
    }

    @Test fun aTapNobodyCorrectedIsAHitOnlyWhenButtonsWereKnown() {
        assertEquals(HIT, TapRules.verdict(true, false)); assertEquals(NOT_COUNTED, TapRules.verdict(false, false))
    }
    @Test fun backRightAfterATapFollowsTheSameRule() {
        assertEquals(MISS, TapRules.verdict(true, true)); assertEquals(NOT_COUNTED, TapRules.verdict(false, true))
    }
    /** Dagens magnet skal være helt som før når den smarte slås av: treff og bom med den smarte lærer den ingenting. */
    @Test fun tapsWithTheSmartMagnetTeachNothing() {
        for (v in TapRules.Verdict.entries) assertFalse("$v", TapRules.learns(v, smartMagnet = true))
        assertTrue(TapRules.learns(HIT, smartMagnet = false)); assertTrue(TapRules.learns(MISS, smartMagnet = false)); assertFalse(TapRules.learns(NOT_COUNTED, smartMagnet = false))
    }
    @Test fun limitsAreAsBefore() {
        assertTrue(TapRules.triedAgain(1499, 10f)); assertTrue(TapRules.triedAgain(0, 139.9f))
        assertFalse(TapRules.triedAgain(1500, 50f)); assertFalse(TapRules.triedAgain(500, 9.9f)); assertFalse(TapRules.triedAgain(500, 140f))
    }
}

package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import no.carlink.CompileRule.Next
import org.junit.Test

class CompileRuleTest {
    private val min = 60_000L
    private fun CompileRule.at(m: Int, on: Boolean = true, conn: Boolean = true, idle: Long = 10 * min, busy: Boolean = false) =
        ready(m * min, on, conn, idle, busy)

    @Test fun waitsFiveMinutesWithTheCarOnAndThePhoneConnected() {
        val r = CompileRule()
        for (m in 100..104) assertFalse(r.at(m))
        assertTrue(r.at(105))
    }

    @Test fun carOffOrNoPhoneStartsTheWaitAgain() {
        val r = CompileRule()
        for (m in 0..4) r.at(m)
        assertFalse(r.at(5, on = false))
        for (m in 6..10) assertFalse(r.at(m))
        assertFalse(r.at(11, conn = false))
        for (m in 12..16) assertFalse(r.at(m))
        assertTrue(r.at(17))
    }

    @Test fun neverWhileTheScreenIsInUseOrBusy() {
        val r = CompileRule()
        for (m in 0..5) r.at(m)
        assertFalse(r.at(6, idle = 59_000))
        assertFalse(r.at(7, busy = true))
        assertTrue(r.at(8))                  // ventetiden begynner ikke på nytt av dette
    }

    @Test fun aNewInstallOfTheSameVersionCountsAsNew() {
        assertEquals(CompileRule.stamp(327, 5), CompileRule.stamp(327, 5))
        assertNotEquals(CompileRule.stamp(327, 5), CompileRule.stamp(327, 6))
    }

    @Test fun readsAndroidsAnswer() {
        assertEquals("Success", CompileRule.result("Success\n"))
        assertEquals("failed: Failure: package x could not be compiled", CompileRule.result("Failure: package x could not be compiled\n"))
        assertEquals("failed: no text", CompileRule.result("\n"))
        assertEquals("no answer within the time limit", CompileRule.result(null))
    }

    @Test fun readsTheStateOfTheRightApp() {
        val out = "Dexopt state:\n  [com.other]\n    path: /data/app/com.other-1/base.apk\n      arm64: [status=run-from-apk] [reason=unknown]\n" +
            "  [no.carlink.launcher]\n    path: /data/app/no.carlink.launcher-CeM4==/base.apk\n      arm64: [status=speed-profile] [reason=install]\n" +
            "  [no.path]\n  [com.last]\n    path: x\n      arm64: [status=quicken] [reason=install]\n"
        assertEquals("speed-profile", CompileRule.state(out, "no.carlink.launcher"))
        assertEquals("run-from-apk", CompileRule.state(out, "com.other"))
        assertEquals(null, CompileRule.state(out, "no.path"))
        assertEquals(null, CompileRule.state(out, "not.there"))
        assertEquals(null, CompileRule.state(null, "no.carlink.launcher"))
        assertTrue(CompileRule.broken("run-from-apk"))
        assertFalse(CompileRule.broken("speed-profile")); assertFalse(CompileRule.broken(null))
    }

    @Test fun compilesAtMostTwicePerInstall() {
        assertEquals(Next.COMPILE, CompileRule.next(68, 0, false))
        assertEquals(Next.COMPILE, CompileRule.next(68, 1, false))
        assertEquals(Next.GIVE_UP, CompileRule.next(68, 2, false))
        assertEquals(Next.COMPILE, CompileRule.next(-1, 1, false))       // fila er borte: oversetteren døde
        assertEquals(Next.COMPILE, CompileRule.next(0, 1, true))
        assertEquals(Next.DONE, CompileRule.next(6_000, 1, true))
        assertEquals(Next.DONE, CompileRule.next(6_000, 0, false))       // oversatt av andre enn CarLink
        assertEquals(Next.GIVE_UP, CompileRule.next(6_000, 3, false))
        assertEquals(Next.CHECK_STATE, CompileRule.next(6_000, 1, false)) // stor fil, men aldri sett ferdig
    }

    @Test fun readsWhenTheScreenWasLastUsed() {
        assertEquals(8901L, CompileRule.sinceUse("  mLastUserActivityTime=1234567 (8901 ms ago)\n"))
        assertEquals(0L, CompileRule.sinceUse("  mLastUserActivityTime=1234567 (now)"))
        assertEquals(null, CompileRule.sinceUse("  mLastUserActivityTimeNoChangeLights=5 (7 ms ago)"))
        assertEquals(null, CompileRule.sinceUse(null))
        assertFalse(CompileRule.quiet(59_999)); assertTrue(CompileRule.quiet(60_000))
    }

    @Test fun neverWithAMapOrAnotherAppInFront() {
        assertTrue(CompileRule.homeIdle(true, "home", false))
        assertFalse(CompileRule.homeIdle(false, "home", false))                 // Google Maps eller en annen app fremme
        assertFalse(CompileRule.homeIdle(true, "home", true))                   // navigasjon i gang, også fra telefonen
        assertFalse(CompileRule.homeIdle(true, "split view map", false))
        assertFalse(CompileRule.homeIdle(true, "home, settings open", false))
        assertFalse(CompileRule.homeIdle(true, "", false))
    }
}

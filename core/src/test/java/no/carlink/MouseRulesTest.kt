package no.carlink

import no.carlink.MouseRules.BACKUP
import no.carlink.MouseRules.MAIN
import no.carlink.MouseRules.Step.GIVE_UP
import no.carlink.MouseRules.Step.OFF_ON
import no.carlink.MouseRules.Step.PUT_BACK
import no.carlink.MouseRules.Step.SWITCH
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MouseRulesTest {
    private val x = "com.a/com.a.Reader"
    private val y = "com.b.app/.Helper\$In"

    @Test fun emptyAndNull() {
        for (cur in listOf(null, "", "null", ":", " ")) { assertEquals(MAIN, MouseRules.list(cur, MAIN)); assertEquals("", MouseRules.list(cur, null)) }
    }
    @Test fun othersAreKeptBeforeBetweenAndAfter() {
        assertEquals("$x:$y:$MAIN", MouseRules.list("$x:$MAIN:$y", MAIN))
        assertEquals("$x:$y", MouseRules.list("$MAIN:$x:$BACKUP:$y", null))
        assertEquals("$x:$y:$BACKUP", MouseRules.list("$x:$y:$MAIN", BACKUP))
        assertEquals("$x:$y:$MAIN", MouseRules.list("$x:$y", MAIN))
    }
    /** Etter 3.9.0 med reserven i bruk sto begge i lista, og begge kom (laboratoriet 23. desember). */
    @Test fun neverBothOfOurs() {
        assertEquals(MAIN, MouseRules.list("$BACKUP:$MAIN", MAIN)); assertEquals(BACKUP, MouseRules.list("$BACKUP:$MAIN:$MAIN", BACKUP))
    }
    @Test fun aNameThatOnlyLooksLikeOursIsLeftAlone() =
        assertEquals("${MAIN}2:other.app/no.carlink.BackupMouse:$MAIN", MouseRules.list("${MAIN}2:other.app/no.carlink.BackupMouse", MAIN))
    /** En rar linje må aldri hindre musa, og aldri bli kjørt som en kommando. (Laboratoriet: lista var to anførselstegn.) */
    @Test fun aStrangeListIsKeptAndTheMouseStillComes() {
        assertEquals("\"\":$MAIN", MouseRules.list("\"\"", MAIN)); assertEquals("$x:a'; rm -rf:$MAIN", MouseRules.list("$x:a'; rm -rf", MAIN))
        assertEquals("'a'\\''; rm -rf'", MouseRules.quoted("a'; rm -rf")); assertEquals("''", MouseRules.quoted("")); assertEquals("'$y'", MouseRules.quoted(y))
    }

    @Test fun normalStartEscalatesOnlyAfterTheSlowestNormalConnection() {
        val s = MouseRules.stages(false)
        assertEquals(listOf(PUT_BACK, OFF_ON, SWITCH, GIVE_UP), s.map { it.step })
        assertEquals(1_500L, s[0].atMs)                    // som før
        assertTrue(s[1].atMs >= 2 * 5_000)                 // tregeste vanlige i bilen: 5,0 s våken tid
        assertEquals(s.sortedBy { it.atMs }, s)
    }
    @Test fun aKnownLockGoesStraightToTheBackupAndStillEnds() {
        val s = MouseRules.stages(true); assertEquals(listOf(PUT_BACK, OFF_ON, GIVE_UP), s.map { it.step })
    }
    @Test fun theLockIsForgottenWhenTheScreenIsRestarted() {
        assertTrue(MouseRules.lockedNow(7, 7)); assertFalse(MouseRules.lockedNow(7, 8)); assertFalse(MouseRules.lockedNow(-1, -1)); assertFalse(MouseRules.lockedNow(-1, 3))
        assertFalse(MouseRules.lockedNow(7, -1))      // telleren mangler: regnes som startet på nytt
        assertFalse(MouseRules.lockedNow(7, 0)); assertFalse(MouseRules.lockedNow(7, 1))   // telleren er nullstilt
    }
    @Test fun nothingIsTriedWhenTheCarIsOff() {
        assertTrue(MouseRules.carOff(false, null)); assertTrue(MouseRules.carOff(true, "com.spd.screen.saver/.MainActivity"))
        assertFalse(MouseRules.carOff(true, "no.carlink.launcher/no.carlink.ReceiverActivity")); assertFalse(MouseRules.carOff(true, null))
        assertEquals(listOf(10_000L, 10_000L, 30_000L, 30_000L, 60_000L), (0..4).map { MouseRules.waitMs(it) })
    }

    @Test fun afterGivingUpNothingIsTriedUntilTheCarComesOn() {
        val r = MouseRun(); assertTrue(r.begin()); assertFalse(r.begin()); r.end(gaveUp = true)
        assertFalse(r.begin()); assertFalse(r.begin())                          // CarLink vises igjen: fortsatt stille
        assertEquals(MouseRun.CarOn.NEW_RUN, r.carOn()); assertTrue(r.begin())   // bilen slås på: ett nytt løp
        r.end(gaveUp = true); assertFalse(r.begin())                            // ikke flere før neste gang
        assertEquals(MouseRun.CarOn.NEW_RUN, r.carOn())
    }
    @Test fun aRunThatWaitsForTheCarIsWokenButACountingOneIsLeftAlone() {
        val r = MouseRun(); r.begin(); assertEquals(MouseRun.CarOn.NOTHING, r.carOn())
        r.waiting = true; assertEquals(MouseRun.CarOn.SOONER, r.carOn()); assertTrue(MouseRules.CAR_ON_MS <= 5_000)
    }
    @Test fun carOnWithAWorkingMouseDoesNothing() {
        val r = MouseRun(); assertEquals(MouseRun.CarOn.NOTHING, r.carOn()); r.begin(); r.end(gaveUp = false); r.connected(); assertEquals(MouseRun.CarOn.NOTHING, r.carOn())
    }
}

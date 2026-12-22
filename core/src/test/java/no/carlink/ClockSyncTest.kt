package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClockSyncTest {
    private val wall = 1_797_944_360_000L; private val up = 4_800_000L
    private val m = ClockSync.Mark(wall, up, 7)

    /** Bilen 22. desember: 47 minutter parkert, telleren gikk, klokka sto. */
    @Test fun addsTheTimeTheCounterHasRun() = assertEquals(wall + 2_785_000, ClockSync.expected(m, up + 2_785_000, 7))

    @Test fun neverAfterARestartOrFromNothing() {
        assertNull(ClockSync.expected(m, up + 1000, 8)); assertNull(ClockSync.expected(m, up - 1, 7)); assertNull(ClockSync.expected(null, up, 7))
        assertNull(ClockSync.expected(m, up + 1000, -1)); assertNull(ClockSync.expected(m.copy(boot = -1), up + 1000, -1))
    }

    @Test fun neverFromAnOldMark() = assertNull(ClockSync.expected(m, up + 15L * 86_400_000, 7))
}

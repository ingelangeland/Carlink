package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Test

class WifiCountersTest {
    @Test fun saysWhatWasRemoved() {
        assertEquals("old data counters: removed 28 lines from 2 earlier Wi-Fi connections, 37 left",
            WifiCounters.report("CLEANED removed=28 numbers=2 kept=37 failed=0\n"))
        assertEquals("old data counters: removed 27 lines from 2 earlier Wi-Fi connections, 37 left, 1 could not be removed",
            WifiCounters.report("CLEANED removed=27 numbers=2 kept=37 failed=1\n"))
    }

    @Test fun saysSoWhenItDidNotRun() {
        assertEquals("old data counters: not cleaned (ERROR open x: Permission denied)", WifiCounters.report("ERROR open x: Permission denied\n"))
        assertEquals("old data counters: not cleaned (no answer)", WifiCounters.report(""))
    }
}

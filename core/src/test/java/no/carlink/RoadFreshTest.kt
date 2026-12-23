package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoadFreshTest {
    private val hour = 3_600_000L; private val day = 24 * hour
    private val now = 1_790_000_000_000L

    @Test fun whenToAsk() {
        assertEquals(RoadFresh.Do.NOTHING, RoadFresh.next(now, now - hour, now - hour))
        assertEquals(RoadFresh.Do.CHECK, RoadFresh.next(now, now - 7 * hour, now - 7 * hour))
        assertEquals(RoadFresh.Do.NOTHING, RoadFresh.next(now, now - 3 * day, now - hour))              // sjekket nylig
        assertEquals(RoadFresh.Do.CHECK, RoadFresh.next(now, now - 3 * day, now - 7 * hour))
        assertEquals(RoadFresh.Do.FETCH, RoadFresh.next(now, now - 8 * day, now - hour))                // for gammelt, uansett sjekk
        assertEquals(RoadFresh.Do.FETCH, RoadFresh.next(now, 0L, 0L))                                    // gammel utgave
    }

    @Test fun wrongClock() {
        assertEquals(RoadFresh.Do.FETCH, RoadFresh.next(now, now + 30 * day, now + 30 * day))            // hentet mens klokka gikk foran
        assertEquals(RoadFresh.Do.CHECK, RoadFresh.next(now, now - hour, now + 30 * day))
        assertEquals(RoadFresh.Do.NOTHING, RoadFresh.next(now, now + 2 * hour, now + 2 * hour))          // klokka noen timer bak ved start
    }

    @Test fun whatCountsAsChanged() {
        assertFalse(RoadFresh.changed(937, 937, 0))
        assertTrue(RoadFresh.changed(937, 937, 1))      // ny grense
        assertTrue(RoadFresh.changed(937, 936, 0))      // fjernet: står ikke blant de endrede
        assertFalse(RoadFresh.changed(-1, 937, 0))      // lagret av en eldre versjon uten antall
        assertTrue(RoadFresh.changed(-1, 937, 2))
    }

    @Test fun answers() {
        assertEquals(937, RoadFresh.count("{\"antall\":937,\"lengde\":430119.717}"))
        assertTrue(runCatching { RoadFresh.count("{\"detail\":\"feil\"}") }.isFailure)
        assertEquals("2026-12-22T11:00:00", RoadFresh.since(1_798_023_600_000L))                          // 23. des. 11:00 UTC minus et døgn
    }

    @Test fun fileHead() {
        assertEquals(now to 937, RoadFresh.parseHead("v2 ", RoadFresh.head("v2 ", now, 937)))
        assertEquals(now to -1, RoadFresh.parseHead("v2 ", "v2 $now"))                                    // lagret før 3.9.1
        assertEquals(0L to -1, RoadFresh.parseHead("v2 ", "$now"))                                        // v1: hentes på nytt
        assertEquals(0L to -1, RoadFresh.parseHead("v2 ", "v2 "))
    }

    @Test fun pageCountsEveryObject() {
        val json = javaClass.classLoader!!.getResource("nvdb-105-oslo.json")!!.readText()
        assertEquals(org.json.JSONObject(json).getJSONArray("objekter").length(), RoadParse.parsePage(json, RoadParse.TYPE_SPEED).count)
    }
}

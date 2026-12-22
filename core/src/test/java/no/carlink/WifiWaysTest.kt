package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiWaysTest {
    private val full = mapOf(WifiWay.CALM to listOf(18_000L, 18_000L), WifiWay.SEEN to listOf(13_000L, 14_000L))

    @Test fun oddTimesDoNotCount() { assertNull(WifiWays.add(full, WifiWay.SEEN, 300)); assertNull(WifiWays.add(full, WifiWay.SEEN, 90_000)) }

    @Test fun onlyTheLastFiveCount() {
        var r: Map<WifiWay, List<Long>> = emptyMap()
        for (i in 1..7) r = WifiWays.add(r, WifiWay.SEEN, i * 1000L)!!
        assertEquals(listOf(3000L, 4000L, 5000L, 6000L, 7000L), r[WifiWay.SEEN]); assertEquals(5000L, WifiWays.median(r[WifiWay.SEEN]!!))
    }

    @Test fun storageRoundTrip() { assertEquals(full, WifiWays.decode(WifiWays.encode(full))); assertTrue(WifiWays.decode("").isEmpty()) }

    /** Lagret av 3.5.1 og eldre: to av måtene finnes ikke lenger. */
    @Test fun readsWhatOlderVersionsStored() =
        assertEquals(full, WifiWays.decode("calm=18000,18000;seen=13000,14000;timed=15000,15300;atonce=16600"))

    /** Aldri be Android koble til før hotspoten pleier å være klar (~8 s): det stopper de raske søkene. */
    @Test fun theFastWayDoesNotAskTooEarly() = assertTrue(WifiWay.SEEN.firstAsk >= 15_000)
}

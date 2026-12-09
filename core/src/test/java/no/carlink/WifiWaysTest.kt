package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiWaysTest {
    private val full = mapOf(WifiWay.CALM to listOf(18_000L, 18_000L), WifiWay.SEEN to listOf(13_000L, 14_000L),
        WifiWay.TIMED to listOf(15_000L, 15_000L), WifiWay.ATONCE to listOf(16_000L, 20_000L))

    @Test fun everyWayIsTriedTwiceFirst() {
        var r: Map<WifiWay, List<Long>> = emptyMap()
        repeat(8) { i -> r = WifiWays.add(r, WifiWays.choose(r, i), 15_000)!! }
        assertTrue(WifiWay.entries.all { r[it]!!.size == 2 })
    }

    @Test fun thenTheFastestIsUsed() = assertEquals(WifiWay.SEEN, WifiWays.choose(full, 8))

    @Test fun everyEighthStartTriesAnother() {
        assertNotEquals(WifiWay.SEEN, WifiWays.choose(full, 15))
        assertNotEquals(WifiWays.choose(full, 15), WifiWays.choose(full, 23))
    }

    @Test fun oddTimesDoNotCount() { assertNull(WifiWays.add(full, WifiWay.SEEN, 300)); assertNull(WifiWays.add(full, WifiWay.SEEN, 90_000)) }

    @Test fun oneSlowStartDoesNotChangeTheChoice() =
        assertEquals(WifiWay.SEEN, WifiWays.choose(full + (WifiWay.SEEN to listOf(13_000L, 14_000L, 35_000L)), 9))

    @Test fun storageRoundTrip() { assertEquals(full, WifiWays.decode(WifiWays.encode(full))); assertTrue(WifiWays.decode("").isEmpty()) }

    @Test fun timedAskStaysWithinLimits() {
        assertEquals(11_500L, WifiWay.TIMED.firstAsk(null)); assertEquals(4000L, WifiWay.TIMED.firstAsk(3000)); assertEquals(16_000L, WifiWay.TIMED.firstAsk(30_000))
    }
}

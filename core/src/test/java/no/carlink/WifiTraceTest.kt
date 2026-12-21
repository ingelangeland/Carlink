package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WifiTraceTest {
    /** Loggen 20. desember 17:28: hotspoten avviste første forsøk. Det skal synes. */
    @Test fun aRefusedAttemptIsVisible() {
        val t = WifiTrace()
        t.begin(1_000)
        t.add(8_300, "searched: seen"); t.add(8_300, "asked"); t.add(8_500, "associating"); t.add(8_600, "associating")
        t.add(9_500, "disconnected"); t.add(9_900, "associating"); t.add(10_200, "joined")
        assertEquals("searched: seen 7.3 → asked 7.3 → associating 7.5 → disconnected 8.5 → associating 8.9 → joined 9.2", t.summary())
    }

    @Test fun startsOverAndStopsGrowing() {
        val t = WifiTrace(max = 2)
        t.begin(0); t.add(100, "a"); t.add(200, "b"); t.add(300, "c")
        assertEquals("a 0.1 → b 0.2", t.summary())
        t.begin(1_000); t.add(1_500, "x")
        assertEquals("x 0.5", t.summary())
    }

    @Test fun timeAfterTheHotspotNeedsNoSharedClock() {
        assertEquals("connected 3.2 s after the hotspot was on · the phone's hotspot came 8.1 s after the car's Bluetooth", WifiTrace.afterHotspot(3_200, 11_300))
        assertEquals("connected 3.2 s after the hotspot was on", WifiTrace.afterHotspot(3_200, -1))
        assertNull(WifiTrace.afterHotspot(-1, 11_300))          // eldre telefonapp, eller hotspoten sto på fra før
        assertNull(WifiTrace.afterHotspot(900_000, -1))
    }
}

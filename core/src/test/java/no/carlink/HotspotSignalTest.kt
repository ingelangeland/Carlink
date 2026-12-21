package no.carlink

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HotspotSignalTest {
    @Test fun neitherWordIsPartOfTheOther() {
        assertFalse(HotspotSignal.ON in HotspotSignal.OFF); assertFalse(HotspotSignal.OFF in HotspotSignal.ON)
    }

    @Test fun onlyTheSameSignalRightAfterIsSkipped() {
        assertTrue(HotspotSignal.repeated(on = true, last = true, sinceMs = 300))
        assertFalse(HotspotSignal.repeated(on = true, last = true, sinceMs = 60_000))   // neste tur
        assertFalse(HotspotSignal.repeated(on = false, last = true, sinceMs = 300))     // bilen ble borte igjen: alltid av
        assertFalse(HotspotSignal.repeated(on = true, last = null, sinceMs = 0))
    }
}

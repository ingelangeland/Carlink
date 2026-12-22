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

    @Test fun sendsAgainOnlyWhileTheHotspotIsMissing() {
        assertFalse(HotspotSignal.resend(hotspotOn = false, sends = 1, sinceSendMs = 1_000))   // vanlig start: 0,5–0,8 s
        assertTrue(HotspotSignal.resend(hotspotOn = false, sends = 1, sinceSendMs = 3_000))
        assertFalse(HotspotSignal.resend(hotspotOn = false, sends = 2, sinceSendMs = 4_000))
        assertTrue(HotspotSignal.resend(hotspotOn = false, sends = 2, sinceSendMs = 5_000))
        assertFalse(HotspotSignal.resend(hotspotOn = true, sends = 1, sinceSendMs = 60_000))
        assertFalse(HotspotSignal.resend(hotspotOn = false, sends = HotspotSignal.MAX_SENDS, sinceSendMs = 60_000))   // aldri i det uendelige
    }

    /** «Av» må sendes før tjenesten stopper, ellers blir hotspoten stående på. */
    @Test fun offIsSentBeforeTheServiceStops() {
        assertTrue(HotspotSignal.OFF_DELAY_MS + 10_000 < LinkService.STOP_DELAY_MS)
    }
}

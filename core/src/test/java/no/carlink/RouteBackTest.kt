package no.carlink

import no.carlink.RouteBack.Do
import no.carlink.RouteBack.Mark
import no.carlink.RouteBack.Now
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Ruten tilbake etter bil av og på (PLAN 2.66), med tidene fra bilen 27. og 28. desember 2026. */
class RouteBackTest {
    private fun at(h: Int, m: Int, s: Int) = 400_000_000L + ((h * 60 + m) * 60 + s) * 1000L
    private val boot = 7
    private fun now(on: Long, after: Long, user: Long = 0, played: Long = 5_000, boot: Int = 7, intro: Boolean = false, front: Boolean = true, rev: Boolean = false, call: Boolean = false, nav: Boolean = false, map: Boolean = false) =
        Now(on + after, boot, on, user, played, intro, front, rev, call, nav, map)
    private fun why(d: Do) = (d as Do.Drop).why

    /** 27. desember: navigerer fra 15:37:39, bilen av 15:42:53, på 15:44:55, musikken fra 15:45:06. */
    @Test fun wholeRun() {
        val off = at(15, 42, 53); val on = at(15, 44, 55)
        val m = RouteBack.carOff(null, off = false, navigating = true, now = off, boot = boot)
        assertEquals(Mark(off, boot), m)
        // Skjermspareren meldes flere ganger, og varselet fra Maps blir borte ved oppvåkningen: merket står
        assertEquals(m, RouteBack.carOff(m, off = true, navigating = true, now = off + 5_000, boot = boot))
        assertEquals(m, RouteBack.carOff(m, off = true, navigating = false, now = on, boot = boot))
        // CarLink stoppes og starter på nytt: merket leses tilbake
        val r = RouteBack.read(m!!.write())!!; assertEquals(m, r)
        assertSame(Do.Wait, RouteBack.step(r, now(on, 1_000, played = -1, intro = true)))
        assertSame(Do.Wait, RouteBack.step(r, now(on, 10_000, played = -1)))
        assertSame(Do.Wait, RouteBack.step(r, now(on, 12_000, played = 1_000)))
        assertSame(Do.Open, RouteBack.step(r, now(on, 14_000, played = 3_000)))
    }
    /** 28. desember 11:04:37–11:04:53, kartet var lukket og Maps navigerte bak: også da. */
    @Test fun shortStopWithTheMapClosed() =
        assertSame(Do.Open, RouteBack.step(RouteBack.carOff(null, false, true, at(11, 4, 37), boot)!!, now(at(11, 4, 53), 14_000)))

    /** 27. desember 23:48: ruten var bare vist. Eller avsluttet med X før bilen ble slått av. */
    @Test fun notNavigating() = assertNull(RouteBack.carOff(null, false, false, at(23, 48, 0), boot))
    /** Av igjen før det var avgjort: den første tiden gjelder. */
    @Test fun offAgainBeforeItWasDecided() { val m = Mark(at(15, 0, 0), boot); assertEquals(m, RouteBack.carOff(m, false, false, at(15, 5, 0), boot)) }

    private val off = at(12, 0, 0); private val m = Mark(off, boot)
    @Test fun tooLong() {
        assertSame(Do.Open, RouteBack.step(m, now(off + 7_200_000, 14_000)))
        assertEquals("the car was off for more than 2 hours", why(RouteBack.step(m, now(off + 7_200_001, 14_000))))
    }
    @Test fun screenRestarted() {
        for (n in listOf(now(off + 60_000, 14_000, boot = 8), now(20_000, 14_000, boot = 8), now(20_000, 14_000), now(off + 60_000, 14_000, boot = -1))) assertEquals("the screen has been restarted", why(RouteBack.step(m, n)))
        assertEquals("the screen has been restarted", why(RouteBack.step(Mark(off, -1), now(off + 60_000, 14_000, boot = -1))))
    }
    private val on = off + 120_000
    @Test fun ownerIsUsingTheScreen() {
        assertEquals("the screen is in use", why(RouteBack.step(m, now(on, 5_000, user = on + 4_000, played = -1))))
        assertSame(Do.Open, RouteBack.step(m, now(on, 14_000, user = off - 1_000)))      // trykk fra før teller ikke
    }
    @Test fun waitsForTheRest() {
        for (n in listOf(now(on, 14_000, intro = true), now(on, 14_000, front = false), now(on, 14_000, rev = true), now(on, 14_000, call = true))) assertSame(Do.Wait, RouteBack.step(m, n))
        assertEquals("not everything was ready within 60 s", why(RouteBack.step(m, now(on, 60_001, rev = true))))
    }
    @Test fun pausedMusicHoldsItOnlyForAWhile() {
        assertSame(Do.Wait, RouteBack.step(m, now(on, 19_999, played = -1))); assertSame(Do.Open, RouteBack.step(m, now(on, 20_000, played = -1)))
    }
    /** Varselet fra før bilen ble slått av kan stå litt til: det avgjør ingenting før alt annet er klart. */
    @Test fun alreadyNavigating() {
        assertSame(Do.Wait, RouteBack.step(m, now(on, 1_000, played = -1, nav = true)))
        assertEquals("Google Maps already navigates", why(RouteBack.step(m, now(on, 14_000, nav = true))))
        assertEquals("the map page is already open", why(RouteBack.step(m, now(on, 14_000, map = true))))
    }
    @Test fun brokenMark() { for (s in listOf(null, "", "x 7", "5", "5 x", "1 2 3")) assertNull(RouteBack.read(s)) }
}

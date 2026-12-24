package no.carlink

import no.carlink.HomeAtStart.Seen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** PLAN 2.23: hjemmeskjermen når bilskjermens innstillinger lå åpne ved bilstart. Tider i ms. */
class HomeAtStartTest {
    private val set = HomeAtStart.SETTINGS
    private val ui = "com.android.systemui"
    private val home = "no.carlink.launcher"

    private fun HomeAtStart.why(front: String? = set, lit: Boolean = true, parked: Boolean = false, call: Boolean = false, picture: Boolean = false,
        asked: Boolean = false, allowed: Boolean = true, usedAt: Long = 0L) = leave(front, lit, parked, call, picture, asked, allowed, usedAt)

    private fun started(at: Long = 100_000) = HomeAtStart().apply { carOff(); assertEquals(Seen.SETTINGS, seen(set, true, at)) }

    /**
     * 23. desember 2026. Skjermens klokke hoppet tilbake da den våknet: 19:45:02–19:45:17 i loggen er egentlig 19:48:04–19:48:19.
     * Skjermspareren kom 19:44:52 («bilen er av» lagres), skjermen ble tent 19:48:01,7, CarLink startet i ny prosess 19:45:08,0,
     * leste hva som lå foran 19:45:11,518, og fikk meldinger fra bilen fra 19:45:11,261. Eieren trykket Hjem først 19:48:26,8.
     */
    @Test fun carStart23December() {
        val h = HomeAtStart()
        h.carOff()                                              // merket «bilen er av» sto lagret da den nye prosessen startet
        assertEquals(Seen.SETTINGS, h.seen(set, true, 11_518))
        assertTrue(h.signal(12_143))                            // «doors: all closed», neste melding fra bilen
        assertNull(h.why())
        assertFalse(h.signal(12_493))                           // meldingen etter gjør ingenting
        assertEquals(Seen.NOTHING, h.seen(set, true, 27_000))
    }

    @Test fun carLinkLivedAllTheTime() {
        val h = HomeAtStart()
        h.carOff()
        assertEquals(Seen.NOTHING, h.seen(set, false, 10_000))  // skjermspareren stoppes mens skjermen er mørk: innstillingene ligger under
        assertEquals(Seen.LOOK_AGAIN, h.seen(ui, true, 60_000))
        assertEquals(Seen.SETTINGS, h.seen(set, true, 62_200))
        assertEquals(60_000, h.startAt)
        assertTrue(h.signal(62_500))
        assertNull(h.why())
    }

    /** Den vanligste omstarten: CarLink startes mens skjermen er mørk (22. desember 22:36 og 22:38), bilen slås på lenge etter. */
    @Test fun startedInTheDark() {
        val h = HomeAtStart()
        h.carOff()
        assertEquals(Seen.NOTHING, h.seen(ui, false, 1_200))
        assertFalse(h.signal(2_000))
        assertEquals(Seen.SETTINGS, h.seen(set, true, 9_000_000))
        assertTrue(h.signal(9_001_000))
    }

    @Test fun nothingWhenTheCarWasNeverOff() {
        val h = HomeAtStart()                                   // CarLink oppdatert eller startet på nytt mens du kjører
        assertEquals(Seen.NOTHING, h.seen(set, true, 1_200))
        assertFalse(h.waiting); assertFalse(h.signal(2_000))
    }

    @Test fun openedByTheOwnerLater() {
        val a = HomeAtStart()
        a.carOff()
        assertEquals(Seen.OTHER, a.seen(home, true, 60_000))    // CarLink lå foran
        assertEquals(Seen.NOTHING, a.seen(set, true, 62_000))
        assertFalse(a.waiting)
        val b = HomeAtStart()
        b.carOff()
        assertEquals(Seen.LOOK_AGAIN, b.seen(ui, true, 60_000))    // bare statuslinja meldte seg ved starten
        assertEquals(Seen.NOTHING, b.seen(set, true, 60_000 + HomeAtStart.FRONT_MS + 1))
        assertFalse(b.waiting)
    }

    @Test fun screenLitWithoutTheCar() {
        val h = started(100_000)                                // som natt til 12. desember 03:43: ingen melding fra bilen
        assertTrue(h.waiting)
        assertFalse(h.signal(100_000 + HomeAtStart.SIGNAL_MS + 1))
        assertFalse(h.signal(100_000 + HomeAtStart.SIGNAL_MS + 2))
        val g = started(); g.carOff()                           // av igjen før bilen meldte seg
        assertFalse(g.signal(101_000))
    }

    @Test fun litForAMomentThenDark() {
        val h = HomeAtStart()
        h.carOff()
        h.seen(ui, true, 10_000); h.seen(ui, false, 12_000)     // tent og mørk igjen: neste gang telles på nytt
        assertEquals(Seen.SETTINGS, h.seen(set, true, 500_000))
    }

    /** Pekerens eget lag melder seg først når skjermen våkner, før Android vet hvilken app som ligger under. */
    @Test fun ownLayerFirst() {
        val h = HomeAtStart()
        h.carOff()
        assertEquals(Seen.NOTHING, h.seen(null, false, 50_000))
        assertEquals(Seen.LOOK_AGAIN, h.seen(null, true, 60_000))
        assertEquals(Seen.NOTHING, h.seen(null, true, 60_100))  // bare ett ekstra blikk
        assertEquals(Seen.SETTINGS, h.seen(set, true, 60_000 + HomeAtStart.LOOK_MS))
        assertTrue(HomeAtStart.LOOK_MS < HomeAtStart.FRONT_MS)
    }

    /** Hull 1: eget lag → ukjent → innstillingene funnet uten egen hendelse. Avgjørelsen gjelder det som ligger foran nå, ikke det siste som meldte seg. */
    @Test fun ownLayerThenSettingsWithoutTheirOwnEvent() {
        val h = HomeAtStart()
        h.carOff()
        assertEquals(Seen.LOOK_AGAIN, h.seen(HomeAtStart.under(home, true, null), true, 60_000))
        assertEquals(Seen.SETTINGS, h.seen(set, true, 64_000))
        assertTrue(h.signal(64_300))
        assertNull(h.why(front = set))
        assertNotNull(h.why(front = null))                      // ukjent: CarLink tar ikke over
    }

    /** Hull 2: eget lag melder seg mens innstillingene er kjent, og ingenting mer kommer. */
    @Test fun ownLayerWhileTheSettingsAreKnown() {
        val h = HomeAtStart()
        h.carOff()
        assertEquals(Seen.SETTINGS, h.seen(HomeAtStart.under(home, true, set), true, 60_000))
        assertTrue(h.signal(60_300))
        val c = HomeAtStart()                                   // CarLink selv ligger foran
        c.carOff()
        assertEquals(Seen.OTHER, c.seen(HomeAtStart.under(home, false, null), true, 60_000))
    }

    /** Skjermspareren kan ligge under pekeren når skjermen tennes: den er ikke appen som lå der. */
    @Test fun screenSaverUnderTheOwnLayer() {
        val h = HomeAtStart()
        h.carOff()
        assertEquals(Seen.LOOK_AGAIN, h.seen(HomeAtStart.under(home, true, "com.spd.screen.saver"), true, 60_000))
        assertEquals(Seen.SETTINGS, h.seen(set, true, 62_000))
    }

    @Test fun oncePerCarStart() {
        val h = started(100_000)
        assertTrue(h.signal(100_400)); assertFalse(h.signal(100_800))
        assertEquals(Seen.NOTHING, h.seen(set, true, 103_000))
        h.carOff()                                              // neste bilstart: ett nytt forsøk
        assertEquals(Seen.SETTINGS, h.seen(set, true, 900_000))
        assertTrue(h.signal(900_500))
    }

    @Test fun onlyTheScreensSettings() {
        for (p in listOf("com.spd.xhsntg", "com.spd.bt", "com.spd.radio", "com.android.settings", "com.google.android.apps.maps")) {
            val h = HomeAtStart(); h.carOff()
            assertEquals(p, Seen.OTHER, h.seen(p, true, 5_000)); assertFalse(p, h.waiting)
        }
    }

    @Test fun leftAlone() {
        val h = started(100_000)
        assertNull(h.why())
        assertEquals("the car is off", h.why(parked = true))
        assertEquals("the car is off", h.why(lit = false))
        assertEquals("a call is going on", h.why(call = true))
        assertEquals("the car's start picture is showing", h.why(picture = true))
        assertEquals("the car's own system was asked for", h.why(asked = true))
        assertEquals("turned off in the settings", h.why(allowed = false))
        assertEquals("$home is in front now", h.why(front = home))
        assertEquals("not known which app is in front", h.why(front = null))
    }

    @Test fun ownerTouchedSomething() {
        val h = started(100_000)
        assertNotNull(h.why(usedAt = 100_900))
        assertNotNull(h.why(usedAt = 98_000))                   // trykket like før vinduet meldte seg
        assertNull(h.why(usedAt = 60_000))                      // forrige tur
        val boot = started(1_500)                               // like etter omstart av skjermen er 0 «aldri», ikke «nettopp»
        assertNull(boot.why(usedAt = 0L))
    }
}

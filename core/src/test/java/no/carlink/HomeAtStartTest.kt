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

    /** Skjermen tennes med innstillingene foran, uten vindushendelse: SCREEN_ON leser dem selv, og vekker CarLink av hvilen. */
    @Test fun screenOnWithoutAWindowEvent() {
        val h = HomeAtStart()
        h.carOff(); h.dark()                                    // skjermspareren, så mørk skjerm
        assertTrue(HomeAtStart.known(set))
        assertEquals(Seen.SETTINGS, h.seen(set, true, 60_000))
        assertNotNull(h.why(parked = true))                     // uten vekkingen får den ikke komme fram
        assertTrue(h.signal(61_500)); assertNull(h.why(parked = false))
    }

    @Test fun screenOnUnknownFirstThenTheSettings() {
        for (first in listOf(null, ui, "com.spd.screen.saver")) {
            val h = HomeAtStart()
            h.carOff(); h.dark()
            assertFalse("$first", HomeAtStart.known(first))     // vekker ikke CarLink
            assertEquals("$first", Seen.LOOK_AGAIN, h.seen(first, true, 60_000))
            assertEquals("$first", Seen.SETTINGS, h.seen(set, true, 60_000 + HomeAtStart.LOOK_MS))
        }
    }

    /** Natt til 12. desember 03:43: tent uten at bilen er på. Ingenting skjer, og den ekte bilstarten etterpå gjelder fortsatt. */
    @Test fun litWithoutTheCarThenTheRealStart() {
        val h = HomeAtStart()
        h.carOff(); h.dark()
        assertEquals(Seen.SETTINGS, h.seen(set, true, 100_000))
        h.dark()                                                // mørk igjen, ingen melding fra bilen
        assertFalse(h.waiting); assertFalse(h.signal(105_000))
        assertEquals(Seen.NOTHING, h.seen(set, false, 105_100))
        assertEquals(Seen.SETTINGS, h.seen(set, true, 140_000))
        assertEquals(140_000, h.startAt)
        assertTrue(h.signal(140_400))
    }

    /** Skjermen slukkes og tennes mens bilen er på («Screen off», skjermens egen tidsgrense): ingen bilstart. */
    @Test fun screenOffWhileDriving() {
        val a = HomeAtStart()
        a.dark()
        assertFalse(a.carWasOff); assertEquals(Seen.NOTHING, a.seen(set, true, 50_000)); assertFalse(a.signal(50_100))
        val b = started(100_000)                                // etter en vanlig bilstart
        assertTrue(b.signal(100_300)); b.dark()
        assertFalse(b.carWasOff); assertEquals(Seen.NOTHING, b.seen(set, true, 900_000))
    }

    @Test fun darkResetsTheTimeSinceLit() {
        val h = HomeAtStart()
        h.carOff()
        assertEquals(Seen.LOOK_AGAIN, h.seen(ui, true, 10_000)); h.dark()
        assertEquals(Seen.SETTINGS, h.seen(set, true, 500_000)) // regnes fra den siste gangen den ble tent
        assertEquals(500_000, h.startAt)
    }

    @Test fun oncePerCarStart() {
        val h = started(100_000)
        assertTrue(h.signal(100_400)); assertFalse(h.signal(100_800))
        assertEquals(Seen.NOTHING, h.seen(set, true, 103_000))
        h.carOff()                                              // neste bilstart: ett nytt forsøk
        assertEquals(Seen.SETTINGS, h.seen(set, true, 900_000))
        assertTrue(h.signal(900_500))
    }

    // ---- Google Maps og andre apper foran ved bilstart (PLAN 2.26 d)
    private val maps = "com.google.android.apps.maps"
    private val homes = setOf("com.spd.home", "com.android.launcher3")
    private fun HomeAtStart.sees(p: String?, at: Long, lit: Boolean = true) = seen(p, lit, at, HomeAtStart.ordinary(p, home, homes))

    /** 22. desember 2026: skjermspareren gikk 12:46:08,636, CarLink kom, og skjermens egen SpdService startet Maps 12:46:08,766. */
    @Test fun mapsStartedByTheScreen22December() {
        val h = HomeAtStart(); h.carOff()
        assertEquals(Seen.OTHER, h.sees(home, 8_636)); assertTrue(h.watching)
        assertEquals(Seen.APP, h.sees(maps, 9_300)); assertEquals(maps, h.over)
        assertTrue(h.signal(9_900)); assertNull(h.why(front = maps))
        assertEquals("bare én gang", Seen.NOTHING, h.sees(maps, 10_500)); assertFalse(h.signal(10_600))
    }

    /** 27. desember 2026: CarLink startet på nytt 15:44:55,6, Maps lå foran, og første blikk 15:44:59,990 ga ikke noe svar. */
    @Test fun processRestart27December() {
        val h = HomeAtStart(); h.carOff()                       // merket som ble lagret da bilen ble slått av 15:42:53
        assertEquals(Seen.LOOK_AGAIN, h.sees(null, 4_400))
        assertEquals(Seen.APP, h.sees(maps, 4_400 + HomeAtStart.LOOK_MS))
        assertTrue(h.signal(8_900)); assertNull(h.why(front = maps))
    }

    @Test fun mapsWhileDrivingIsLeftAlone() {
        val h = HomeAtStart()                                   // omstart under kjøring eller etter en oppdatering: bilen var aldri av
        assertEquals(Seen.NOTHING, h.sees(null, 1_200)); assertEquals(Seen.NOTHING, h.sees(maps, 1_300)); assertFalse(h.waiting)
        val g = HomeAtStart(); g.carOff(); g.sees(home, 5_000)  // eieren åpner Maps selv etter starten
        assertEquals(Seen.NOTHING, g.sees(maps, 5_000 + HomeAtStart.FRONT_MS + 1)); assertFalse(g.watching)
    }

    @Test fun onlyMapsMayComeAfterCarLink() {
        val h = HomeAtStart(); h.carOff(); h.sees(home, 5_000)
        assertEquals("YouTube Music for å få i gang musikken", Seen.NOTHING, h.sees("com.google.android.apps.youtube.music", 6_000)); assertFalse(h.waiting)
    }

    @Test fun appsLeftAlone() {
        fun h() = HomeAtStart().apply { carOff(); assertEquals(Seen.APP, sees(maps, 50_000)) }
        assertNull(h().why(front = maps))
        assertNotNull(h().why(front = maps, call = true)); assertNotNull(h().why(front = maps, picture = true)); assertNotNull(h().why(front = maps, asked = true))
        assertNotNull(h().why(front = maps, usedAt = 50_500)); assertNotNull(h().why(front = maps, allowed = false)); assertNotNull(h().why(front = "com.spd.xhsntg"))
        val m = "com.google.android.apps.youtube.music"
        val y = HomeAtStart().apply { carOff(); assertEquals(Seen.APP, sees(m, 50_000)) }
        assertNull(y.why(front = m)); assertNotNull(y.leave(m, true, false, false, false, false, true, 0L, music = m))
    }

    /** CarLink har åpnet YouTube Music for å få i gang musikken, og skjermens SpdService legger Maps oppå. */
    @Test fun mapsOverThePlayerCarLinkOpened() {
        val m = "com.google.android.apps.youtube.music"
        fun HomeAtStart.over(front: String) = leave(front, true, false, false, false, false, true, 0L, music = m)
        val a = HomeAtStart().apply { carOff(); sees(home, 5_000); assertEquals(Seen.NOTHING, sees(m, 8_600)); assertEquals(Seen.APP, sees(maps, 9_000)) }
        assertTrue(a.signal(9_200)); assertNull("Maps foran: CarLink fram", a.over(maps))
        val b = HomeAtStart().apply { carOff(); assertEquals(Seen.APP, sees(m, 5_000)) }     // spilleren var det første som ble sett
        assertNotNull("spilleren foran: i fred", b.over(m))
        assertEquals(Seen.APP, b.sees(maps, 6_000)); assertTrue(b.signal(6_200)); assertNull(b.over(maps)); assertFalse(b.watching)
    }

    @Test fun whatIsAnOrdinaryApp() {
        for (p in listOf(maps, "com.google.android.apps.youtube.music", "com.android.chrome", "com.android.settings")) assertTrue(p, HomeAtStart.ordinary(p, home, homes))
        for (p in listOf(home, "com.spd.xhsntg", "com.spd.bt", "com.spd.home", "com.android.launcher3", ui, "com.google.android.inputmethod.latin", null)) assertFalse("$p", HomeAtStart.ordinary(p, home, homes))
    }

    @Test fun onlyTheScreensSettings() {
        for (p in listOf("com.spd.xhsntg", "com.spd.bt", "com.spd.radio", home)) {
            val h = HomeAtStart(); h.carOff()
            assertEquals(p, Seen.OTHER, h.sees(p, 5_000)); assertFalse(p, h.waiting)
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

    // ---- bilskjermens egen start av Google Maps (27. desember 2026 17:19:00.219)
    private fun MapsAtStart.screen(now: Long) = stops(maps, plain = true, named = true, byUser = false, now = now)

    @Test fun theScreensOwnMapsIsStoppedAtTheStart() {
        val m = MapsAtStart()
        assertFalse("under kjøring", m.screen(1_000))
        m.pending(true, 2_000)
        assertTrue(m.screen(9_000_000))
        m.pending(false, 9_000_100)                             // starten er avgjort: skjermen kan starte Maps like etter CarLink
        assertTrue(m.screen(9_000_100 + MapsAtStart.AFTER_MS - 1))
        assertFalse(m.screen(9_000_100 + MapsAtStart.AFTER_MS))
    }
    @Test fun nothingElseIsStoppedAtTheStart() {
        val m = MapsAtStart().apply { pending(true, 0) }
        assertFalse("hjelperen for kartfeltet", m.stops(maps, true, named = false, byUser = false, now = 1))
        assertFalse("CarLink selv", m.stops(maps, true, named = true, byUser = true, now = 1))
        assertFalse("sted eller rute", m.stops(maps, false, named = true, byUser = false, now = 1))
        for (a in listOf("com.spd.xhsntg", "com.google.android.apps.youtube.music", home, null)) assertFalse("$a", m.stops(a, true, true, false, 1))
    }
    @Test fun aGuardThatStartsWhileDrivingStopsNothing() {
        val m = MapsAtStart(); m.pending(false, 500)
        assertFalse(m.screen(501))
    }

    // ---- 27. desember 2026 18:18: Maps startet 50 ms etter CarLinks prosess, og Android visste ikke hva som lå foran
    private fun HomeAtStart.at(front: String?, last: String?, waited: Long, call: Boolean = false, usedAt: Long = 0, lit: Boolean = true) =
        decide(front, last, waited) { why(it, lit = lit, call = call, usedAt = usedAt) }

    @Test fun carStart27DecemberUnknownThenMaps() {
        val h = HomeAtStart().apply { carOff() }
        assertEquals(Seen.LOOK_AGAIN, h.seen(null, true, 13_379))
        assertEquals(Seen.APP, h.seen(maps, true, 14_460, ordinary = true))
        assertTrue(h.signal(14_466))
        assertEquals("ukjent er ikke et nei", HomeAtStart.What.WAIT, h.at(null, maps, 0).what)
        assertEquals(HomeAtStart.What.SHOW, h.at(maps, maps, 300).what)
        assertEquals("Android vet det fortsatt ikke: det siste vinduet gjelder", HomeAtStart.What.SHOW, h.at(null, maps, HomeAtStart.LAST_MS).what)
    }
    @Test fun unknownWaitsButTheOtherReasonsHold() {
        val h = HomeAtStart().apply { carOff(); seen(maps, true, 100_000, ordinary = true); signal(100_100) }
        assertEquals("a call is going on", h.at(null, maps, 0, call = true).why)
        assertEquals("the joystick or a button was used", h.at(null, maps, 0, usedAt = 100_050).why)
        assertEquals("the car is off", h.at(null, maps, 0, lit = false).why)
        assertEquals("com.spd.xhsntg is in front now", h.at("com.spd.xhsntg", maps, 0).why)
        assertEquals("en annen app meldte seg sist", HomeAtStart.What.LEAVE, h.at(null, "com.spd.xhsntg", 1_500).what)
        assertEquals("skjermspareren er på vei bort", HomeAtStart.What.WAIT, h.at("com.spd.screen.saver", maps, 5_000).what)
        assertEquals(HomeAtStart.What.WAIT, h.at(null, ui, 9_999).what)
        assertEquals("not known which app is in front", h.at(null, ui, HomeAtStart.UNKNOWN_MS).why)
    }
    @Test fun carLinkAsksForTheScreenItselfOnlyAtACarStart() {
        assertTrue(HomeAtStart.showAtProcessStart(pending = true, lit = true, asked = true, allowed = true))
        assertFalse("startet på nytt under kjøring", HomeAtStart.showAtProcessStart(false, true, true, true))
        assertFalse("bilen er av, skjermen mørk", HomeAtStart.showAtProcessStart(true, false, true, true))
        assertFalse("startet av lytteren", HomeAtStart.showAtProcessStart(true, true, false, true))
        assertFalse("slått av i innstillingene", HomeAtStart.showAtProcessStart(true, true, true, false))
    }
}

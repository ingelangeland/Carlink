package no.carlink

import no.carlink.MapLife.Do
import org.junit.Assert.*
import org.junit.Test

class MapPageRulesTest {
    /** Siden går helt ut til skjermkanten, stripen er 16, og innholdet i musikken begynner der det alltid har gjort. */
    @Test fun thePageFillsTheScreen() {
        assertEquals(1920, MusicView.MAP.map); assertEquals(0, PageShape.card(MusicView.MUSIC)); assertEquals(720, PageShape.TALL)
        for (v in listOf(MusicView.BIG_MAP, MusicView.EQUAL)) assertEquals(16, PageShape.card(v) - v.map)
        assertEquals(listOf(1272, 968, 16), listOf(MusicView.BIG_MAP, MusicView.EQUAL, MusicView.MUSIC).map(PageShape::inside))
    }
    private val me = "no.carlink.launcher"

    // ---- visningene
    @Test fun oneStepPerPress() {
        assertEquals(listOf(MusicView.BIG_MAP, MusicView.EQUAL, MusicView.MUSIC, MusicView.MUSIC), generateSequence(MusicView.MAP.moreMusic()) { it.moreMusic() }.take(4).toList())
        assertEquals(listOf(MusicView.EQUAL, MusicView.BIG_MAP, MusicView.MAP, MusicView.MAP), generateSequence(MusicView.MUSIC.moreMap()) { it.moreMap() }.take(4).toList())
    }
    @Test fun choiceIsKept() {
        for (v in MusicView.entries) assertEquals(v, MusicView.read(v.name))
        assertEquals(MusicView.BIG_MAP, MusicView.read(null)); assertEquals(MusicView.BIG_MAP, MusicView.read("noe fra en annen versjon"))
    }
    @Test fun musicAsBeforeWithoutAMap() {
        for (v in MusicView.entries) { assertEquals(MusicView.MUSIC, MusicView.shown(v, false)); assertEquals(v, MusicView.shown(v, true)) }
    }

    // ---- etter R (27. desember 15:41:38: vanlig Maps kom i stedet for siden)
    @Test fun mapsInTheFieldIsCarLink() {
        assertEquals(me, MapField.front(MapField.MAPS, true, me))
        assertEquals(MapField.MAPS, MapField.front(MapField.MAPS, false, me))     // vanlig Maps: som før
        for (p in listOf("com.spd.xhsntg", "com.spd.screen.saver", me, null)) assertEquals(p, MapField.front(p, true, me))
    }

    // ---- taster fra bilen
    @Test fun carlinkHoldsTheKeysWhileTheMapShows() {
        assertTrue(MapField.holdsKeys(inField = true, own = false, sinceBack = 1_000_000))
        assertFalse("kartet vises ikke", MapField.holdsKeys(false, false, 1_000_000))
        assertFalse("CarLink skriver i et tekstfelt", MapField.holdsKeys(true, true, 1_000_000))
        assertFalse("Tilbake er på vei til Maps", MapField.holdsKeys(true, false, 0))
        assertFalse(MapField.holdsKeys(true, false, MapField.BACK_MS - 1))
        assertTrue(MapField.holdsKeys(true, false, MapField.BACK_MS))
    }

    // ---- bilstart (eier, 27. desember)
    @Test fun theSameMapViewAtStartOtherwiseHome() {
        for (v in listOf(MusicView.MAP, MusicView.BIG_MAP, MusicView.EQUAL)) assertEquals(v, AtStart.read(AtStart.write(AtStart.shown(me, v, me))))
        assertNull("bare musikk", AtStart.shown(me, MusicView.MUSIC, me)); assertNull("hjemmeskjermen", AtStart.shown(me, null, me))
        assertEquals("vanlig Maps", MusicView.MAP, AtStart.shown(MapField.MAPS, null, me))
        assertNull(AtStart.shown("com.google.android.apps.youtube.music", MusicView.MAP, me))
        assertNull(AtStart.read(null)); assertNull(AtStart.read(AtStart.HOME)); assertNull(AtStart.read("MUSIC")); assertNull(AtStart.read("noe annet"))
    }
    @Test fun whatIsRemembered() {
        assertTrue(AtStart.remember(me, pending = false, reversing = false))
        assertFalse("bilen er av, eller starten er ikke avgjort", AtStart.remember(MapField.MAPS, pending = true, reversing = false))
        assertFalse("kameraet", AtStart.remember("com.spd.xhsntg", pending = false, reversing = true))
        for (p in listOf("com.spd.screen.saver", "com.android.systemui", null)) assertFalse("$p", AtStart.remember(p, pending = false, reversing = false))
    }

    // ---- sted fra telefonen
    @Test fun placeWhileTheCarIsOffWaitsForTheStart() {
        val p = PhonePlace<String>()
        assertNull("bil av: ingen åpning", p.came("første", off = true, now = 1_000)); assertNull(p.came("siste", off = true, now = 2_000))
        assertNull("starten er ikke avgjort", p.due(off = true, now = 60_000))
        assertEquals("bil på: det siste", "siste", p.due(off = false, now = 61_000)); assertNull("bare én gang", p.due(off = false, now = 61_001))
    }
    @Test fun placeWithTheCarOnOpensAtOnce() {
        val p = PhonePlace<String>()
        p.came("gammelt", off = true, now = 0)
        assertEquals("nytt", p.came("nytt", off = false, now = 100)); assertNull(p.due(off = false, now = 200))
        p.came("for gammelt", off = true, now = 1_000); assertNull(p.due(off = false, now = 1_001 + PhonePlace.MAX_MS)); assertNull(p.due(off = false, now = 1_002))
    }

    // ---- innganger til Google Maps
    @Test fun ourMapAndNeverTheNormalOne() {
        assertTrue(MapDoor.page(true, null))
        assertFalse("skjermen kan det ikke", MapDoor.page(false, null))
        assertFalse("kom nettopp ikke i gang", MapDoor.page(true, 5_000)); assertTrue(MapDoor.page(true, MapDoor.RETRY_MS))
    }
    @Test fun placeFromThePhoneKeepsTheView() {
        for (v in listOf(MusicView.MAP, MusicView.BIG_MAP, MusicView.EQUAL)) assertEquals(v, MapDoor.view(v, true))
        assertEquals("bare musikk", MusicView.MAP, MapDoor.view(MusicView.MUSIC, true)); assertEquals("hjemmeskjermen", MusicView.MAP, MapDoor.view(null, true))
        assertEquals("Maps-knappen", MusicView.MAP, MapDoor.view(MusicView.EQUAL, false))
    }
    @Test fun neverWithoutAMap() {
        assertTrue(MapDoor.normalInstead(asked = true, showing = true, current = true))
        assertFalse("musikken fra coveret, eller bilstarten", MapDoor.normalInstead(asked = false, showing = true, current = true))
        assertFalse("bak kameraet", MapDoor.normalInstead(asked = true, showing = false, current = true))
        assertFalse("en side som er lukket (27. desember 18:22:49)", MapDoor.normalInstead(asked = true, showing = true, current = false))
    }
    @Test fun aClosedPageNeverGivesUpLater() {
        val l = MapLife(); l.page(true, 0); assertEquals(MapLife.Do.OPEN, l.visible(true, 0))
        assertEquals(MapLife.Do.CLOSE, l.page(false, 60)); assertEquals("en gang til gjør ingenting", MapLife.Do.NOTHING, l.page(false, 61))
        assertFalse(l.giveUp(false, MapLife.START_MS + 100))
    }

    // ---- svart stripe til høyre etter en smal visning (27. desember 23:35)
    @Test fun theMapScreenIsCreatedLargeEnoughForEveryView() {
        for (w in listOf(952, 1256, 1920)) {
            val (cw, ch) = MapField.createdSize(w, 720, 1920, 720)
            assertEquals(1920 to 720, cw to ch); assertTrue("lagene kuttes ved ${maxOf(cw, ch) * 2}", maxOf(cw, ch) * 2 >= 1920)
        }
        assertEquals("skjermens mål er ukjent", 952 to 720, MapField.createdSize(952, 720, 0, 0))
    }

    // ---- to kopier av siden (27. desember 17:07:03)
    @Test fun onlyTheNewestFieldControlsTheHelper() {
        val o = FieldOwner<String>()
        assertNull(o.claim("gammel")); assertTrue(o.may("gammel"))
        assertEquals("gammel", o.claim("ny")); assertFalse(o.may("gammel")); assertTrue(o.may("ny"))
        o.release("gammel"); assertTrue("den gamle fjerner ikke den nye", o.may("ny")); assertNull(o.claim("ny"))
        o.release("ny"); assertNull(o.now)
    }

    // ---- hjelperen
    private fun open(l: MapLife = MapLife()) = l.apply { assertEquals(Do.NOTHING, visible(true, 0)); assertEquals(Do.OPEN, page(true, 10)) }

    @Test fun startsOnceAndOnlyWhenShown() {
        val l = MapLife()
        assertEquals(Do.NOTHING, l.page(true, 0)); assertEquals(Do.OPEN, l.visible(true, 5)); assertEquals(Do.NOTHING, l.page(true, 6))
        assertEquals(Do.NOTHING, MapLife().apply { visible(true, 0) }.page(false, 1))
    }
    @Test fun closesWhenThePageIsLeft() { val l = open(); assertEquals(Do.CLOSE, l.page(false, 20)); assertFalse(l.running); assertEquals(Do.OPEN, l.page(true, 30)) }
    @Test fun livesThroughReversingAndACall() {
        val l = open()
        assertEquals(Do.NOTHING, l.visible(false, 100)); assertTrue(l.running)
        assertEquals(Do.NOTHING, l.tooLong(false, 100 + MapLife.HIDDEN_MS - 1))
        assertEquals("rygger fortsatt", Do.NOTHING, l.tooLong(true, 100 + MapLife.HIDDEN_MS))
        assertEquals(Do.NOTHING, l.visible(true, 400_000)); assertTrue(l.running)
        assertEquals("vises igjen", Do.NOTHING, l.tooLong(false, 900_000))
    }
    @Test fun closesWhenHiddenLong() {
        val l = open(); l.visible(false, 100)
        assertEquals(Do.CLOSE, l.tooLong(false, 100 + MapLife.HIDDEN_MS))
        assertEquals("tilbake på siden", Do.OPEN, l.visible(true, 500_000))
    }
    @Test fun carOffEndsItAtOnceAndCarOnBringsItBack() {
        val l = open()
        assertEquals(Do.CLOSE, l.carOff(100)); assertFalse(l.running)
        assertEquals("meldt to ganger", Do.NOTHING, l.carOff(101))
        l.visible(false, 102)
        assertEquals("aldri mens bilen er av", Do.NOTHING, l.visible(true, 200)); assertEquals(Do.NOTHING, l.page(true, 201))
        assertEquals("samme side igjen", Do.OPEN, l.carOn(300))
        assertEquals("bare musikk: ingenting", Do.NOTHING, MapLife().apply { visible(true, 0); page(false, 1); carOff(2) }.carOn(3))
    }
    @Test fun musicWhenTheMapDoesNotStart() {
        val l = open()
        assertFalse(l.giveUp(false, 10 + MapLife.START_MS - 1)); assertFalse(l.giveUp(true, 10 + MapLife.START_MS)); assertTrue(l.giveUp(false, 10 + MapLife.START_MS))
        l.failed(20_000); assertTrue(l.failed)
        assertEquals("prøver ikke om og om igjen", Do.NOTHING, l.page(true, 20_001))
        l.retry(); assertEquals(Do.OPEN, l.page(true, 20_002))
    }

    // ---- fokus rett før ryggekameraet (27. desember 17:17)
    @Test fun theFocusIsOnlyMovedRightAfterTheCarsMessage() {
        assertTrue(CameraFocus.mayMove(0)); assertTrue(CameraFocus.mayMove(CameraFocus.MAX_AGE_MS))
        assertFalse(CameraFocus.mayMove(CameraFocus.MAX_AGE_MS + 1))
        assertFalse("klokka er stilt", CameraFocus.mayMove(-5))
        assertTrue("god klaring til kameraet, som tidligst kommer etter 119 ms", CameraFocus.MAX_AGE_MS * 2 < 119)
    }
    @Test fun theCameraIsBroughtBackIfItCameInBetween() {
        assertNull(CameraFocus.covered(listOf(0, 213), listOf(0, 213)))
        assertNull("bare CarLink", CameraFocus.covered(listOf(0), listOf(0)))
        assertEquals("nytt vindu", 226, CameraFocus.covered(listOf(0, 213), listOf(0, 226, 213)))
        assertEquals("nytt vindu, ingenting under før", 226, CameraFocus.covered(listOf(0), listOf(0, 226)))
        assertEquals("lå bakerst før", 226, CameraFocus.covered(listOf(0, 213, 226), listOf(0, 226, 213)))
        assertNull("kameraet ligger alt øverst", CameraFocus.covered(listOf(0, 213), listOf(226, 0, 213)))
    }
}

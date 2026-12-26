package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Test

/** Utseendet (PLAN 2.27): hvilket som gjelder, og verdiene som lagres. */
class CarLookTest {
    @Test fun classicUntilShowroomIsChosen() {
        assertEquals(CarLook.CLASSIC, CarLook.read(null))
        assertEquals(CarLook.CLASSIC, CarLook.read(""))
        assertEquals(CarLook.CLASSIC, CarLook.read("SOMETHING NEWER"))
        assertEquals(CarLook.CLASSIC, CarLook.read("CLASSIC"))
        assertEquals(CarLook.SHOWROOM, CarLook.read("SHOWROOM"))
    }
    @Test fun storedNamesNeverChange() {
        assertEquals(listOf("CLASSIC", "SHOWROOM"), CarLook.entries.map { it.name })
        assertEquals(listOf("look", "coverDim", "iconColours", "iconBackground", "menuStyle"), listOf(CarLook.KEY, CarLook.COVER_DIM, CarLook.ICON_COLOURS, CarLook.ICON_BACKGROUND, CarLook.MENU_STYLE))
    }
    /** Theme er én liste med tre valg. Det som er lagret fra før (look og menuStyle), gir det samme som før. */
    @Test fun oneListForTheThreeThemes() {
        assertEquals(listOf("Classic", "Classic, new menu", "Showroom"), CarLook.themes)
        assertEquals(listOf(0, 0, 1, 2, 2), listOf(null to 0, "CLASSIC" to 0, "CLASSIC" to 1, "SHOWROOM" to 0, "SHOWROOM" to 1).map { (l, m) -> CarLook.theme(CarLook.read(l), m) })
        for (i in 0..2) for (before in 0..1) { val (l, m) = CarLook.stored(i); assertEquals(i, CarLook.theme(l, m ?: before)) }
        assertEquals("Showroom lar menyvalget stå", null, CarLook.stored(2).second)
    }
    /** All apps: Showroom sin side i «Classic, new menu» og Showroom, den gamle i den originale Classic. */
    @Test fun allAppsPerTheme() = assertEquals(listOf(false, true, true), CarLook.themes.indices.map { CarLook.showroomApps(it) })
    /** Uten et lagret valg har hvert tema ikonene det har fra før, så ingen får et nytt utseende av oppdateringen. */
    @Test fun iconsAsTheThemeUntilChosen() {
        assertEquals("iconType", CarLook.ICON_TYPE); assertEquals(listOf("Round", "Floating"), CarLook.iconTypes)
        for (s in listOf(-1, 2, 99)) { assertEquals(0, CarLook.iconType(CarLook.CLASSIC, s)); assertEquals(1, CarLook.iconType(CarLook.SHOWROOM, s)) }
        for (l in CarLook.entries) for (s in 0..1) assertEquals(s, CarLook.iconType(l, s))
    }
    @Test fun dimmingGoesInFives() {
        assertEquals(listOf(0, 0, 5, 30, 30, 35, 100, 100), listOf(-10, 2, 3, 30, 32, 33, 99, 400).map { CarLook.dimStep(it) })
        assertEquals(CarLook.COVER_DIM_DEFAULT, CarLook.dimStep(CarLook.COVER_DIM_DEFAULT))
    }
}

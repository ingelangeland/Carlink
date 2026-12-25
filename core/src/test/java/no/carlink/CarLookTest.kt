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
        assertEquals("ingenting lagret (0) = den originale", "Original", CarLook.menuStyles[0])
    }
    @Test fun dimmingGoesInFives() {
        assertEquals(listOf(0, 0, 5, 30, 30, 35, 100, 100), listOf(-10, 2, 3, 30, 32, 33, 99, 400).map { CarLook.dimStep(it) })
        assertEquals(CarLook.COVER_DIM_DEFAULT, CarLook.dimStep(CarLook.COVER_DIM_DEFAULT))
    }
}

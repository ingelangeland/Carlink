package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Test

/** Utseendet (PLAN 2.27): hvilket som gjelder, og verdiene som lagres. */
class LookTest {
    @Test fun classicUntilShowroomIsChosen() {
        assertEquals(Look.CLASSIC, Look.read(null))
        assertEquals(Look.CLASSIC, Look.read(""))
        assertEquals(Look.CLASSIC, Look.read("SOMETHING NEWER"))
        assertEquals(Look.CLASSIC, Look.read("CLASSIC"))
        assertEquals(Look.SHOWROOM, Look.read("SHOWROOM"))
    }
    @Test fun storedNamesNeverChange() {
        assertEquals(listOf("CLASSIC", "SHOWROOM"), Look.entries.map { it.name })
        assertEquals(listOf("look", "coverDim", "iconColours", "iconBackground"), listOf(Look.KEY, Look.COVER_DIM, Look.ICON_COLOURS, Look.ICON_BACKGROUND))
    }
    @Test fun dimmingGoesInFives() {
        assertEquals(listOf(0, 0, 5, 30, 30, 35, 100, 100), listOf(-10, 2, 3, 30, 32, 33, 99, 400).map { Look.dimStep(it) })
        assertEquals(Look.COVER_DIM_DEFAULT, Look.dimStep(Look.COVER_DIM_DEFAULT))
    }
}

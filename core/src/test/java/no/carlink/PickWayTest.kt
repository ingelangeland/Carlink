package no.carlink

import no.carlink.PickWay.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Flervalgene i Showroom-menyen (forslag C). */
class PickWayTest {
    /** Hvert flervalg i menyen og hvordan det velges. Et nytt valg må føres opp her, så typen er bestemt av noen og ikke gjettet. */
    private val all = mapOf(
        "Audio buffer (audio over Wi-Fi)" to SLIDER, "Sound wave" to LINES,
        "Position" to LINES, "Size" to SLIDER, "Turns red at" to SLIDER,
        "Smart magnet" to LINES, "Snap to buttons" to SLIDER, "Light up the button" to SLIDER, "Up and down" to SWAP, "Dot as mouse pointer" to LINES,
        "Sound over buttons" to LINES, "Tone" to SWAP, "Sound volume" to SLIDER, "Joystick steps" to SWAP,
        "Look" to SWAP, "Icon colours" to SWAP, "Icon size" to SLIDER, "Battery and weather" to SLIDER, "Icon background" to SWAP, "Battery, weather and sign background" to SWAP,
        "Day level" to SLIDER_TURNED, "Night level" to SLIDER_TURNED, "Dusk and dawn" to SLIDER, "Start to dim before sunset" to SLIDER,
        "Full light after sunrise" to SLIDER, "Evening (day to night)" to LINES, "Morning (night to day)" to LINES,
        "Start picture" to SLIDER, "Car's start screen" to SLIDER, "Climate pop-up" to SWAP, "Open-door warning" to SWAP, "Car screen side panel" to SWAP,
        "Size of text and buttons" to SLIDER, "On-screen keyboard" to LINES, "Android animations" to SLIDER, "Status and navigation bars" to SWAP,
        "Phone menu" to SWAP,
    )
    private val source by lazy {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "launcher/src/main").isDirectory }
        File(root, "launcher/src/main/java/no/carlink/SettingsPanel.kt").readText()
    }

    @Test fun everyChoiceHasTheRightKind() {
        val found = Regex("""choice\(PickWay\.(\w+), (?:if \(sign\) )?"([^"]+)"""").findAll(source).associate { it.groupValues[2] to PickWay.valueOf(it.groupValues[1]) }
        assertEquals(all.toSortedMap().toString(), found.toSortedMap().toString())
        // Ingen som ikke ble funnet over
        assertEquals(all.size, Regex("""(?<!fun )\bchoice\(""").findAll(source).count())
    }

    /** Batteri og vær står under Look, ikke Display (eier, 25. desember). */
    @Test fun batteryAndWeatherAreUnderLook() {
        val look = source.substringAfter("\"Look\" -> {").substringBefore("\"Brightness\" -> {"); val display = source.substringAfter("\"Display\" -> {").substringBefore("private fun access")
        for (t in listOf("\"Battery and weather\"", "\"Battery and weather background\"")) { assertTrue(look.contains(t)); assertFalse(display.contains(t)) }
    }

    @Test fun sliderStaysTwoSecondsAfterTheLastChoice() {
        val s = PickState(SLIDER, 5, 0)
        assertFalse(s.due(1_000_000))                       // uten et valg lukker det seg aldri selv
        assertEquals(1, s.press(1, 10_000)); assertFalse(s.due(11_999))
        assertEquals(2, s.press(2, 11_900)); assertFalse(s.due(12_000)); assertFalse(s.due(13_899)); assertTrue(s.due(13_900))
    }

    @Test fun linesCloseSoonAfterTheChoice() {
        val s = PickState(LINES, 4, 0)
        assertEquals(3, s.press(3, 1000)); assertEquals(3, s.selected); assertFalse(s.due(1399)); assertTrue(s.due(1400))
    }

    @Test fun backChangesNothingMore() {
        for (way in listOf(LINES, SLIDER, SLIDER_TURNED)) {
            val s = PickState(way, 5, 2); s.leave(); assertEquals(2, s.selected); assertFalse(s.due(Long.MAX_VALUE))
            s.press(0, 0); val now = s.selected; s.leave(); assertEquals(now, s.selected); assertFalse(s.due(Long.MAX_VALUE))
        }
    }

    @Test fun theChosenOneIsNotSavedAgain() { val s = PickState(SLIDER, 3, 1); assertNull(s.press(1, 0)); assertEquals(1, s.selected); assertTrue(s.due(2000)) }

    /** Hver plass gir akkurat sin mulighet, og mest er alltid til høyre. */
    @Test fun everyPlaceIsItsOwnOption() {
        for (way in listOf(LINES, SLIDER, SLIDER_TURNED)) for (n in 1..11) {
            assertEquals((0 until n).toSet(), (0 until n).map { PickState(way, n, -1).at(it) }.toSet())
            for (i in 0 until n) assertEquals(i, PickState(way, n, i).let { it.at(it.place) })
        }
        assertEquals(10, PickState(SLIDER_TURNED, 11, 4).at(0)); assertEquals(6, PickState(SLIDER_TURNED, 11, 4).place)
        assertEquals(-1, PickState(LINES, 3, -1).place); assertEquals(1, PickState.other(0)); assertEquals(0, PickState.other(1))
    }
}

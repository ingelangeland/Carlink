package no.carlink

import no.carlink.PickWay.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Flervalgene i Showroom-menyen (forslag C). */
class PickWayTest {
    /** Hvert flervalg i menyen og hvordan det velges. Et nytt valg må føres opp her, så typen er bestemt av noen og ikke gjettet. */
    private val all = mapOf(
        "Wi-Fi audio buffer" to SLIDER, "Music wave style" to LINES,
        "Sign position" to LINES, "Sign size" to SLIDER, "Warning starts at" to SLIDER,
        "Smart magnet" to LINES, "Snap to buttons" to SLIDER, "Button highlight" to SLIDER, "Up/down direction" to SWAP, "Pointer size" to LINES,
        "Button sound" to LINES, "Button sound tone" to SWAP, "Button sound volume" to SLIDER, "Steps per joystick push" to SWAP,
        "Theme" to SWAP, "Menu style" to SWAP, "Top icon colours" to SWAP, "Top icon size" to SLIDER, "Battery and weather size" to SLIDER, "Top icon background" to SWAP, "Battery, weather and sign background" to SWAP,
        "Daytime brightness" to SLIDER_TURNED, "Night brightness" to SLIDER_TURNED, "Twilight length" to SLIDER, "Evening dimming starts" to SLIDER,
        "Morning full brightness" to SLIDER, "Evening dimming curve" to LINES, "Morning brightening curve" to LINES,
        "Start-up picture" to SLIDER, "Car's own start-up screen" to SLIDER, "Climate pop-up" to SWAP, "Door warning style" to SWAP, "Car's side panel" to SWAP,
        "Text and button size" to SLIDER, "On-screen keyboard" to LINES, "Animation speed" to SLIDER, "Status and navigation bars" to SWAP,
        "Phone menu size" to SWAP,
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

    /** Menu style finnes bare i Classic, og det som bare gjelder Showroom, bare der – uansett hvilken meny som vises. */
    @Test fun showroomChoicesStayInShowroom() {
        val look = source.substringAfter("\"Look\" -> {").substringBefore("\"Brightness\" -> {").lines()
        assertTrue(look.single { "\"Menu style\"" in it }.contains("if (!sign) choice("))
        for (t in listOf("Top icon colours", "Top icon background")) assertTrue(t, look.single { "PickWay.SWAP, \"$t\"" in it }.contains("if (sign) choice("))
        assertTrue(look[look.indexOfFirst { "\"Album cover dimming\"" in it } - 1].contains("takeIf { sign }"))
    }

    /** Batteri og vær står under Look, ikke Display (eier, 25. desember). */
    @Test fun batteryAndWeatherAreUnderLook() {
        val look = source.substringAfter("\"Look\" -> {").substringBefore("\"Brightness\" -> {"); val display = source.substringAfter("\"Display\" -> {").substringBefore("private fun access")
        for (t in listOf("\"Battery and weather size\"", "\"Battery and weather background\"")) { assertTrue(look.contains(t)); assertFalse(display.contains(t)) }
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

package no.carlink

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Det som hører sammen, står på samme rad (eier, 25. desember 2026). */
class MenuOrderTest {
    private fun shown(page: String, vararg hidden: String) = MenuOrder.pages.getValue(page).flatten().filter { it !in hidden }
    private fun rows(page: String, titles: List<String>) = MenuOrder.rows(page, titles)!!.map { r -> r.map { titles[it] } }
    private val pairs = listOf(
        "Brightness" to ("Automatic brightness" to "Dim in tunnels"), "Brightness" to ("Day level" to "Night level"), "Brightness" to ("Start to dim before sunset" to "Full light after sunrise"),
        "Brightness" to ("Evening (day to night)" to "Morning (night to day)"), "Look" to ("Look" to "Cover dimming"), "Look" to ("Icon size" to "Battery and weather"),
        "Look" to ("Icon background" to "Battery, weather and sign background"), "Pointer" to ("Dot as mouse pointer" to "Fast response"), "Pointer" to ("Snap to buttons" to "Light up the button"),
        "Pointer" to ("Make up for the sideways clicks" to "Up and down"), "Pointer" to ("Sound over buttons" to "Sound volume"), "Speed limit" to ("Show the speed limit" to "Road data"),
        "Speed limit" to ("Position" to "Size"), "Speed limit" to ("Red speed when too fast" to "Turns red at"), "Car screen" to ("Start picture" to "Car's start screen"),
        "Car screen" to ("Climate pop-up" to "Open-door warning"), "Car screen" to ("Car pictures from the phone" to "Car screen side panel"),
        "Car buttons" to ("Home closes all windows" to "Menu is Back outside the home screen"), "Car buttons" to ("Menu button – one press" to "Home button – one press"),
        "Car buttons" to ("Menu button – two presses" to "Home button – two presses"), "Car buttons" to ("Menu button – hold" to "Home button – hold"),
        "Connection" to ("Fast Wi-Fi start" to "Reset the measured Wi-Fi times"), "Connection" to ("Make the screen visible for Bluetooth" to "Bluetooth settings"),
        "Connection" to ("Restart the connection" to "Block the car screen maker's server"))

    /** Uansett hvilket valg som er skjult, og hvilken rekkefølge koden har. */
    @Test fun pairsAreNeverSplit() {
        for ((page, pair) in pairs) for (gone in listOf("") + shown(page)) {
            if (gone == pair.first || gone == pair.second) continue
            val other = if (page == "Look") "Battery and weather background" else ""
            val r = rows(page, shown(page, gone, other).reversed())
            assertTrue("$page uten «$gone»: $r", r.contains(listOf(pair.first, pair.second)))
            assertTrue(r.all { it.size <= 2 })
        }
    }

    @Test fun nothingIsLost() {
        for (page in MenuOrder.pages.keys) { val t = shown(page) + "Something new"; assertEquals(t.toSet(), rows(page, t).flatten().toSet()); assertEquals(t.size, rows(page, t).flatten().size); assertEquals(listOf("Something new"), rows(page, t).last()) }
        assertNull(MenuOrder.rows("Display", listOf("a", "b")))
    }

    /** Hvert navn her finnes i menyen, og hver rad på disse sidene står her. */
    @Test fun namesAreTheOnesInTheMenu() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "launcher/src/main").isDirectory }
        val src = File(root, "launcher/src/main/java/no/carlink/SettingsPanel.kt").readText() + File(root, "launcher/src/main/java/no/carlink/MenuButton.kt").readText()
        for ((page, r) in MenuOrder.pages) for (t in r.flatten()) assertTrue("$page: $t", src.contains("\"$t\""))
        val name = Regex("""(?:toggle|action|submenu)\("([^"$]+)"|choice\(PickWay\.\w+, (?:if \(sign\) )?"([^"]+)"|ShowPage\.Card\("([^"]+)"""")
        for ((page, from, to) in listOf(Triple("Speed limit", "\"Speed limit\" -> {", "private fun joystick"), Triple("Pointer", "\"Pointer\" -> {", "\"Learning\" -> {"), Triple("Car buttons", "\"Car buttons\" -> {", "\"Tools\" -> {"),
            Triple("Look", "\"Look\" -> {", "\"Brightness\" -> {"), Triple("Brightness", "\"Brightness\" -> {", "\"Car screen\" -> {"), Triple("Car screen", "\"Car screen\" -> {", "\"Display\" -> {"), Triple("Connection", "private fun link", "// -----"))) {
            val part = src.substringAfter("private fun map()").let { if (page == "Connection") src else it }.substringAfter(from).substringBefore(to)
            val found = name.findAll(part).map { m -> m.groupValues.drop(1).first { it.isNotEmpty() } }.toSet()
            assertTrue("$page: ${found - shown(page).toSet()}", shown(page).containsAll(found)); assertTrue(page, found.size >= 5)
        }
    }
}

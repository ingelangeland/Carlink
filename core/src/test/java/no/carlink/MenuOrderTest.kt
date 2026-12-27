package no.carlink

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Det som hører sammen, står på samme rad (eier, 25. desember 2026). */
class MenuOrderTest {
    private fun shown(page: String, vararg hidden: String) = MenuOrder.pages.getValue(page).flatten().filter { it !in hidden }
    private fun rows(page: String, titles: List<String>) = MenuOrder.rows(page, titles)!!.map { r -> r.map { titles[it] } }
    private val pairs = listOf(
        "Brightness" to ("Automatic brightness" to "Dim in tunnels"), "Brightness" to ("Daytime brightness" to "Night brightness"), "Brightness" to ("Evening dimming starts" to "Morning full brightness"),
        "Brightness" to ("Evening dimming curve" to "Morning brightening curve"), "Look" to ("Theme" to "Album cover dimming"), "Look" to ("Top icons" to "Top icon colours"), "Look" to ("Top icon size" to "Battery and weather size"),
        "Look" to ("Top icon background" to "Battery, weather and sign background"), "Pointer" to ("Light up the nearest button" to "Snap to buttons"), "Pointer" to ("Pointer size" to "Faster pointer"),
        "Pointer" to ("Sideways notch correction" to "Up/down direction"), "Pointer" to ("Button sound" to "Button sound volume"), "Speed limit" to ("Speed limit sign" to "Saved road data"),
        "Speed limit" to ("Sign position" to "Sign size"), "Speed limit" to ("Speeding warning" to "Warning starts at"), "Car screen" to ("Start-up picture" to "Car's own start-up screen"),
        "Car screen" to ("Climate pop-up" to "Door warning style"), "Car screen" to ("My car pictures" to "Car's side panel"),
        "Car buttons" to ("Home closes all windows" to "Menu button goes back"), "Car buttons" to ("Menu button – one press" to "Home button – one press"),
        "Car buttons" to ("Menu button – two presses" to "Home button – two presses"), "Car buttons" to ("Menu button – hold" to "Home button – hold"),
        "Car buttons" to ("Hang up button – two presses" to "Hang up button – hold"),
        "Connection" to ("Faster Wi-Fi connection" to "Reset Wi-Fi learning"), "Connection" to ("Pair new Bluetooth phone" to "Bluetooth settings"),
        "Connection" to ("Reconnect phone" to "Block tracking by screen maker"))

    /** Uansett hvilket valg som er skjult, og hvilken rekkefølge koden har. */
    @Test fun pairsAreNeverSplit() {
        for ((page, pair) in pairs) for (gone in listOf("") + shown(page)) {
            if (gone == pair.first || gone == pair.second) continue
            val other = if (page == "Look") arrayOf("Battery and weather background") else emptyArray()
            val r = rows(page, shown(page, gone, *other).reversed())
            assertTrue("$page uten «$gone»: $r", r.contains(listOf(pair.first, pair.second)))
            assertTrue(r.all { it.size <= 2 })
        }
    }

    /** Classic: det som bare gjelder Showroom, er ikke der. */
    @Test fun lookInClassic() = assertEquals(listOf(listOf("Theme"), listOf("Top icons"), listOf("Top icon size", "Battery and weather size"), listOf("Battery and weather background")),
        rows("Look", listOf("Battery and weather background", "Battery and weather size", "Top icon size", "Top icons", "Theme")))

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

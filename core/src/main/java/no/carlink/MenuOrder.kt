package no.carlink

/**
 * Rekkefølgen på radene i innstillingene (PLAN 2.34): det som hører sammen, står på samme rad i Showroom (venstre | høyre), og etter hverandre i
 * Classic. Er det ene i et par skjult, står det andre alene, så parene under aldri blir delt. Sider som ikke står her, beholder rekkefølgen fra koden.
 */
object MenuOrder {
    private fun row(vararg t: String) = t.toList()
    val pages: Map<String, List<List<String>>> = mapOf(
        "Brightness" to listOf(row("Automatic brightness", "Dim in tunnels"), row("Daytime brightness", "Night brightness"), row("Evening dimming starts", "Morning full brightness"),
            row("Evening dimming curve", "Morning brightening curve"), row("Twilight length")),
        "Look" to listOf(row("Theme", "Album cover dimming"), row("Top icons", "Top icon colours"), row("Top icon size", "Battery and weather size"),
            // Det samme valget heter noe annet i Classic, der det ikke gjelder skiltet
            row("Top icon background", "Battery, weather and sign background", "Battery and weather background")),
        "Pointer" to listOf(row("Smart magnet", "Strength"), row("Pointer size", "Faster pointer"), row("Snap to buttons"),
            row("Sideways notch correction", "Up/down direction"), row("Button sound", "Button sound volume"), row("Button sound tone")),
        "Car buttons" to listOf(row("Home closes all windows", "Menu button goes back"), row("Menu button – one press", "Home button – one press"),
            row("Menu button – two presses", "Home button – two presses"), row("Menu button – hold", "Home button – hold"),
            row("Hang up button – two presses", "Hang up button – hold"),
            row("Lexus screen only on request", "Hold to keep scrolling"), row("Pause music on mute", "Steps per joystick push")),
        "Speed limit" to listOf(row("Speed limit sign", "Saved road data"), row("Sign position", "Sign size"), row("Speeding warning", "Warning starts at")),
        "Car screen" to listOf(row("Start-up picture", "Car's own start-up screen"), row("Climate pop-up", "Door warning style"), row("My car pictures", "Car's side panel"),
            row("Hide car's home screen")),
        "Connection" to listOf(row("Phone"), row("Faster Wi-Fi connection", "Reset Wi-Fi learning"), row("Pair new Bluetooth phone", "Bluetooth settings"),
            row("Reconnect phone", "Block tracking by screen maker"), row("Demo mode")),
    )

    /** Radene på siden [page] som [titles] (i rekkefølgen fra koden) skal stå i, som plasser i [titles]. Null = siden har ingen egen rekkefølge. */
    fun rows(page: String, titles: List<String>): List<List<Int>>? {
        val order = pages[page] ?: return null
        val out = order.map { r -> r.flatMap { t -> titles.indices.filter { titles[it] == t } } }.filter { it.isNotEmpty() }
        // Ingenting forsvinner: noe som er glemt over, kommer sist
        val rest = titles.indices - out.flatten().toSet()
        return out + rest.map { listOf(it) }
    }
}

package no.carlink

/**
 * Rekkefølgen på radene i innstillingene (PLAN 2.34): det som hører sammen, står på samme rad i Showroom (venstre | høyre), og etter hverandre i
 * Classic. Er det ene i et par skjult, står det andre alene, så parene under aldri blir delt. Sider som ikke står her, beholder rekkefølgen fra koden.
 */
object MenuOrder {
    private fun row(vararg t: String) = t.toList()
    val pages: Map<String, List<List<String>>> = mapOf(
        "Brightness" to listOf(row("Automatic brightness", "Dim in tunnels"), row("Day level", "Night level"), row("Start to dim before sunset", "Full light after sunrise"),
            row("Evening (day to night)", "Morning (night to day)"), row("Dusk and dawn")),
        "Look" to listOf(row("Look", "Cover dimming"), row("Icon size", "Battery and weather"),
            // Det samme valget heter noe annet i Classic, der det ikke gjelder skiltet
            row("Icon background", "Battery, weather and sign background", "Battery and weather background"), row("Icon colours")),
        "Pointer" to listOf(row("Smart magnet", "Strength"), row("Dot as mouse pointer", "Fast response"), row("Snap to buttons", "Light up the button"),
            row("Make up for the sideways clicks", "Up and down"), row("Sound over buttons", "Sound volume"), row("Tone")),
        "Car buttons" to listOf(row("Home closes all windows", "Menu is Back outside the home screen"), row("Menu button – one press", "Home button – one press"),
            row("Menu button – two presses", "Home button – two presses"), row("Menu button – hold", "Home button – hold"),
            row("Car's own system only when you ask for it", "Hold the scroll button to keep scrolling"), row("Pause music when the car's sound is off", "Joystick steps")),
        "Speed limit" to listOf(row("Show the speed limit", "Road data"), row("Position", "Size"), row("Red speed when too fast", "Turns red at")),
        "Car screen" to listOf(row("Start picture", "Car's start screen"), row("Climate pop-up", "Open-door warning"), row("Car pictures from the phone", "Car screen side panel"),
            row("CarLink is the only home screen")),
        "Connection" to listOf(row("Phone"), row("Fast Wi-Fi start", "Reset the measured Wi-Fi times"), row("Make the screen visible for Bluetooth", "Bluetooth settings"),
            row("Restart the connection", "Block the car screen maker's server"), row("Demo mode")),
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

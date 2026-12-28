package no.carlink

/**
 * Hvor kategoriene står i menyen mot høyre (Classic, Menu style → New), i punkter på tegningen. På startbildet deler de nesten hele høyden, med den
 * første på høyde med «Settings». På den smale plassen til venstre står de lavere og tettere, under «‹»-raden. På vei mellom de to flytter de
 * seg i høyden i samme takt som de glir sidelengs.
 */
class MenuColumn(private val n: Int) {
    companion object {
        /** Startbildet. */
        const val HIGH = 21f; const val HIGH_END = 711f
        /** Den smale plassen, og alle andre kolonner og sider. */
        const val UP = 112f; const val LOW = 704f
    }
    /** Høyden på én, når kolonnen er [passed] på vei til den smale plassen (0 = startbildet, 1 = framme). */
    fun pitch(passed: Float) = (HIGH_END - HIGH + (LOW - UP - HIGH_END + HIGH) * passed.coerceIn(0f, 1f)) / n
    private fun from(passed: Float) = HIGH + (UP - HIGH) * passed.coerceIn(0f, 1f)
    fun top(i: Int, passed: Float) = from(passed) + i * pitch(passed)
    /** Midten av navnet. [i] mellom to numre er streken på vei fra det ene til det andre. */
    fun middle(i: Float, passed: Float) = from(passed) + (i + 0.5f) * pitch(passed)
}

package no.carlink

/**
 * Størrelsen på musepekeren (Settings → Joystick → Pointer, PLAN 2.32). Den er fast: den vokser ikke over knapper. Small er prikken slik den var
 * utenfor knapper før, Large slik den var over dem. Navnene er de som er lagret fra før, så den som hadde Normal, får Small.
 */
enum class DotSize(val label: String, /** Ganger den minste. */ val part: Float) {
    NORMAL("Small", 1f), LARGE("Medium", 1.2f), XLARGE("Large", 1.4f), /** Androids egen pil. Joystick-musa må likevel synes. */ OFF("Off", 1f);

    /** Over de små ikonene på hjemmeskjermen blir de større til en liten hvit prikk, så ikonet synes. Den minste er liten nok fra før. */
    val slimOverIcons get() = part > 1f

    /** Over en knapp får de større et hvitt punkt i midten. Den minste er helt fylt og lik overalt (eier, 25. desember). Off er som den minste. */
    val coreOverButtons get() = part > 1f

    companion object {
        const val DP = 26
        fun read(stored: String?) = entries.firstOrNull { it.name == stored } ?: NORMAL
    }
}

/**
 * Størrelsen på ikonene øverst på hjemmeskjermen og All apps i Showroom (Settings → Screen → Look, PLAN 2.33). Trykkflaten følger med, og mellomrommet
 * minker like mye, så ikonene blir stående der de står. [grow] = veksten under musa: mindre på den største, så den aldri når naboen eller skjermkanten.
 */
enum class IconSize(val label: String, val part: Float, val grow: Float) {
    NORMAL("Normal", 1f, 0.6f), LARGE("Large", 1.15f, 0.6f), XLARGE("Extra large", 1.3f, 0.45f);

    fun dp(base: Int) = Math.round(base * part)

    companion object {
        const val KEY = "iconSize"
        /** Fra midten av ett ikon til midten av det neste. */
        const val STEP = 58
        const val SMALL = 44; const val APPS = 52
        fun read(stored: Int) = entries.getOrElse(stored) { NORMAL }
    }
}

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
 * Størrelsen på ikonene øverst på hjemmeskjermen og All apps (Settings → Screen → Look, PLAN 2.33). Trykkflaten følger med, og mellomrommet minker
 * like mye, så ikonene blir stående der de står. [grow] = veksten under musa: alle vokser til samme størrelse, godt utenfor prikken, men aldri til
 * naboen eller skjermkanten. [round] = de runde knappene: de fyller hele plassen sin, så de vokser mindre.
 */
enum class IconSize(val label: String, val part: Float, val grow: Float, private val round: Float) {
    NORMAL("Normal", 1f, 0.9f, 1f), LARGE("Large", 1.15f, 0.65f, 1.1f), XLARGE("Extra large", 1.3f, 0.45f, 1.2f);

    fun dp(base: Int, floating: Boolean = true) = Math.round(base * if (floating) part else round)

    companion object {
        /** De to slagene husker hver sin størrelse, så den som har valgt en i Showroom, ikke får større knapper i Classic. */
        const val KEY = "iconSize"
        const val KEY_ROUND = "roundIconSize"
        fun key(floating: Boolean) = if (floating) KEY else KEY_ROUND
        /** Fra midten av ett ikon til midten av det neste. */
        const val STEP = 58
        const val SMALL = 44; const val APPS = 52
        fun read(stored: Int) = entries.getOrElse(stored) { NORMAL }
    }
}

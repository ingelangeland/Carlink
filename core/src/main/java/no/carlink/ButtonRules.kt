package no.carlink

/** Regler for knappene ved joysticken, uten Android – testet i ButtonRulesTest. */
object ButtonRules {
    /**
     * Skal ett trykk på Meny være Tilbake (eier, 20. desember 2026)? Ja i andre apper, når et CarLink-vindu ligger over en app
     * ([popupOpen]) og når noe ligger oppå CarLinks hjemmeskjerm eller kartet/musikken vises ([carlinkAtHome] = false).
     * Nei når det er slått av, når det er ukjent hva som er fremme, i bilens eget system (com.spd.*) og på selve hjemmeskjermen.
     */
    fun menuIsBack(enabled: Boolean, front: String?, carlink: String, popupOpen: Boolean, carlinkAtHome: Boolean?): Boolean = when {
        !enabled || front == null || front.startsWith("com.spd.") -> false
        popupOpen -> true
        front != carlink -> true
        else -> carlinkAtHome == false
    }
}

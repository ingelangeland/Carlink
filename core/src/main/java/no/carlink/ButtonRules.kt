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

    /** Hvor lenge etter et «Tilbake» med Meny et nytt trykk også er Tilbake (samme tid som for to trykk). */
    const val BACK_AGAIN_MS = 450L

    /**
     * Et Meny-trykk rett etter et Meny-trykk som var Tilbake, er også Tilbake. Før avgjorde det hvor fort det første ble ferdig:
     * rakk skjermen å vise hjemmeskjermen, åpnet det andre trykket i stedet det Meny er satt til der (funnet i avspillingen 21. desember).
     */
    fun backAgain(lastBackAt: Long, now: Long): Boolean = lastBackAt > 0 && now - lastBackAt in 0 until BACK_AGAIN_MS

    /**
     * Skal sikkerhetsnettet sende deg tilbake til appen når CarLink kommer frem rett etter en rulleknapp? Ikke når du selv ba om det:
     * med Hjem, eller med Tilbake (loggen 20. desember 20:12:13: Meny = Tilbake ut av YouTube Music ble gjort om).
     * Tidene er «hvor lenge siden», i ms.
     */
    fun undoJump(sinceArrow: Long, sinceHome: Long, sinceBack: Long): Boolean = sinceArrow <= 3000 && sinceHome >= 2000 && sinceBack >= 2000
}

/**
 * Meny i R åpner ingenting over ryggekameraet (eier, 26. desember 2026, PLAN 2.42). Gjelder når et av trykkene kom i R, også om bilen er
 * ute av R før knappen er ferdig tolket (to trykk og hold), og når bilen er kommet i R etter trykket.
 */
class MenuInReverse {
    private var pressed = false
    /** Knappen trykkes ned. [first] = ikke trykk nummer to av to. */
    fun press(first: Boolean, reversing: Boolean) { pressed = reversing || !first && pressed }
    /** Skal det knappen er satt til, stoppes nå? */
    fun blocks(reversing: Boolean): Boolean = pressed || reversing
}

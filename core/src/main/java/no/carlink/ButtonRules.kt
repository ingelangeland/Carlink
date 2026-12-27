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

    /**
     * Er Meny bilens egen nå (eier, 27. desember 2026, PLAN 2.54)? Når bilens system står fremme, bruker bilen knappen selv, og CarLink gjør ingenting –
     * verken på ett trykk, to trykk eller hold. Ligger et av CarLinks vinduer over ([windowOver]), virker Meny som ellers.
     */
    fun menuIsCars(front: String?, carSystem: String, windowOver: Boolean): Boolean = front == carSystem && !windowOver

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

/**
 * Hvor lenge en knapp er inne: kort trykk eller hold (bilens «holdes»-signal, eller inne i over [HOLD_MS] uten det). Ett trykk om gangen: slippet
 * avslutter det. Bilens melding om trykket kan falle bort (26. desember 2026 16:58:32, 27. desember 13:01:00). Et slipp uten trykk er da et kort
 * trykk, aldri hold: knappen må ha vært inne, og et hold melder bilen selv etter 0,8–1,0 s (42 av 43 hold i loggene).
 */
class ButtonPress {
    enum class Up { SHORT, HOLD, /** Holdet er alt utført. */ DONE }
    private var downAt = -1L
    private var holdDone = false
    /** Bilen meldte «holdes» i dette trykket. */
    var holdSeen = false; private set
    var heldMs = 0L; private set
    /** Er trykket meldt og ikke sluppet? */
    val down get() = downAt >= 0 || holdDone

    fun press(now: Long) { downAt = now; holdDone = false; holdSeen = false; heldMs = 0L }
    /** Bilens «holdes». true bare første gang: da skal holdet utføres. */
    fun hold(now: Long): Boolean {
        holdSeen = true; heldMs = if (downAt >= 0) now - downAt else 0L
        return !holdDone.also { holdDone = true }
    }
    fun release(now: Long): Up {
        val missed = !down
        if (missed) holdSeen = false
        if (!holdDone) heldMs = if (missed) 0L else now - downAt
        val up = if (holdDone) Up.DONE else if (heldMs > HOLD_MS) Up.HOLD else Up.SHORT
        forget()
        return up
    }
    /** Trykket er over uten at slippet kom hit (det vekket den svarte skjermen). */
    fun forget() { downAt = -1L; holdDone = false }

    companion object { const val HOLD_MS = 650L }
}

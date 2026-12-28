package no.carlink

/**
 * Når musas lag skal ha tastene. Uten tastaturet: som alltid ([Step.KEYS] mens stikka brukes, [Step.WAIT] når et annet tastatur er framme).
 * Med CarLink-tastaturet oppe i en annen app: laget tar dem med FLAG_ALT_FOCUSABLE_IM ([Step.TYPE]). Da stopper det bilens Tab/Enter og holder
 * statuslinja borte, mens appen fortsatt er den tastaturet skriver i.
 * Android 9 kobler tastaturet bare til et nytt felt når appens vindu har fokus (InputMethodManager.focusInLocked). Derfor tas fokuset først når
 * feltet er i gang, og slippes før hvert trykk utenfor tastaturet og før den grønne knappen. Ellers kunne teksten havnet i det gamle feltet.
 */
class TypingFocus {
    enum class Step { REST, WAIT, KEYS, STAY, DROP, TYPE }
    companion object {
        /** Så lenge etter at tastaturet ble skjult, regnes det som skriving: appen kan vise det igjen med en gang. */
        const val AFTER_MS = 1500L
        /** Fra feltet er i gang til laget tar tastene. */
        const val SETTLE_MS = 150L
        /** Fra laget slipper til trykket sendes, som ved tekstfelt ellers. */
        const val LET_GO_MS = 90L
        /** Så lenge kan et nytt felt bruke på å komme etter et trykk. */
        const val FREE_MS = 1500L
        /** Går tastaturet så raskt etter at laget tok tastene, tåler ikke feltet det. */
        const val EARLY_MS = 1000L
        private const val NEVER = -1_000_000L
    }

    /** Laget har tastene mens du skriver. */
    var held = false; private set
    private var heldAt = NEVER
    private var freeUntil = NEVER
    private var sentAt = NEVER
    private var off: String? = null

    /** [other] = er et annet tastatur framme? Det koster å spørre, så det gjøres bare når det trengs. */
    fun step(now: Long, keyFocus: Boolean, up: Boolean, hiddenAt: Long, noFocusUntil: Long, otherApp: Boolean, field: String, startedAt: Long, backAt: Long, inText: Boolean = true, other: () -> Boolean): Step {
        if (up || now - hiddenAt < AFTER_MS) return when {
            held -> if (up && !otherApp) Step.DROP else Step.STAY
            keyFocus -> Step.DROP
            // Er markøren flyttet til noe som ikke er et tekstfelt, skal ikke laget låse den der ([FieldGuard])
            up && inText && otherApp && now >= backAt + 350 && field != off && now - startedAt >= SETTLE_MS && (now >= freeUntil || startedAt > sentAt) -> Step.TYPE
            else -> Step.STAY
        }
        if (held) return if (other()) Step.DROP else Step.KEYS
        if (keyFocus || now < noFocusUntil) return Step.REST
        return if (other()) Step.WAIT else Step.KEYS
    }

    fun took(now: Long) { held = true; heldAt = now }

    /** Laget har ikke tastene lenger. Det neste feltet som kommer i gang, er det nye. */
    fun freed(now: Long) { held = false; freeUntil = now + FREE_MS; sentAt = now }

    /**
     * En annen side er framme enn den det skrives i ([app]). Har laget tastene, ser ikke Android at appen er borte, og tastaturet ble stående
     * etter Hjem (bilen 28. desember 17:23:24, i 13 s). Statuslinja og CarLinks egne vinduer er ikke en annen side.
     */
    fun left(up: Boolean, app: String?, front: String?) = (up || held) && app != null && front != null && front != app && front != "com.android.systemui"

    /** Kom feltet i gang etter det siste trykket? */
    fun fresh(startedAt: Long) = startedAt > sentAt

    /** Markøren står i feltet, og tastaturet skriver der: ikke vent på et nytt felt. */
    fun ready() { freeUntil = NEVER }

    /** Et trykk sendes til appen nå: bare et felt som kommer i gang etter trykket, er det nye. */
    fun sent(now: Long) { freeUntil = now + FREE_MS; sentAt = now + LET_GO_MS }

    /** Laget tar tastene på vanlig måte igjen. */
    fun ordinary() { held = false }

    /**
     * Et trykk til appen (utenfor tastaturet, eller den grønne knappen). Har laget tastene, slippes de først, og trykket sendes én gang etterpå.
     * Gir false når trykket skal sendes som ellers.
     */
    fun press(now: Long, up: Boolean, onKeyboard: Boolean, free: () -> Unit, later: (Long, () -> Unit) -> Unit, send: () -> Unit): Boolean {
        if (onKeyboard || !up && !held) return false
        if (!held) { sent(now); return false }
        free(); sent(now + LET_GO_MS); later(LET_GO_MS, send)
        return true
    }

    /** Tastaturet gikk bort uten at du ba om det: var det fordi laget nettopp tok tastene? */
    fun early(now: Long) = held && now - heldAt < EARLY_MS
    /** Ikke i dette feltet mer. Det neste feltet får prøve igjen. */
    fun giveUp(field: String) { off = field }
    fun started(field: String) { if (field != off) off = null }
}

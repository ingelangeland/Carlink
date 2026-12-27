package no.carlink

/**
 * «Messages» på Legg på-knappen (eier, 27. desember 2026): to trykk eller hold åpner meldingene, og lukker dem når de alt var åpne.
 *
 * Er noe av telefonmenyen åpent, virker det første trykket med en gang ([oneCloses]). Når det
 * er klart at det ble to trykk eller hold, er skjermen derfor en annen enn da trykket begynte. Her huskes det som var åpent da.
 * Gjelder bare det ene trykket eller paret. Bare på skjermtråden.
 */
class HangUpMessages {
    /** Det telefonmenyen viser. [CALLS] er også kontaktene. */
    enum class Open { NOTHING, CALLS, MESSAGES, NOTIFS }
    enum class Do { OPEN, CLOSE }

    companion object {
        /**
         * Ett trykk: lukker det telefonmenyen (ellers vises samtalene)? Vinduet over en annen app lukkes alltid. I CarLink ([inCarLink]) lukkes
         * samtalene og – fra 27. desember 2026 (eier) – også meldingene; fra varslene byttes det til samtalene.
         */
        fun oneCloses(inCarLink: Boolean, open: Open) = when (open) {
            Open.NOTHING -> false
            Open.CALLS, Open.MESSAGES -> true
            Open.NOTIFS -> !inCarLink
        }
    }

    private class Press(val at: Long, val open: Open)
    private var last: Press? = null
    private var before: Press? = null

    /** Knappen ble trykket ned, og dette var åpent. Kalles før trykket får virke. */
    fun press(at: Long, open: Open) {
        before = last?.takeIf { at - it.at in 0..MarkRules.DOUBLE_MS }
        last = Press(at, open)
    }

    /** Det ble to trykk eller hold på knappen som ble trykket ned ved [at]. [began] = når det første av trykkene kom (likt [at] for hold). */
    fun act(at: Long, began: Long): Do {
        val p = before?.takeIf { it.at == began } ?: last?.takeIf { it.at == at }
        forget()
        return if (p?.open == Open.MESSAGES) Do.CLOSE else Do.OPEN
    }

    /** Samtale, rygging, bil av, Hjem eller Meny: det som var åpent før, gjelder ikke lenger. */
    fun forget() { last = null; before = null }
}

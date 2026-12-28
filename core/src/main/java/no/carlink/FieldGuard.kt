package no.carlink

/**
 * Passer på skrivefeltet mens appen har tastene, fra laget slipper til det har tatt dem igjen. Bilen 28. desember 17:26: tastaturet var oppe fra før,
 * så det kom ikke noe nytt felt. Laget ventet på et i over ett sekund, og bilens Tab flyttet markøren til krysset ved siden av. Da kom «det nye feltet»,
 * som ikke var et tekstfelt, og laget tok tastene der.
 * Nå tas tastene så snart markøren står i feltet. Er den flyttet, får feltet den tilbake, høyst [TRIES] ganger for hvert trykk.
 */
class FieldGuard(private var from: Long, private val pressed: Boolean) {
    enum class Do { WAIT, TAKE, FOCUS, CLICK, STOP }
    /** Hvor markøren er: i feltet, i et annet tekstfelt, på noe som ikke er tekst, eller ikke kjent (siden byttes). */
    enum class At { FIELD, NEW_FIELD, ELSEWHERE, UNKNOWN }
    companion object {
        const val STEP_MS = 50L
        const val TRIES = 2
        /** Så lenge etter trykket kan et felt som alt var i gang, bli byttet ut av appen. */
        const val SAME_MS = 200L
        /** Så lenge må markøren være borte: når appen bytter side, er den det et øyeblikk. */
        const val GONE_MS = 100L
        /** Feltet har markøren, men tastaturet kommer ikke. */
        const val NEVER_UP_MS = 700L
        const val LAST_MS = 2500L
        private const val NOT = -1L
    }
    var tries = 0; private set
    private var sentAt = NOT
    private var triedAt = NOT
    private var goneAt = NOT
    private var seen = false

    /** Trykket er sendt til feltet. */
    fun sent(now: Long) { sentAt = now; goneAt = NOT }

    /** Laget tok tastene, men markøren var alt flyttet. Kan det prøves en gang til? */
    fun again(now: Long): Boolean {
        if (tries >= TRIES) return false
        from = now; sentAt = now; triedAt = NOT; goneAt = now - GONE_MS; seen = true
        return true
    }

    /** [up] = tastaturet er framme, [inText] = det skriver i et tekstfelt som kom i gang [startedAt]. [closed] = du lukket det selv. */
    fun look(now: Long, up: Boolean, inText: Boolean, startedAt: Long, at: At, closed: Boolean): Do {
        if (closed || now - from > LAST_MS) return Do.STOP
        if (at == At.FIELD || at == At.NEW_FIELD) {
            val new = inText && startedAt >= from           // ellers kan det være feltet du kom fra
            if (at == At.FIELD || new) seen = true
            goneAt = NOT
            if (up && inText && (new || at == At.FIELD && sentAt != NOT && now - sentAt >= SAME_MS)) return Do.TAKE
            if (at == At.FIELD && pressed && !up && sentAt != NOT && now - maxOf(sentAt, triedAt) >= NEVER_UP_MS) return attempt(now, Do.CLICK)
            return Do.WAIT
        }
        if (at == At.UNKNOWN || !seen) { goneAt = NOT; return Do.WAIT }
        if (goneAt == NOT) goneAt = now
        if (now - goneAt < GONE_MS || triedAt != NOT && now - triedAt < 2 * GONE_MS) return Do.WAIT
        return attempt(now, if (up) Do.FOCUS else Do.CLICK)
    }

    private fun attempt(now: Long, d: Do): Do {
        if (tries >= TRIES) return Do.STOP
        tries++; triedAt = now; goneAt = NOT
        return d
    }
}

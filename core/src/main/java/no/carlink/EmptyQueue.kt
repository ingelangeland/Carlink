package no.carlink

/**
 * Tom kø i YouTube Music ved bilstart (PLAN 2.1æ): når skal den faste lista eieren har valgt, startes? Rene regler uten Android; [LocalResume]
 * spør [step] hvert halve sekund og gjør det den svarer. [Do.AS_BEFORE] = alt som før, og det er svaret helt til køen er bekreftet tom.
 *
 * Bekreftet tom = YouTube Music har selv skrevet «queue was empty» to ganger, som svar på hver sin play. Linjer som sto der før vi ba om noe
 * ([before]), teller aldri. Laster den noe, begynner tellingen på nytt. Alt kalles på hovedtråden.
 */
class EmptyQueue(private val say: (String) -> Unit) {
    enum class Do {
        AS_BEFORE, /** Spør en gang til, så svaret kan bekreftes. */ PLAY_AGAIN,
        /** Send lista til appen ([sent] etterpå). */ SEND, /** Appen har ingen økt: vekk den med play-knappen. */ WAKE,
        /** Ingenting nå. */ WAIT, /** Åpne lista skjult bak CarLink. */ OPEN, /** Ferdig uten lyd, eller eieren har tatt over. */ STOP
    }
    private enum class At { LOOKING, EMPTY, SENT, OPENED, OFF }

    companion object {
        /** Så lenge ventes det på at appen får en økt før lista åpnes i stedet. */
        const val SESSION_MS = 10_000L
        /** Så lenge får lista på å begynne å spille før den åpnes. */
        const val START_MS = 5_000L
        /** Så lenge prøves det i alt etter at køen er bekreftet tom. */
        const val ALL_MS = 25_000L
        private const val AGAIN_MS = 2_000L

        /** Lista som gjelder: den valgte, så lenge den fortsatt er i Favorites. Null = «Do nothing». */
        fun chosen(id: String?, favorites: List<String>): String? = id?.takeIf { it in favorites }

        fun empties(log: String): Set<String> = log.lineSequence().filter { "queue was empty" in it }.map { it.trim() }.toSet()
    }

    private var at = At.LOOKING
    private var old: Set<String>? = null
    private var first: Set<String>? = null
    private var playsAtFirst = 0
    private var plays = 0
    private var lastPlay = 0L
    private var emptyAt = 0L
    private var sentAt = 0L
    private var lastWake = 0L
    private var saidOffline = false

    /** Venter på det andre svaret (da må nettet også sjekkes). */
    val doubting get() = at == At.LOOKING && first != null
    /** Lista er sendt eller åpnet: spiller det nå, er det den. */
    val started get() = at == At.SENT || at == At.OPENED
    /** Trengs flere svar fra appen? */
    val reading get() = at == At.LOOKING || at == At.EMPTY

    /** Systemloggen før den første play i dette forsøket. */
    fun before(log: String) { old = old.orEmpty() + empties(log) }
    /** CarLink har bedt appen spille. */
    fun played(now: Long) { plays++; lastPlay = now }

    /** Det appen har skrevet til nå, og om nettet er bekreftet. */
    fun read(log: String, online: Boolean, now: Long) {
        if (!reading) return
        val seen = empties(log)
        val o = old ?: run { old = seen; return }          // fikk aldri lest den før play: det som står der nå, regnes som gammelt
        val fresh = seen - o
        when (PlayerState.read(log)) {
            PlayerState.Now.WORKING -> {
                if (first != null) say(if (at == At.EMPTY) "empty queue: it is loading after all – leaving it alone" else "empty queue: it is loading now – counting again")
                old = o + fresh; first = null; at = At.LOOKING
            }
            PlayerState.Now.EMPTY -> {
                if (at == At.EMPTY || fresh.isEmpty()) return
                val f = first
                if (f == null) { first = fresh; playsAtFirst = plays; say("empty queue: seen once – asking again before anything is started") }
                else if ((fresh - f).isNotEmpty() && plays > playsAtFirst) {
                    if (online) { at = At.EMPTY; emptyAt = now; say("empty queue: confirmed (two answers, internet is up) – starting your list") }
                    else if (!saidOffline) { saidOffline = true; say("empty queue: seen twice, but the internet is not confirmed – not starting the list yet") }
                }
            }
            PlayerState.Now.UNKNOWN -> {}
        }
    }

    /**
     * [pressed]: eieren har selv styrt musikken siden forsøket begynte. [busy]: det er lyd, eller en samtale. [session]: appen tar imot. [canOpen]:
     * ingen bruker skjermen. [quiet]: de vanlige play-forsøkene er over.
     */
    fun step(now: Long, pressed: Boolean, busy: Boolean, session: Boolean, canOpen: Boolean, quiet: Boolean): Do {
        if (at == At.OFF) return Do.AS_BEFORE
        if (pressed) {
            val was = at; at = At.OFF
            if (was != At.LOOKING || first != null) say("empty queue: you are using the music yourself – CarLink leaves it to you")
            return if (was == At.SENT || was == At.OPENED) Do.STOP else Do.AS_BEFORE
        }
        if (at == At.LOOKING) return if (first != null && quiet && !busy && now - lastPlay >= AGAIN_MS) Do.PLAY_AGAIN else Do.AS_BEFORE
        if (now - emptyAt > ALL_MS) { say("empty queue: the list did not start – giving up"); return Do.STOP }
        if (busy) return Do.WAIT
        return when (at) {
            At.EMPTY -> when {
                session -> Do.SEND
                now - emptyAt > SESSION_MS -> if (canOpen) open() else Do.WAIT
                now - lastWake >= AGAIN_MS -> { lastWake = now; Do.WAKE }
                else -> Do.WAIT
            }
            At.SENT -> if (now - sentAt > START_MS && canOpen) open() else Do.WAIT
            else -> Do.WAIT
        }
    }

    private fun open(): Do { at = At.OPENED; say("empty queue: nothing yet – opening the list hidden behind CarLink"); return Do.OPEN }

    /** Svaret på [Do.SEND]: tok appen imot lista? */
    fun sent(ok: Boolean, now: Long) { if (ok && at == At.EMPTY) { at = At.SENT; sentAt = now; say("empty queue: your list is sent to YouTube Music") } }

    /** Er lista alt startet siden bilen ble slått på? [mark] = oppstarten av skjermen den ble startet i, [boot] = denne. */
    object Once {
        const val KEY = "emptyListBoot"
        /** Merket gjelder ikke lenger når bilen har vært av, skjermen har startet på nytt, eller CarLink har vært borte lenge. */
        fun forget(mark: Int, boot: Int, carOff: Boolean, awayMs: Long) = mark != Int.MIN_VALUE && (carOff || mark != boot || awayMs !in 0..PauseMemory.MAX_GAP_MS)
    }
}

package no.carlink

/**
 * Rulleknappene: ett sveip om gangen, uten Android – testet i ScrollQueueTest.
 *
 * Hvert trykk er et sveip på ~220 ms. Trykket eieren raskere, startet et nytt sveip oppå det som gikk; Android avbrøt det første, og lista
 * sto stille (bilen 23. desember 2026 13:41:36: seks trykk på ett sekund, ingen bevegelse. 48 av 79 trykk kom for tett). Nå får sveipet
 * gjøre seg ferdig, og høyst ett trykk venter – så lista aldri ruller mer enn ett sveip videre etter siste trykk.
 * Bare på skjermtråden.
 */
class ScrollQueue(private val stuckMs: Long = STUCK_MS) {
    /** Et sveip: retning, hvor stor del av skjermen, og om det kommer fra holdt knapp. */
    data class Swipe(val up: Boolean, val share: Float, val hold: Boolean = false)

    /** Nummeret på sveipet som går. Et svar for et eldre sveip (se [ask], svaret uteble) telles ikke. */
    var id = 0; private set

    private var running = false
    private var startedAt = 0L
    private var waiting: Swipe? = null
    // Til loggen, for én sammenhengende rulling
    var asked = 0; private set
    var sent = 0; private set
    var interrupted = 0; private set

    /** Et trykk (eller et holde-steg). Gir sveipet som skal sendes nå, eller null når det må vente. */
    fun ask(s: Swipe, now: Long): Swipe? {
        asked++
        // Svaret fra Android uteble: ikke la rullingen stå fast
        if (running && now - startedAt < stuckMs) { waiting = s; return null }
        waiting = null
        return start(s, now)
    }

    /**
     * Android er ferdig med sveip nummer [of]. Gir det neste, hvis et trykk ventet. Ble sveipet avbrutt, tok noe annet over – et trykk
     * med stikka eller et drag. Da sendes ikke det som ventet: det ville avbrutt trykket.
     */
    fun finished(ok: Boolean, now: Long, of: Int = id): Swipe? {
        if (of != id || !running) return null
        if (!ok) interrupted++
        running = false
        val next = waiting; waiting = null
        return if (ok && next != null) start(next, now) else null
    }

    /** Knappen er sluppet: et holde-steg som venter, skal ikke rulle videre. */
    fun released() { if (waiting?.hold == true) waiting = null }

    /** Er rullingen over? Da kan den oppsummeres i loggen. */
    fun idle() = !running && waiting == null
    fun summary(): String? = (if (asked >= 3 || interrupted > 0) "$asked presses, $sent swipes, $interrupted interrupted" else null)
        .also { asked = 0; sent = 0; interrupted = 0 }

    private fun start(s: Swipe, now: Long): Swipe { running = true; id++; startedAt = now; sent++; return s }

    companion object { const val STUCK_MS = 700L }
}

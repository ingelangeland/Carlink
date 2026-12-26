package no.carlink

/**
 * Husker at eieren selv har satt musikken på pause, når CarLink starter på nytt mens bilen er på (PLAN 2.1ø).
 * Gjelder bare en omstart av appen: etter at bilen har vært av, eller skjermen har startet på nytt, er alt som før.
 */
object PauseMemory {
    /** Så lenge må pausen ha vart før den huskes: bilskjermens egen pause når bilen slås av, er kortere. */
    const val MIN_PAUSE_MS = 10_000L
    /** Merket skrives hvert 15. sekund. Er det eldre enn dette, var det ikke bare en omstart av appen. */
    const val MAX_GAP_MS = 90_000L

    /** Når pausen begynte og når CarLink sist så at den varte (oppetid), og hvilken oppstart av skjermen det gjelder. */
    data class Mark(val pausedAt: Long, val seenAt: Long, val boot: Int)

    /** Pauset i det bilen ble slått av (eller telefonen falt ut): da var det bilskjermen, ikke eieren. [carOffAt] 0 = ikke skjedd. */
    fun atCarOff(pausedAt: Long, carOffAt: Long) = carOffAt > 0 && pausedAt in carOffAt - 5_000..carOffAt + 60_000

    /** Merket som skal lagres nå, eller null når det ikke er eierens egen pause (da skal et gammelt merke bort). */
    fun mark(playing: Boolean, pausedAt: Long, byCar: Boolean, carOff: Boolean, now: Long, boot: Int): Mark? =
        if (playing || pausedAt <= 0 || byCar || carOff || now - pausedAt < MIN_PAUSE_MS) null else Mark(pausedAt, now, boot)

    /** Gjelder merket fortsatt når CarLink starter? */
    fun stillPaused(m: Mark?, carWasOff: Boolean, now: Long, boot: Int): Boolean =
        m != null && !carWasOff && m.boot == boot && m.pausedAt > 0 && m.seenAt >= m.pausedAt && now - m.seenAt in 0..MAX_GAP_MS
}

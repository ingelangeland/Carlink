package no.carlink

/**
 * Navigerte Google Maps på skjermen da bilen ble slått av, skal kartsiden fram igjen ved neste start (PLAN 2.66). Maps husker ruten selv: CarLink vet
 * aldri hvor den går, og kan derfor ikke åpne feil rute. Eieren trykker Start. Rene regler uten Android. Alle tider er elapsedRealtime, som ikke
 * påvirkes av at klokka er feil; den begynner på nytt når skjermen starter på nytt, derfor [Mark.boot].
 */
object RouteBack {
    /** Når bilen ble slått av mens Maps navigerte, og hvilken oppstart av skjermen det gjelder. */
    data class Mark(val at: Long, val boot: Int) { fun write() = "$at $boot" }
    fun read(s: String?): Mark? = s?.split(' ')?.takeIf { it.size == 2 }?.let { (a, b) -> Mark(a.toLongOrNull() ?: return null, b.toIntOrNull() ?: return null) }

    /** En lunsj eller en handletur. Etter det er det oftere en ny tur. */
    const val MAX_OFF_MS = 2 * 3_600_000L
    /** Er ikke alt klart innen dette, blir det med det. */
    const val GIVE_UP_MS = 60_000L
    /** Så lenge venter kartet på musikken. Spiller den ikke da, var den satt på pause. */
    const val MUSIC_MS = 20_000L
    const val PLAYED_MS = 2_000L

    /** Bilen slås av. Bare den første meldingen teller ([off]: den er alt kjent): ved oppvåkningen fjernes varselet fra Maps, og det er ikke eieren som avslutter. */
    fun carOff(old: Mark?, off: Boolean, navigating: Boolean, now: Long, boot: Int): Mark? = if (off || !navigating) old else Mark(now, boot)

    /** Slik er det nå. [userAt]: sist eieren trykket. [playedMs]: så lenge musikken har spilt, -1 = står stille. [front]: CarLink vises. [map]: kartsiden vises alt. */
    data class Now(val now: Long, val boot: Int, val onAt: Long, val userAt: Long, val playedMs: Long, val intro: Boolean, val front: Boolean, val reversing: Boolean, val call: Boolean,
        val navigating: Boolean, val map: Boolean)

    sealed class Do { object Wait : Do(); object Open : Do(); data class Drop(val why: String) : Do() }

    /** Etter at bilen er slått på. Alt annet enn [Do.Wait] er siste ord: merket brukes høyst én gang. */
    fun step(m: Mark, n: Now): Do = when {
        m.boot != n.boot || n.boot < 0 || n.onAt < m.at -> Do.Drop("the screen has been restarted")
        n.onAt - m.at > MAX_OFF_MS -> Do.Drop("the car was off for more than ${MAX_OFF_MS / 3_600_000} hours")
        n.userAt > n.onAt -> Do.Drop("the screen is in use")
        n.now - n.onAt > GIVE_UP_MS -> Do.Drop("not everything was ready within ${GIVE_UP_MS / 1000} s")
        n.intro || !n.front || n.reversing || n.call -> Do.Wait
        n.playedMs < PLAYED_MS && n.now - n.onAt < MUSIC_MS -> Do.Wait
        // Først nå: rett etter oppvåkningen kan varselet fra før bilen ble slått av, fortsatt stå der
        n.navigating -> Do.Drop("Google Maps already navigates")
        n.map -> Do.Drop("the map page is already open")
        else -> Do.Open
    }
}

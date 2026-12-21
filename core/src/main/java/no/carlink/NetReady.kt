package no.carlink

/**
 * Når kan musikken startes? Android på skjermen melder «internett er klart» opptil 30–80 s for sent (logg 22. desember 2026: nettjenesten
 * står fast mens den lagrer advarsler om databruk), selv om nettet virker. CarLink prøver derfor nettet selv også:
 *  - Android sier klart (eller 2 min er gått): alle forsøkene, som før ([Do.GO]).
 *  - Bare CarLinks egen prøve er god: kun et forsiktig «play» hvert 3. s ([Do.EARLY]) – aldri «neste», «spill noe» eller åpning av
 *    appen, for det kunne byttet ut køen mens appen bare venter på nettjenesten.
 *  - Spiller det allerede: ferdig ([Do.GO]; [LocalResume] ser at det spiller og rydder), så en pause du trykker etterpå, får stå.
 * Ren logikk, testet i NetReadyTest.
 */
object NetReady {
    enum class Do { WAIT, EARLY, GO }
    const val MAX_MS = 120_000L
    const val EARLY_EVERY_MS = 3_000L

    /** [waited] ms siden ventingen begynte, [sinceEarly] ms siden forrige forsiktige play, [early] = minst ett er sendt. */
    fun next(waited: Long, minWait: Long, android: Boolean, own: Boolean, playing: Boolean, early: Boolean, sinceEarly: Long): Do = when {
        waited > MAX_MS -> Do.GO
        waited < minWait -> Do.WAIT
        android || early && playing -> Do.GO
        own && !playing && sinceEarly >= EARLY_EVERY_MS -> Do.EARLY
        else -> Do.WAIT
    }
}

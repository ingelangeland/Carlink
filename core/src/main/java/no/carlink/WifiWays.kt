package no.carlink

/**
 * Læring for Wi-Fi-oppstart: noen faste måter å finne og koble til telefonens hotspot på. CarLink prøver hver av dem
 * et par ganger, måler hvor lang tid det tok, og bruker så den raskeste – men prøver en annen igjen hver åttende gang,
 * i tilfelle noe har endret seg. Rene regler uten Android, så de kan testes automatisk.
 */
enum class WifiWay(val key: String, val label: String) {
    CALM("calm", "search every 2 s, ask after 5 s"),
    SEEN("seen", "search often, ask when the hotspot is seen"),
    TIMED("timed", "search often, ask when the hotspot usually comes"),
    ATONCE("atonce", "ask at once, then every 5 s");

    /** Millisekunder mellom hvert raske søk. */
    val lookEvery get() = when (this) { CALM -> 2000L; SEEN, TIMED -> 1200L; ATONCE -> 2500L }
    /** Når CarLink første gang ber om tilkobling selv om hotspoten ikke er sett (fra Wi-Fi-oppstarten startet). */
    fun firstAsk(usual: Long?) = when (this) {
        CALM -> 5000L; SEEN -> 16_000L; ATONCE -> 0L
        TIMED -> ((usual ?: 14_000L) - 2500).coerceIn(4000, 16_000)
    }
    val askEvery get() = when (this) { CALM, SEEN -> 8000L; TIMED -> 4000L; ATONCE -> 5000L }
}

object WifiWays {
    const val KEEP = 5                    // så mange målinger huskes per måte
    private const val TRIES = 2           // så mange ganger prøves hver måte før den raskeste velges
    private const val SLOWEST = 40_000L   // lengre enn dette er noe annet (telefonen var ikke med, hotspot av …)

    fun median(l: List<Long>): Long? = if (l.isEmpty()) null else l.sorted().let { s -> if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2 }

    /** Hvilken måte som skal brukes nå. [results]: målte tider per måte. [turns]: antall oppstarter målt hittil. */
    fun choose(results: Map<WifiWay, List<Long>>, turns: Int): WifiWay {
        fun n(w: WifiWay) = results[w].orEmpty().size
        WifiWay.entries.filter { n(it) < TRIES }.minByOrNull { n(it) }?.let { return it }
        val ranked = WifiWay.entries.sortedBy { median(results[it].orEmpty()) }
        // Hver åttende gang: prøv en av de andre på nytt, etter tur
        return if (turns % 8 == 7) ranked[1 + (turns / 8) % (ranked.size - 1)] else ranked.first()
    }

    /** Legg til en måling. Urimelige tider telles ikke (null). */
    fun add(results: Map<WifiWay, List<Long>>, way: WifiWay, ms: Long): Map<WifiWay, List<Long>>? =
        if (ms !in 1000..SLOWEST) null else results + (way to (results[way].orEmpty() + ms).takeLast(KEEP))

    /** Når hotspoten vanligvis er klar (median av alle målinger). */
    fun usual(results: Map<WifiWay, List<Long>>): Long? = median(results.values.flatten())

    fun encode(results: Map<WifiWay, List<Long>>) = results.entries.joinToString(";") { (w, l) -> w.key + "=" + l.joinToString(",") }
    fun decode(s: String): Map<WifiWay, List<Long>> = s.split(';').mapNotNull { p ->
        val w = WifiWay.entries.firstOrNull { it.key == p.substringBefore('=') } ?: return@mapNotNull null
        w to p.substringAfter('=', "").split(',').mapNotNull { it.toLongOrNull() }
    }.toMap()
}

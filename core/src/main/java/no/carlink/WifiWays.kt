package no.carlink

/**
 * To måter å finne og koble til telefonens hotspot på når skjermen våkner. Rene regler uten Android, så de kan testes automatisk.
 *
 * Før 3.5.2 byttet CarLink på fire måter og lærte hvilken som var raskest. To av dem ba Android koble til før hotspoten var sett. Da
 * leter Android selv i 4–5 s, og de raske søkene slipper ikke til imens: 16 s i stedet for 7 (bilen 22. desember 2026).
 */
enum class WifiWay(val key: String, val label: String) {
    CALM("calm", "search every 2 s, ask after 5 s"),
    SEEN("seen", "search often, ask when the hotspot is seen");

    /** Millisekunder mellom hvert raske søk. */
    val lookEvery get() = when (this) { CALM -> 2000L; SEEN -> 1200L }
    /** Når CarLink første gang ber om tilkobling selv om hotspoten ikke er sett (fra Wi-Fi-oppstarten startet). */
    val firstAsk get() = when (this) { CALM -> 5000L; SEEN -> 16_000L }
    val askEvery get() = 8000L
}

object WifiWays {
    const val KEEP = 5                    // så mange målinger huskes per måte
    private const val SLOWEST = 40_000L   // lengre enn dette er noe annet (telefonen var ikke med, hotspot av …)

    fun median(l: List<Long>): Long? = if (l.isEmpty()) null else l.sorted().let { s -> if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2 }

    /** Legg til en måling. Urimelige tider telles ikke (null). */
    fun add(results: Map<WifiWay, List<Long>>, way: WifiWay, ms: Long): Map<WifiWay, List<Long>>? =
        if (ms !in 1000..SLOWEST) null else results + (way to (results[way].orEmpty() + ms).takeLast(KEEP))

    fun encode(results: Map<WifiWay, List<Long>>) = results.entries.joinToString(";") { (w, l) -> w.key + "=" + l.joinToString(",") }
    /** Måter som ikke finnes lenger (målt av eldre versjoner), hoppes over. */
    fun decode(s: String): Map<WifiWay, List<Long>> = s.split(';').mapNotNull { p ->
        val w = WifiWay.entries.firstOrNull { it.key == p.substringBefore('=') } ?: return@mapNotNull null
        w to p.substringAfter('=', "").split(',').mapNotNull { it.toLongOrNull() }
    }.toMap()
}

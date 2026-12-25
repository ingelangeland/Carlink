package no.carlink

/**
 * Hva musa står på i Showroom, og om prikken skal være liten der. Prikken følger alltid [now]: er det den sto på borte, dekket eller byttet, er
 * den vanlig igjen med en gang. [lit] = slå veksten av eller på, [slim] = er dette et lite ikon. Ingenting gjøres når ingenting er endret.
 */
class HoverNow<T : Any>(private val slim: (T) -> Boolean, private val lit: (T, Boolean) -> Unit) {
    var now: T? = null; private set
    /** Prikken som skal ha beskjed. En ny prikk får vite det som gjelder nå. */
    var dot: ((Boolean) -> Unit)? = null
        set(d) { field = d; tell() }

    fun set(h: T?) {
        if (h === now) return
        now?.let { lit(it, false) }
        now = h
        h?.let { lit(it, true) }
        tell()
    }

    /** [h] er borte. Var det en annen musa sto på, skjer ingenting. */
    fun gone(h: T): Boolean { if (now !== h) return false; set(null); return true }

    private fun tell() { dot?.invoke(now?.let(slim) == true) }
}

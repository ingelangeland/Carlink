package no.carlink

import kotlin.math.abs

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

/**
 * Når musa går fort, velger den ingen knapp, og velger den samme igjen når den bremser. Uten dette slapp det prikken sto på, og vokste på nytt
 * flere ganger på én tur over (eieren, 25. desember: klokken). Det som alt har vokst, står derfor så lenge prikken er inne på flaten og går.
 * Magneten tar også knappen like før prikken er framme: derfor står den i [GRACE_MS] uansett, til prikken er inne eller forbi.
 * Ingenting nytt vokser i fart. Står prikken stille uten at musa har valgt noe, er det ingen knapp der (et vindu ligger over, eller musa hviler).
 */
class HoverKeep {
    private companion object { const val STILL_MS = 150L; const val GRACE_MS = 100L; const val MOVED = 2f }
    private var x = 0f
    private var y = 0f
    private var at = 0L
    private var chosenAt = 0L

    /** Musa har valgt en knapp, og prikken er her. */
    fun chosen(now: Long, x: Float, y: Float) { moved(now, x, y); chosenAt = now }
    private fun moved(now: Long, x: Float, y: Float) { this.x = x; this.y = y; at = now }

    /** Musa har ikke valgt noe. Skal det prikken sto på, stå? [inside] = prikken er inne på flaten til det. */
    fun keep(now: Long, x: Float, y: Float, inside: Boolean): Boolean {
        if (abs(x - this.x) > MOVED || abs(y - this.y) > MOVED) moved(now, x, y)
        return now - chosenAt < GRACE_MS || inside && now - at < STILL_MS
    }
}

/** Vet musa hvor knappene står nå? Den henter plassene bare mens den går, og de kan ha flyttet seg siden hentingen begynte. */
class HoverList {
    private var movedAt = 0L
    private var askedAt = -1L
    fun moved(now: Long) { movedAt = now }
    /** Musa har fått plassene. Det gjelder da den spurte, ikke da svaret kom. */
    fun listed(asked: Long) { askedAt = asked }
    val old get() = askedAt <= movedAt
}

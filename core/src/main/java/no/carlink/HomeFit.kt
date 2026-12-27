package no.carlink

/**
 * Plassen på hjemmeskjermen når teksten eller skiltet er stort: hvor mye mindre noe må være for ikke å gå inn i det ved siden av. Er det plass, er
 * svaret alltid 1, og ingenting endres. Bare regning – ingenting fra Android. Alle mål er i samme enhet (piksler på skjermen, dp i testene).
 */
object HomeFit {
    /** Minste størrelse på telefonstatusen og klokka, som andel av den vanlige. */
    const val TEXT = 0.7f; const val CLOCK = 0.6f
    /** Det samme for fart, spenning og vær, målt mot «Normal» i Battery and weather size: en større en kan bli like mye mindre som den trenger. */
    const val STATUS = 0.66f

    /** Hvor stor det som trenger [need], kan være i [room]. [fixed] = det av [need] som ikke blir mindre (luft og mellomrom). Aldri under [least]. */
    fun scale(need: Float, room: Float, least: Float, fixed: Float = 0f): Float {
        if (need <= room || need <= fixed) return 1f
        return ((room - fixed) / (need - fixed)).coerceIn(least, 1f)
    }

    /** Så mange rader favoritter, og fra toppen av én rad til den neste. */
    class Rows(val rows: Int, val pitch: Int)

    /**
     * [count] favoritter i høyden [room], høyst [cols] i bredden. En rad er [full] høy. Får ikke alle plass, står radene tettere, men aldri tettere enn
     * [least] – og bare når det gjør at alle synes.
     */
    fun rows(count: Int, cols: Int, room: Int, full: Int, least: Int): Rows {
        val now = (room / full).coerceAtLeast(1)
        val want = (count + cols - 1) / cols
        return if (now < want && room / want >= least) Rows(want, room / want) else Rows(now, full)
    }

    /**
     * Skiltet over favorittene: [chosen] = valgt størrelse. Mangler det [short] i høyden for at alle favorittene skal synes, og er det høyst en tidel
     * (litt avrundet) av skiltet, blir skiltet så mye mindre. [per] = høyden på skiltet når størrelsen er 1. Hjelper det ikke, blir det som valgt.
     */
    fun sign(chosen: Float, short: Float, per: Float): Float {
        if (short <= 0f) return chosen
        val s = chosen - short / per
        return if (s >= chosen * SIGN) s else chosen
    }
    private const val SIGN = 0.88f

    /** Går en boks som slutter [right] og begynner [top], inn i hjørnet øverst til høyre ([wide] bredt og [deep] dypt) i en flate som er [column] bred? */
    fun meets(right: Int, top: Int, column: Int, wide: Int, deep: Int) = wide > 0 && right > column - wide && top < deep
}

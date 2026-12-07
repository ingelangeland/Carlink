package no.carlink

/**
 * Reglene for fartsgrense og tunnel – rene regler uten Android, så de kan testes automatisk
 * (også ved å spille av kjøreturer fra loggene).
 *
 * Inndata hver gang en posisjon kommer (og ellers annethvert sekund): om GPS-en er god, treff på
 * fartsgrense- og tunnellinjer her og litt foran bilen, farten og bilens lys.
 */
class SpeedLimitLogic {
    /** [limit] = null: ukjent. [sure] = false: vises grå (usikker veg eller gammel verdi). */
    data class Out(val limit: Int?, val sure: Boolean)

    private var shown: Int? = null
    private var sure = false
    private var pending: Int? = null
    private var pendingCount = 0
    private var lastGoodAt = Long.MIN_VALUE / 2

    /**
     * [candidates]: treff på fartsgrenselinjer, best først. [gpsOk]: fersk og presis posisjon.
     * [inTunnel]: i tunnel beholdes siste fartsgrense (GPS-en forsvinner der).
     */
    fun update(now: Long, gpsOk: Boolean, candidates: List<RoadGeo.Match>, inTunnel: Boolean): Out {
        if (!gpsOk) {
            // I tunnel: fartsgrensen ved innkjøringen gjelder som regel hele veien (opptil 30 min)
            if (inTunnel && shown != null && now - lastGoodAt < 30 * 60_000L) return Out(shown, sure)
            if (now - lastGoodAt > 20_000) { shown = null; sure = false }
            else sure = false
            return Out(shown, sure)
        }
        val best = candidates.firstOrNull()
        if (best == null) {
            // Ingen veg i nærheten (privat veg, parkeringsplass …): behold en liten stund, grå
            if (now - lastGoodAt > 20_000) { shown = null; sure = false } else sure = false
            return Out(shown, sure)
        }
        lastGoodAt = now
        val v = best.line.value
        // To ulike veger nesten like nær (kryss, parallelle veger): usikker
        val rival = candidates.drop(1).firstOrNull { it.line.value != v && it.score - best.score < 6.0 }
        val strong = best.dist <= 10.0 && best.headingDiff <= 20.0 && rival == null
        if (v == shown) { pending = null; pendingCount = 0; sure = rival == null; return Out(shown, sure) }
        if (pending == v) pendingCount++ else { pending = v; pendingCount = 1 }
        // Ny fartsgrense: med en gang hvis treffet er sterkt, ellers etter to like treff på rad
        if (strong || pendingCount >= 2 || shown == null) {
            shown = v; sure = rival == null && (strong || pendingCount >= 2); pending = null; pendingCount = 0
        }
        return Out(shown, sure)
    }
}

class TunnelLogic {
    data class Out(val inTunnel: Boolean, val changed: Boolean, val reason: String)

    private var inTunnel = false
    private var since = 0L
    private var lastNearTunnelAt = Long.MIN_VALUE / 2
    private var lastGoodAt = Long.MIN_VALUE / 2
    private var lastSpeed = 0.0
    private var lastSpeedAt = Long.MIN_VALUE / 2
    private var outsideCount = 0
    private var tunnelName = ""

    /**
     * [gpsOk]: fersk og presis posisjon. [here]: treff på tunnellinje der bilen er. [ahead]: treff
     * på tunnellinje 3 s foran bilen (demp litt før innkjøringen). [speed] i m/s (null = ukjent).
     * [hasRoadData]: vegdata for området er lastet. [lights]: bilens lys er på.
     */
    fun update(now: Long, gpsOk: Boolean, here: RoadGeo.Match?, ahead: RoadGeo.Match?, speed: Double?,
               hasRoadData: Boolean, lights: Boolean): Out {
        if (speed != null && gpsOk) { lastSpeed = speed; lastSpeedAt = now }
        if (gpsOk) lastGoodAt = now
        val near = here ?: ahead
        if (gpsOk && near != null && near.dist <= 300) lastNearTunnelAt = now

        val want: Boolean
        val why: String
        when {
            // GPS i orden og bilen er på en tunnel, eller kjører inn i en om et øyeblikk
            gpsOk && here != null && here.dist <= 20 -> { want = true; why = "in tunnel ${name(here)}"; outsideCount = 0 }
            gpsOk && ahead != null && ahead.dist <= 20 && (speed ?: 0.0) > 3 -> { want = true; why = "entering tunnel ${name(ahead)}"; outsideCount = 0 }
            // GPS borte like ved en kjent tunnel: vi er inne i den
            !gpsOk && (inTunnel || now - lastNearTunnelAt < 30_000) -> {
                val long = now - since > 30 * 60_000L && inTunnel
                want = !long; why = if (long) "GPS lost for 30 min – giving up tunnel" else "GPS lost near a tunnel"
            }
            // Reserve: tunnelen mangler i vegdata, men GPS-en forsvant i fart med lysene på
            !gpsOk && lights && now - lastSpeedAt < 15_000 && lastSpeed > 20 / 3.6 ->
                { want = true; why = "GPS lost while driving with lights on" + if (hasRoadData) " (tunnel not in road data?)" else "" }
            !gpsOk && inTunnel && now - since < 10 * 60_000L -> { want = true; why = "GPS still lost" }
            gpsOk && inTunnel -> {
                // Ute av tunnelen: to gode posisjoner på rad uten tunnel
                outsideCount++
                want = outsideCount < 2; why = if (want) "leaving tunnel?" else "out of the tunnel"
            }
            else -> { want = false; why = "no tunnel" }
        }
        val changed = want != inTunnel
        if (changed) { inTunnel = want; since = now; if (want) tunnelName = (here ?: ahead)?.line?.name.orEmpty() }
        return Out(inTunnel, changed, why)
    }

    private fun name(m: RoadGeo.Match) = m.line.name.ifBlank { "(no name)" }.let { "«$it»" }
}

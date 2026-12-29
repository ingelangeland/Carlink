package no.carlink

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

/**
 * Retningen som gis til Google Maps og andre apper på skjermen (PLAN 2.70). Telefonen oppgir retningen den beveger seg i: når bilen rygger, er det bakover, og når
 * den står, mangler den. Da snudde kartet seg etter R. Målt i bilen 22.–28. desember 2026: 140–177° feil under rygging, og ingen retning i 520 av 534 posisjoner i ro.
 * Her beholdes den siste sikre retningen fremover til bilen kjører fremover igjen. Aldri en utregnet retning: finnes ingen å beholde, er alt som uten regelen.
 * Bytter appene til skjermens egen GPS og tilbake ([GpsHandover]), følger regelen telefonen hele tiden. Det som er husket, gjelder da som ellers.
 * Uten Android. Tidene er elapsedRealtime.
 */
class HeldBearing(private val say: (String) -> Unit = {}) {
    /** [accuracy]: hvor mye retningen kan være feil, i grader. [bearing] null = oppgis ikke. */
    data class Out(val bearing: Float?, val accuracy: Float)

    private class Sure(val bearing: Float, val at: Long)
    private var sure: Sure? = null
    private var last: Hub.Loc? = null
    private var lastAt = 0L
    /** Så lenge har både posisjonene og R vært kjent uten opphold. */
    private var since = 0L
    private var inR = false
    /** Ute av R, men ikke sett kjøre fremover ennå. */
    private var afterR = false
    private var outAt = 0L
    /** Retningen telefonen sist oppga mens bilen rygget. */
    private var backwards: Float? = null
    private var held: String? = null

    /** [reverse]: står bilen i R? null = ikke kjent, da er alt som uten regelen. */
    @Synchronized fun next(l: Hub.Loc, reverse: Boolean?, now: Long): Out {
        val own = if (l.hasBearing) l.bearing else null
        // Unøyaktig (f.eks. bare nettet, i en tunnel): farten 0 betyr ikke at bilen står
        if (reverse == null || l.accuracy > MAX_ACCURACY) {
            if (reverse == null) { sure = null; last = null; inR = false; afterR = false }
            return out(own, null)
        }
        val before = last
        // Bilen er flyttet uten at noen så det: da kan den ha svingt
        if (before != null && (now - lastAt > GAP_MS || own == null && metres(before, l) > JUMP_M)) { sure = null; afterR = false }
        if (before == null || now - lastAt > GAP_MS) since = now
        if (reverse && !inR) {
            // CarLink har nettopp startet, og bilen er alt i fart når R blir kjent: da kan den ha rygget hele tiden, og det som er husket, være bakover
            if (now - since < NEW_MS && maxOf(before?.speed ?: 0f, l.speed) >= SURE_MS) sure = null
            backwards = null
        }
        if (!reverse && inR) { afterR = true; outAt = now }
        inR = reverse; last = l; lastAt = now
        if (reverse && own != null && l.speed >= MOVING_MS) backwards = own

        val fast = own != null && l.speed >= SURE_MS
        if (afterR && fast && forwards(own!!, now)) afterR = false
        if (!reverse && !afterR && fast) sure = Sure(own!!, now)
        val s = sure?.takeIf { now - it.at <= MAX_AGE_MS }
        return when {
            s == null -> out(own, null)
            reverse -> out(s.bearing, "the car is in reverse", REVERSE_ACCURACY)
            afterR -> out(s.bearing, "the car is in reverse", REVERSE_ACCURACY)          // samme holding, til bilen kjører fremover
            own == null || l.speed < MOVING_MS -> out(s.bearing, "the car stands still", STILL_ACCURACY)
            else -> out(own, null)
        }
    }

    /** Telefonen kan henge etter og fortsatt oppgi retningen bakover rett etter R. Nesen peker motsatt vei av den. */
    private fun forwards(own: Float, now: Long): Boolean = backwards?.let { apart(own, it) >= 90f } ?: true || now - outAt >= LAG_MS

    private fun out(b: Float?, why: String?, accuracy: Float = PHONE_ACCURACY): Out {
        if (why != held) { say(if (why != null) "direction to the map: held – $why" else "direction to the map: the phone's again"); held = why }
        return Out(b, accuracy)
    }

    /**
     * Rygger bilen, slik [next] skal ha det? Kameraprogrammet sier «ute» lenge etter giret (28. desember 2026 22:24: 3,2 s etter D). Kjørte bilen alt fremover,
     * ble den retningen husket som bakover, og kartet sto 6 s feil. Sier giret D, er det slutt med en gang. Kalles fra flere tråder.
     */
    class Backing {
        @Volatile private var inD = false
        /** Hver girmelding. 0 = ukjent. */
        fun gear(g: Int) { inD = g == CarFrames.GEAR_D }
        /** Kameraprogrammet melder ny rygging: en D fra før det gjelder ikke lenger, også om meldingen om R falt bort. */
        fun camera() { inD = false }
        /** [known]: kameraprogrammet eller bilen sier R. */
        fun now(known: Boolean): Boolean = known && !inD
    }

    companion object {
        /** Fra denne farten (5,4 km/t) var telefonens retning høyst 10° feil (bare 8 målinger); under kunne den være helt feil. */
        const val SURE_MS = 1.5f
        /** Under dette står bilen (samme grense som i målingen: 0,5 m/s og mer hadde alltid en retning). */
        const val MOVING_MS = 0.5f
        /** Bommer, ferjekø og rygging på en trang plass. Eldre enn det kan bilen være snudd uten at det er sett. */
        const val MAX_AGE_MS = 10 * 60_000L
        /** Uten posisjoner så lenge: telefonen eller bilen har vært borte. Posisjonene kommer hvert sekund. */
        const val GAP_MS = 60_000L
        const val NEW_MS = 30_000L
        const val JUMP_M = 50.0
        const val LAG_MS = 5_000L
        /** Samme grense som når den blandede posisjonen brukes. */
        const val MAX_ACCURACY = 40f
        const val PHONE_ACCURACY = 10f
        const val STILL_ACCURACY = 20f
        const val REVERSE_ACCURACY = 45f

        private fun apart(a: Float, b: Float): Float = abs((a - b + 540f) % 360f - 180f)
        private fun metres(a: Hub.Loc, b: Hub.Loc): Double = hypot((b.lat - a.lat) * 111_320, (b.lon - a.lon) * 111_320 * cos(Math.toRadians(a.lat)))
    }
}

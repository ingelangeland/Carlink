package no.carlink

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/** Reglene for musas magnet: hvilken knapp som velges, og kompensering for joystickens faste hakk sidelengs. */
object SnapLogic {
    class Box(val l: Float, val t: Float, val r: Float, val b: Float) {
        val area get() = (r - l) * (b - t)
        /** Avstanden til knappen (0 = inne på den). [side] under 1 = avstand sidelengs teller mindre. */
        fun distance(x: Float, y: Float, side: Float = 1f) = hypot(max(0f, max(l - x, x - r)) * side, max(0f, max(t - y, y - b)))
        fun touches(o: Box) = l < o.r && o.l < r && t < o.b && o.t < b
    }

    /**
     * Lexus-joysticken har innebygde hakk (motor, kan ikke slås av) når den beveges sidelengs: den legger seg nesten bare i disse
     * stillingene (målt i loggene 24. november, 10. og 11. desember), rundt 190 skjermpunkter fra hverandre. Opp og ned er jevnt.
     */
    val DETENTS = floatArrayOf(20f, 45f, 70f, 96f, 117f, 146f, 171f, 196f, 221f, 246f)

    /** Små bevegelser rundt et hakk blir større, så det er lettere å komme til stedene mellom hakkene. Jevn og uten hopp. */
    fun spread(v: Float, detents: FloatArray = DETENTS): Float {
        if (v <= detents.first() || v >= detents.last()) return v
        val i = (0 until detents.size - 1).first { v <= detents[it + 1] }
        val a = detents[i]; val b = detents[i + 1]; val half = (b - a) / 2
        val c = if (v - a <= half) a else b
        val u = (v - c) / half
        return c + half * (u + 0.6f * (sin(PI * u) / PI).toFloat())
    }

    /** Joysticken lå i ro på [v]: flytt det lærte hakket litt mot det. Høyst 4 enheter fra det målte. true = endret. */
    fun learn(v: Float, detents: FloatArray): Boolean {
        val i = detents.indices.minByOrNull { abs(detents[it] - v) } ?: return false
        if (abs(detents[i] - v) > 8f) return false
        val n = (detents[i] + (v - detents[i]) * 0.03f).coerceIn(DETENTS[i] - 4f, DETENTS[i] + 4f)
        if (n == detents[i]) return false
        detents[i] = n
        return true
    }

    /**
     * Knappen et trykk skal treffe, eller -1. Står pekeren på en knapp, er det den (den minste, hvis flere ligger oppå hverandre).
     * Ellers den nærmeste innen [range] – men ikke når to knapper er omtrent like nære. [current] = den som er valgt nå (holdes litt).
     */
    fun pick(boxes: List<Box>, x: Float, y: Float, range: Float, side: Float, current: Int = -1): Int {
        var best = -1; var bd = Float.MAX_VALUE
        for (i in boxes.indices) {
            val d = boxes[i].distance(x, y, side)
            if (d < bd || d == bd && boxes[i].area < boxes[best].area) { best = i; bd = d }
        }
        if (best < 0) return -1
        if (bd == 0f) return best
        if (current in boxes.indices && boxes[current].distance(x, y, side).let { it <= range * 1.2f && it <= bd + 14f }) return current
        if (bd > range) return -1
        for (i in boxes.indices) if (i != best && boxes[i].distance(x, y, side) - bd < 6f) {
            if (!boxes[i].touches(boxes[best])) return -1
            if (boxes[i].area < boxes[best].area) best = i      // knapp inni en større flate
        }
        return best
    }

    /** Knappen (x, y) er inne på, eller -1: den samme som [pick] gir der. */
    fun under(boxes: List<Box>, x: Float, y: Float) = pick(boxes, x, y, 0f, 1f)

    /** Nærmeste punkt på knappen, litt innenfor kanten. */
    fun land(b: Box, x: Float, y: Float): Pair<Float, Float> {
        val mx = minOf((b.r - b.l) / 3, 16f); val my = minOf((b.b - b.t) / 3, 16f)
        return x.coerceIn(b.l + mx, b.r - mx) to y.coerceIn(b.t + my, b.b - my)
    }
}

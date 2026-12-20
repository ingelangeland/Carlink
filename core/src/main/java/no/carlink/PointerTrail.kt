package no.carlink

import kotlin.math.hypot

/**
 * Hvor musepekeren var de siste ~0,5 s (32 bilder), så et trykk kan treffe der du siktet like før: stikka flytter seg litt
 * når den trykkes ned. Uten Android – testet i PointerTrailTest mot koden slik den var i 3.1.2.
 * Flyttet ut av JoyMouseService i 3.1.3 (oppdeling R2b). [T] er knappen magneten holdt (en Rect på skjermen).
 */
class PointerTrail<T : Any> {
    private val n = 32
    private val t = LongArray(n)
    private val x = FloatArray(n)          // prikken
    private val y = FloatArray(n)
    private val rx = FloatArray(n)         // stikka (rått)
    private val ry = FloatArray(n)
    private val target = arrayOfNulls<Any>(n)
    private var i = 0
    private var count = 0

    /** Øyeblikket [aimBefore] / [posBefore] valgte sist, eller -1. */
    var aim = -1; private set

    fun record(now: Long, rawX: Float, rawY: Float, dotX: Float, dotY: Float, held: T?) {
        rx[i] = rawX; ry[i] = rawY
        t[i] = now; x[i] = dotX; y[i] = dotY; target[i] = held
        i = (i + 1) % n; if (count < n) count++
    }

    /**
     * Stedet du siktet på: siste øyeblikk før trykket der stikka sto (nesten) stille. Gir prikkens x, y og hvor langt stikka
     * har sklidd siden (-1 når ingen slikt øyeblikk finnes de siste 0,45 s – da posisjonen 0,18 s før).
     */
    fun aimBefore(now: Long, rawX: Float, rawY: Float, dotX: Float, dotY: Float): Triple<Float, Float, Float> {
        var prev = -1
        for (k in 0 until count) {
            val j = (i - 1 - k + n) % n
            val age = now - t[j]
            if (age > 450) break
            if (age >= 40 && prev >= 0) {
                val v = hypot(rx[prev] - rx[j], ry[prev] - ry[j])
                if (v < 6f) { aim = j; return Triple(x[j], y[j], hypot(rawX - rx[j], rawY - ry[j])) }
            }
            prev = j
        }
        val (px, py) = posBefore(now - 180, dotX, dotY)
        return Triple(px, py, -1f)
    }

    /** Prikken ved tiden [time] (det nyeste bildet som ikke er nyere), ellers det eldste; uten bilder: [dotX], [dotY]. */
    fun posBefore(time: Long, dotX: Float, dotY: Float): Pair<Float, Float> {
        var best = -1; var oldest = -1
        for (k in 0 until count) {
            val j = (i - 1 - k + n) % n
            oldest = j
            if (t[j] <= time) { best = j; break }
        }
        val j = if (best >= 0) best else oldest
        aim = j
        return if (j >= 0) x[j] to y[j] else dotX to dotY
    }

    /** Knappen magneten holdt i det valgte øyeblikket. */
    @Suppress("UNCHECKED_CAST")
    fun aimTarget(): T? = if (aim < 0) null else target[aim] as T?
    fun aimRawX() = rx[aim]
    fun aimRawY() = ry[aim]
}

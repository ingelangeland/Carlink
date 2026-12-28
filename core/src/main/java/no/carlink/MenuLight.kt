package no.carlink

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min

/**
 * Fargen bak undersidene i menyen mot høyre (Classic, Menu style → New): to lys på svart, menyens farge nede til venstre og en nabofarge oppe til
 * høyre. Regnes ut til et bilde i halv størrelse, som strekkes til hele skjermen: lyset er så mykt at resultatet er det samme.
 */
object MenuLight {
    const val W = 960; const val H = 360
    /** Den sterkeste fargen til venstre og til høyre, i den rekkefølgen kategoriene står. */
    private val pairs = arrayOf(
        0x3D081F to 0x200854, 0x291B06 to 0x241902, 0x062848 to 0x022924, 0x220957 to 0x081F55,
        0x032C28 to 0x07224D, 0x310C08 to 0x200645, 0x032E0A to 0x03282B, 0x1D2736 to 0x11233E,
    )
    fun of(group: Int): Pair<Int, Int>? = pairs.getOrNull(group)

    /** Lyset langs én retning; de to retningene ganget sammen gir hele flekken. Målene er på tegningen (1920 × 720). */
    private fun fall(n: Int, middle: Float, reach: Float) = FloatArray(n) { val d = ((it + 0.5f) * 2 - middle) / reach; exp(-2.2f * d * d) }

    /** Bildet for [group], [W] × [H] punkter, eller null når den ikke har noen farge. Fin støy, alltid den samme, hindrer striper. */
    fun picture(group: Int): IntArray? {
        val (left, right) = of(group) ?: return null
        val lx = fall(W, -60f, 980f); val ly = fall(H, 560f, 620f); val rx = fall(W, 1980f, 1050f); val ry = fall(H, 60f, 620f)
        val l = parts(left); val r = parts(right)
        val out = IntArray(W * H)
        var seed = 0x2545F491
        for (y in 0 until H) for (x in 0 until W) {
            val a = lx[x] * ly[y]; val b = rx[x] * ry[y]
            var c = 0xFF
            for (i in 0..2) {
                // Lys på lys: 1 - (1 - a)(1 - b)
                val v = l[i] * a + r[i] * b - l[i] * a * r[i] * b
                seed = seed xor (seed shl 13); seed = seed xor (seed ushr 17); seed = seed xor (seed shl 5)
                val noise = ((seed and 0xFFFF) - (seed ushr 16)) * (0.9f / 65535f)
                c = (c shl 8) or if (v < 0.0005f) 0 else floor(v * 255 + noise + 0.5f).toInt().coerceIn(0, 255)
            }
            out[y * W + x] = c
        }
        return out
    }
    private fun parts(c: Int) = FloatArray(3) { (c shr (16 - 8 * it) and 0xFF) / 255f }
}

/**
 * Hvilke farger som vises bak menyen, og hvor sterkt. [T] er bildet. Ett bilde er framme, og et til mens det tones fra én kategori til en annen.
 * Fargen følger glidningen: borte på startbildet, helt framme på undersidene. Er bildet ikke klart, er det svart (eller den forrige fargen) til det
 * kommer, og så tones det inn.
 */
class MenuShade<T : Any> {
    /** Kategorien det skal være fargen til. */
    var wanted = -1; private set
    var now: T? = null; private set
    var before: T? = null; private set
    private var shown = -1
    /** Hvor langt det nye bildet er tonet inn siden det ble klart. */
    private var ready = 0f
    /** Et bilde er klart, men ikke tonet helt inn. */
    val toning get() = now != null && ready < 1f

    /** Kategorien [group] åpnes. [deep] = en annen er framme nå (ellers er det startbildet, og den gamle fargen synes ikke). Gir true når bildet må regnes ut. */
    fun want(group: Int, deep: Boolean): Boolean {
        val asked = wanted
        wanted = group
        if (group == shown) return false
        // En toning som er på vei, gjøres ferdig først, som glidningen
        before = null
        if (deep) { if (now != null) ready = 1f } else { now = null; shown = -1; ready = 0f }
        return asked != group
    }

    /** Bildet for [group] er regnet ut. Gir false når det ikke er bruk for det lenger. [moves] = det skal tones inn. */
    fun came(group: Int, picture: T, moves: Boolean): Boolean {
        if (group != wanted || group == shown) return false
        before = now; now = picture; shown = group
        ready = if (moves) 0f else 1f
        if (!moves) before = null
        return true
    }
    /** [r] = 0–1 av toningen etter at bildet kom. */
    fun tone(r: Float) { ready = r.coerceIn(0f, 1f) }
    /** Ingenting er på vei lenger: det gamle bildet slippes. */
    fun settled() { if (!toning) before = null }
    fun clear() { wanted = -1; shown = -1; now = null; before = null; ready = 0f }

    /**
     * Hvor sterkt de to bildene legges på (det gamle først, det nye oppå) ved dybden [depth], når byttet i kolonnen har kommet [across] (0–1).
     * Til sammen blir det en jevn overgang, uten at det blir mørkere midt i.
     */
    fun newAlpha(depth: Float, across: Float) = deep(depth) * min(ready, if (before != null) across else 1f)
    fun oldAlpha(depth: Float, across: Float): Float {
        if (before == null) return 0f
        val new = newAlpha(depth, across)
        return if (new >= 1f) 0f else ((deep(depth) - new) / (1 - new)).coerceIn(0f, 1f)
    }
    private fun deep(depth: Float) = abs(depth).coerceAtMost(1f)
}

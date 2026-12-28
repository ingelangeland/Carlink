package no.carlink

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Trykket i et tekstfelt. Appen må ha fokus for å åpne tastaturet, og da kommer statuslinja og skyver siden ned (bilen 28. desember 16:47:41, Play:
 * feltet sto 40 punkter fra toppen, linja er 77). Trykket må derfor vente til feltet har flyttet seg, og treffe det på det nye stedet.
 */
class FieldTap(private val start: SnapLogic.Box, private val x: Float, private val y: Float, private val t0: Long) {
    companion object {
        const val STEP_MS = 40L
        /** Aldri før dette: appen må rekke å få fokus (som før). */
        const val MIN_MS = 90L
        /** Har feltet ikke flyttet seg innen dette, gjør det ikke det. */
        const val STAYS_MS = 300L
        /** Flytter det seg fortsatt da, trykkes det likevel. */
        const val MAX_MS = 600L
        private const val SAME_PX = 60f
    }
    private var now = start
    val movedX get() = (now.l - start.l).toInt()
    val movedY get() = (now.t - start.t).toInt()

    /** Feltet står i [box] nå (null = appen svarte ikke). Er det klart for trykket? */
    fun ready(ms: Long, box: SnapLogic.Box?): Boolean {
        val still = box != null && abs(box.l - now.l) < 1f && abs(box.t - now.t) < 1f
        if (box != null && box.r > box.l && box.b > box.t) now = box
        val gone = ms - t0
        if (gone < MIN_MS) return false
        return gone >= MAX_MS || still && (movedX != 0 || movedY != 0 || gone >= STAYS_MS)
    }

    /** Samme sted i feltet som du trykket, der feltet er nå. */
    fun point(): Pair<Float, Float> = within(x - start.l + now.l, now.l, now.r) to within(y - start.t + now.t, now.t, now.b)
    private fun within(v: Float, a: Float, b: Float) = if (b - a < 4f) (a + b) / 2 else v.coerceIn(a + 2f, b - 2f)

    /** Et trykk til på samme sted mens dette venter, er det samme ønsket. */
    fun same(x: Float, y: Float) = hypot(x - this.x, y - this.y) < SAME_PX
}

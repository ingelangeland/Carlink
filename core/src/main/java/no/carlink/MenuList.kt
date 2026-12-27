package no.carlink

import kotlin.math.max
import kotlin.math.min

/**
 * Innstillingene på en side som er lengre enn skjermen: hvor radene står, og hvor tydelige de er når de er delvis utenfor. Punkter på tegningen.
 */
object MenuList {
    /** Mellom to rader, og under den siste. */
    const val GAP = 16f; const val END = 14f
    /** Så mye høyere enn teksten er en rad alltid. */
    const val AIR = 16f
    /** Så langt inn på skjermen står navnet på den neste raden når siden åpnes. */
    const val PEEK = 8f

    private const val LINE = 7f
    /** Så langt under en rad går lysstreken, når det er [gap] ned til den neste. Tett sammen: litt nærmere sin egen rad, så den ikke hører til navnet under. */
    fun line(gap: Float) = min(LINE, gap + 0.5f)

    private const val LESS_GAP = 14f; private const val LESS_ROW = 12f
    /** Over så mange punkter utenfor går en rad fra helt tydelig til [FAINT]. */
    private const val SOFT = 60f; const val FAINT = 0.42f

    /** [tall] = høyden den helst har, [inside] = det høyeste som står i den, [text] = hele teksten, [name] = navnet øverst i den. [fixed] = kan ikke krympes; teksten begynner her. */
    class Item(val tall: Float, val inside: Float, val text: Float, val name: Float, val fixed: Float? = null) {
        fun squeezed(q: Float) = if (fixed != null) tall else max(min(tall, inside + AIR), tall - LESS_ROW * q)
        fun textAt(h: Float) = fixed ?: ((h - text) / 2)
        internal fun nameEnd(h: Float) = textAt(h) + name
    }
    /** [y] = toppen av hver rad, [tall] = høyden på hver innstilling i den, [end] = der listen slutter. */
    class Plan(val y: FloatArray, val tall: List<FloatArray>, val end: Float)

    /**
     * Radene fra [top] og nedover. Er det mer under [height], skal navnet på den neste raden synes; ellers skyves radene sammen, ikke mer enn
     * det trengs.
     */
    fun place(rows: List<List<Item>>, top: Float, height: Float): Plan {
        var out = lay(rows, top, 0f)
        var i = 0
        while (!peeks(rows, out, height) && i < 20) out = lay(rows, top, ++i / 20f)
        return out
    }
    private fun lay(rows: List<List<Item>>, top: Float, q: Float): Plan {
        var y = top
        val ys = FloatArray(rows.size); val hs = ArrayList<FloatArray>(rows.size)
        rows.forEachIndexed { i, r -> ys[i] = y; val h = FloatArray(r.size) { r[it].squeezed(q) }; hs += h; y += h.max() + GAP - LESS_GAP * q }
        return Plan(ys, hs, y + END)
    }
    private fun peeks(rows: List<List<Item>>, p: Plan, height: Float): Boolean {
        val i = rows.indices.firstOrNull { p.y[it] + p.tall[it].max() > height } ?: return true
        return rows[i].indices.maxOf { p.y[i] + rows[i][it].nameEnd(p.tall[i][it]) } <= height - PEEK
    }

    /** Hvor tydelig en rad fra [top] til [bottom] er når listen er rullet [scroll]. Likt øverst og nederst. */
    fun clear(top: Float, bottom: Float, scroll: Float, height: Float) =
        1 - (1 - FAINT) * (max(bottom - scroll - height, scroll - top) / SOFT).coerceIn(0f, 1f)

    // ---- Det som står over listen, følger med når den rulles, og toner ut
    /** Linjen: øverst ([strip]) er den borte etter 60 punkter; med ikoner først når den er på vei ut av skjermen. */
    fun line(scroll: Float, strip: Boolean) = (if (strip) 1 - scroll / 60f else 1 - (scroll - 150f) / 200f).coerceIn(0f, 1f)
    fun path(scroll: Float) = (1 - scroll / 110f).coerceIn(0f, 1f)
}

package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.view.Choreographer
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView

/**
 * En lang liste der bare radene du ser lages med en gang, og et skjermbilde over og under i ro etterpå, én per bilde. Resten lages når du ruller dit.
 * Hver rad har plassen sin fra starten, så lista er like lang hele tiden og ingenting flytter seg når en rad kommer til.
 * Før ble alle radene laget og målt rett etter at Messages åpnet: da sto musa stille en liten stund (bil-økten 25. desember, 59 samtaler).
 */
@SuppressLint("ViewConstructor")
class LazyRows(ctx: Context, private val count: Int, /** Høyden på en rad (målt), til raden selv er laget. */ private val rowH: Int,
               /** Høyden på det som synes av lista. */ private val window: Int,
               /** Høyden på hver rad, når den er kjent. */ tall: ((Int) -> Int)? = null,
               /** Så langt over og under radene lages i ro etterpå. 0 = bare det som synes. */ private val margin: Int = window, make: (Int) -> View) : ViewGroup(ctx) {
    private var make: ((Int) -> View)? = make
    private val rows = arrayOfNulls<View>(count)
    private val heights = IntArray(count) { tall?.invoke(it) ?: rowH }
    private var scroller: ScrollView? = null
    private var from = 0
    private var waiting = false
    /** Dit lista skal være rullet fra første bilde. */
    private var begin = 0
    /** Radene plasseres akkurat nå: en ny rad blir med. */
    private var placing = false

    /** Lista er byttet ut: slipp radene, ellers henger alle de gamle listene sammen i minnet. */
    fun release() { make = null; scroller = null; removeAllViews(); rows.fill(null) }

    /** Lag radene som synes når lista er rullet til [y]. [most] = så mange nå; resten av dem kommer i de neste bildene. */
    fun start(sv: ScrollView, y: Int, most: Int) { scroller = sv; from = y; begin = y; fill(0, most); later() }

    /** Lista er rullet: radene som synes, lages før de tegnes. */
    fun scrolled(y: Int) { from = y - top; if (fill(0, count) || missing(margin) >= 0) later() }

    private fun missing(extra: Int): Int {
        var y = 0; var above = -1
        for (i in 0 until count) {
            val b = y + heights[i]
            if (y >= from + window + extra) break
            if (b > from - extra && rows[i] == null) { if (b > from) return i; above = i }     // først nedover, så oppover (nærmest først)
            y = b
        }
        return above
    }

    private fun fill(extra: Int, most: Int): Boolean {
        var n = 0
        while (make != null && n < most) { val i = missing(extra); if (i < 0) break; add(i); n++ }
        return n > 0
    }

    private fun add(i: Int) {
        val v = make?.invoke(i) ?: return; rows[i] = v
        (v.parent as? ViewGroup)?.removeView(v)
        val lp = v.layoutParams ?: LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        // Radene ligger i rekkefølge, så leseren for knappene og tastene går ovenfra og ned
        val at = (0 until i).count { rows[it] != null }
        if (width == 0) { addView(v, at, lp); return }
        // Lista har plassen sin: bare den nye raden måles og plasseres, ikke hele vinduet
        addViewInLayout(v, at, lp, true)
        measureRow(v, width)
        val y = (0 until i).sumOf { heights[it] }
        val d = v.measuredHeight - heights[i]
        if (d == 0) { v.layout(0, y, width, y + heights[i]); invalidate(); return }
        // Høyere enn plassen sin (et tegn fra en annen skrift i navnet): flytt de andre med en gang, og lista blir så mye lengre i neste bilde.
        // Er raden over det du ser, rulles det like mye, så det du ser står stille
        val above = y + heights[i] <= from
        heights[i] += d
        place(width); invalidate()
        if (above) scroller?.scrollBy(0, d)
        if (placing) post { requestLayout() } else requestLayout()
    }

    private fun place(w: Int) { var y = 0; for (i in 0 until count) { rows[i]?.layout(0, y, w, y + heights[i]); y += heights[i] } }

    /** Resten i ro: først det som mangler av det du ser (tre om gangen), så én rad per bilde til et skjermbilde over og under er klart. */
    private fun later() {
        if (waiting) return
        waiting = true
        Choreographer.getInstance().postFrameCallback { post { waiting = false; if (isAttachedToWindow && (fill(0, 3) || fill(margin, 1))) later() } }
    }

    private fun measureRow(v: View, w: Int) = v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))

    override fun onMeasure(ws: Int, hs: Int) {
        val w = MeasureSpec.getSize(ws)
        var y = 0
        for (i in 0 until count) {
            rows[i]?.let { v ->
                measureRow(v, w)
                heights[i] = v.measuredHeight
            }
            y += heights[i]
        }
        setMeasuredDimension(w, y)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        // Lista er bygget på nytt mens den var rullet: stå der den sto fra første bilde, ikke øverst i ett bilde først
        if (begin > 0) { val s = begin; begin = 0; placing = true; scroller?.scrollTo(0, s); scrolled(scroller?.scrollY ?: s); placing = false }
        place(r - l)
    }
}

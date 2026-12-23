package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView

/**
 * Pilboksen på hjemmeskjermen: neste sving fra Google Maps. Pil og avstand øverst, veitekst og resten av turen under.
 * Reglene for størrelser og linjer står i [NavFit]. Innholdet lages først når det navigeres, så oppstarten slipper det.
 */
@SuppressLint("ViewConstructor")
class NavBoxView(ctx: Context) : ViewGroup(ctx), NavFit.Ruler {
    private class Parts(val icon: ImageView, val title: TextView, val road: TextView, val trip: TextView)
    private var parts: Parts? = null
    private var info: Hub.NavInfo? = null
    private var plan: NavFit.Plan? = null

    /** Plass som holdes av til høyre (fartsskiltet når det står øverst til høyre), i piksler. */
    var keepRight = 0
        set(v) { if (field != v) { field = v; requestLayout() } }

    private fun text(color: Int, bold: Boolean) = context.label("", 16f, color, bold).apply {
        includeFontPadding = false
        ellipsize = TextUtils.TruncateAt.END
        if (Build.VERSION.SDK_INT >= 28) isFallbackLineSpacing = false     // samme linjehøyde for alle tegn
    }

    private fun build() = Parts(ImageView(context), text(0xFFFFFFFF.toInt(), true).apply { setShadowLayer(10f, 0f, 2f, 0x99000000.toInt()) },
        text(0xEBFFFFFF.toInt(), false), text(0xFF5ADC8C.toInt(), true)).also { p ->
        p.icon.setColorFilter(0xFFFFFFFF.toInt())
        for (v in listOf(p.icon, p.title, p.road, p.trip)) addView(v)
        parts = p
    }

    fun show(n: Hub.NavInfo?) {
        visibility = if (n == null) GONE else VISIBLE
        if (n == null || n == info) return
        val p = parts ?: build()
        if (n.icon !== info?.icon) p.icon.setImageBitmap(n.icon)
        info = n
        requestLayout()
    }

    // ---------- måling av tekst (NavFit.Ruler)
    private val normal = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fat = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(null as Typeface?, Typeface.BOLD) }
    private val fm = Paint.FontMetricsInt()
    private fun paint(px: Float, bold: Boolean) = (if (bold) fat else normal).apply { textSize = px }
    override fun width(text: String, px: Float, bold: Boolean) = paint(px, bold).measureText(text)
    override fun line(px: Float, bold: Boolean): Int { paint(px, bold).getFontMetricsInt(fm); return fm.descent - fm.ascent }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val n = info; val v = parts
        if (n == null || v == null) { setMeasuredDimension(0, 0); return }
        val dm = resources.displayMetrics
        val column = (MeasureSpec.getSize(widthMeasureSpec) - keepRight).coerceAtLeast(0)
        val p = NavFit.plan(column, MeasureSpec.getSize(heightMeasureSpec), dm.density, dm.scaledDensity,
            n.icon != null, n.title, n.text.isNotBlank(), n.sub, this)
        plan = p
        v.icon.measure(exactly(p.arrow), exactly(p.row))
        fill(v.title, n.title.trim(), p.titlePx, p.titleLines, p.inner - p.titleX)
        fill(v.road, if (p.roadLines == 0) "" else n.text.trim(), p.roadPx, p.roadLines, p.inner)
        fill(v.trip, p.trip.joinToString("\n"), p.tripPx, p.trip.size, p.inner)
        setMeasuredDimension(p.width, p.height(v.road.measuredHeight))
        // Forelderen legger boksen øverst til venstre. Den flyttes hit, så pila står på samme sted for kort og lang veitekst
        translationX = ((column - p.width) / 2).toFloat()
        translationY = p.top.toFloat()
    }

    private fun exactly(px: Int) = MeasureSpec.makeMeasureSpec(px.coerceAtLeast(0), MeasureSpec.EXACTLY)

    /** Teksten bestemmer selv høyden, i hele linjer. Tom tekst tar ingen plass. */
    private fun fill(tv: TextView, s: String, px: Float, lines: Int, width: Int) {
        if (tv.text.toString() != s) tv.text = s
        if (tv.textSize != px) tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, px)
        if (tv.maxLines != lines && lines > 0) tv.maxLines = lines
        tv.measure(exactly(width), if (s.isEmpty()) exactly(0) else MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val p = plan ?: return; val v = parts ?: return
        fun put(c: android.view.View, x: Int, y: Int) = c.layout(x, y, x + c.measuredWidth, y + c.measuredHeight)
        put(v.icon, p.padH, p.padV)
        put(v.title, p.padH + p.titleX, p.padV + (p.row - v.title.measuredHeight) / 2)
        put(v.road, p.padH, p.padV + p.row + p.roadGap)
        put(v.trip, p.padH, measuredHeight - p.padV - v.trip.measuredHeight)
    }
}

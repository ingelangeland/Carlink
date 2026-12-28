package no.carlink

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import kotlin.math.roundToInt

/**
 * Fartsskilt på hjemmeskjermen (forslag D): rundt skilt med fartsgrensen, og farten din under.
 * Farten blir rød når du kjører fortere enn grensen (+ valgt slingringsmonn). Er CarLink usikker på
 * hvilken veg du er på, blir skiltet grått. Størrelsen velges under Settings → Navigation → Speed limit.
 */
class SpeedSignView(ctx: Context) : View(ctx) {
    companion object {
        /** Høyden i dp: [PER_SIZE] ganger størrelsen, og [AIR] rundt (det samme som [onMeasure]). */
        const val PER_SIZE = 64f * (1f + 0.10f + 0.30f * 1.25f); const val AIR = 12f
        /** Størrelser å velge mellom (Settings → Navigation → Speed limit). */
        val sizes = floatArrayOf(0.7f, 0.85f, 1f, 1.25f, 1.5f, 1.8f)
        fun sizeIndex(ctx: Context) = ctx.prefs().getInt("speedSignSize", 2).coerceIn(0, sizes.size - 1)
        /** 0 = øverst til høyre, 1 = over favorittene (helt oppe, midt mellom telefonstatus og hurtigknappene), 2 = der været står, 3 = helt oppe til venstre. */
        fun position(ctx: Context) = ctx.prefs().getInt("speedSignPos", 0)
        fun warnOn(ctx: Context) = ctx.prefs().getBoolean("speedWarn", true)
        val margins = intArrayOf(0, 3, 5, 10)
        fun margin(ctx: Context) = ctx.prefs().getInt("speedWarnMargin", 3)
    }

    var limit: Int? = null; set(v) { if (field != v) { field = v; invalidate() } }
    var sure = true; set(v) { if (field != v) { field = v; invalidate() } }
    var speedKmh: Int? = null; set(v) { if (field != v) { field = v; invalidate() } }
    var over = false; set(v) { if (field != v) { field = v; invalidate() } }
    var scale = 1f; set(v) { if (field != v) { field = v; requestLayout(); invalidate() } }

    /** Showroom: mørkt felt bak farten ([field] 0–1, i fargen [shade]), eller tynn, mørk kant rundt skiltet og tallene. */
    var field = 0f; set(v) { if (field != v) { field = v; invalidate() } }
    var shade = 0xFF000000.toInt(); set(v) { if (field != v) { field = v; invalidate() } }
    var outline = false; set(v) { if (field != v) { field = v; invalidate() } }
    private val showroom = CarLook.showroom(ctx)
    private val spots = PhoneSkin.on(ctx)
    override fun invalidate() { super.invalidate(); SignOver.changed(this) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (showroom) SignOver.use(this); if (spots) HomeSpots.sign(this, true) }
    override fun onVisibilityChanged(v: View, visibility: Int) { super.onVisibilityChanged(v, visibility); if (spots) HomeSpots.changed() }
    override fun onDetachedFromWindow() { SignOver.leave(this); if (spots) HomeSpots.sign(this, false); super.onDetachedFromWindow() }
    private val box = android.graphics.RectF()

    private val d get() = 64f * resources.displayMetrics.density * scale
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val num = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD) }
    private val spd = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }

    private val speedSize get() = d * 0.30f
    private val gap get() = d * 0.10f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val shadow = 6f * resources.displayMetrics.density
        val w = (maxOf(d, speedSize * 3.6f) + shadow * 2).roundToInt()
        val h = (d + gap + speedSize * 1.25f + shadow * 2).roundToInt()
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) { super.onLayout(changed, l, t, r, b); if (changed && spots) post { HomeSpots.changed() } }

    override fun onDraw(c: Canvas) {
        val dens = resources.displayMetrics.density
        val cx = width / 2f
        val r = d / 2f
        val cy = 6f * dens + r
        val grey = !sure
        if (field > 0f && speedKmh != null) {
            // Skinnet lages én gang per størrelse, og strekkes herfra
            box.set(cx - d * 0.68f, cy + d * 0.47f, cx + d * 0.68f, cy + d * 1.04f)
            Showroom.halo(c, box, d * 0.28f, d * 0.28f, shade, 0.95f * field)
        }
        // Hvit flate med rød (eller grå) kant, som et ekte skilt
        fill.color = if (grey) 0xCCE0E0E0.toInt() else 0xFFFFFFFF.toInt()
        fill.setShadowLayer(5f * dens, 0f, 1.5f * dens, 0x66000000)
        c.drawCircle(cx, cy, r, fill)
        fill.clearShadowLayer()
        ring.strokeWidth = d * 0.12f
        ring.color = if (grey) 0xFF9A9A9A.toInt() else 0xFFE53935.toInt()
        c.drawCircle(cx, cy, r - ring.strokeWidth / 2, ring)
        if (outline) {
            ring.strokeWidth = d * 0.02f; ring.color = 0xD9000000.toInt()
            c.drawCircle(cx, cy, r + ring.strokeWidth / 2, ring)
        }
        val text = limit?.toString() ?: "–"
        num.textSize = d * (if (text.length >= 3) 0.36f else 0.46f)
        num.color = if (grey) 0xFF6E6E6E.toInt() else 0xFF1A1A1A.toInt()
        c.drawText(text, cx, cy - (num.descent() + num.ascent()) / 2, num)
        // Farten under skiltet
        speedKmh?.let { v ->
            spd.textSize = speedSize
            spd.color = if (over) 0xFFFF5A52.toInt() else 0xFFFFFFFF.toInt()
            if (outline) {
                spd.clearShadowLayer()
                val color = spd.color
                spd.style = Paint.Style.STROKE; spd.strokeJoin = Paint.Join.ROUND; spd.strokeWidth = speedSize * 0.11f; spd.color = 0xD9000000.toInt()
                c.drawText("$v km/h", cx, cy + r + gap - spd.ascent(), spd)
                spd.style = Paint.Style.FILL; spd.color = color
            } else spd.setShadowLayer(6f * dens, 0f, 1f * dens, 0xAA000000.toInt())
            c.drawText("$v km/h", cx, cy + r + gap - spd.ascent(), spd)
        }
    }
}

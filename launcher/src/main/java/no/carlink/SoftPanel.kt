package no.carlink

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import androidx.core.graphics.ColorUtils
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Det mørke feltet bak varslene (dør, samtale, telefon): uten ramme, mørkest bak innholdet og tonet mykt ut mot skjermen
 * rundt, med svakt avrundede hjørner. En svak glød i fargen fra coveret, som følger coveret (eier, 12. desember).
 * [edge] = hvor bred overgangen er; innholdet bør stå minst så langt inn. [peak] = hvor mørkt det er i midten (0–255).
 */
class SoftPanel(private val edge: Float, private val peak: Int = 240, color: Int = 0xFF050507.toInt(),
                /** Hvor gløden står, som andel av feltet, og hvor sterk den er (0 = ingen). */
                private val glowX: Float = 0.5f, private val glowY: Float = 0.5f, private val glow: Int = 50,
                /** Showroom: et svakt, grått lys ovenfra i stedet for gløden, så feltet ser blankt ut. */
                private val above: Boolean = false) : Drawable() {
    companion object {
        /** Hvor mye resten av skjermen dempes bak et varsel. */
        const val DIM = 0xA5000000.toInt()
        /** Bak telefonkortet, i det utseendet som er valgt. */
        fun behindPhone(ctx: Context, card: View) = CarLook.showroom(ctx).let { sr ->
            PanelBehind(ctx, card, 100.dp, if (sr) showroom(100.dp.toFloat()) else SoftPanel(100.dp.toFloat(), peak = 240, glowX = 0.35f, glow = 45), sign = sr)
        }
        /** Feltet bak vinduene i Showroom: svart og blankt, med myk kant og uten farge fra coveret (da tegnes det heller ikke på nytt i ro). */
        fun showroom(edge: Float) = SoftPanel(edge, peak = 250, color = 0xFF030304.toInt(), glow = 0, above = true)
        /** Masken lages i lavere oppløsning (den er bare en myk overgang) og strekkes. */
        private const val STEP = 4
    }

    /** Fargen på feltet (dørvarselet bruker bakgrunnsfargen i bilbildet). */
    var color = color
        set(v) { if (field != v) { field = v; mask?.recycle(); mask = null; invalidateSelf() } }
    private var mask: Bitmap? = null
    private var maskFor = Rect()
    private val p = Paint(Paint.FILTER_BITMAP_FLAG)
    private val g = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private var accent = Ambient.theme.value.accent
    private var from = accent; private var to = accent; private var changedAt = 0L
    private val check = Runnable { invalidateSelf() }

    /** Coverfargen nå, tonet over ca. 0,8 s fra den forrige. */
    private fun follow() {
        val now = android.os.SystemClock.uptimeMillis()
        val target = Ambient.theme.value.accent
        if (target != to) { from = accent; to = target; changedAt = now }
        val t = ((now - changedAt) / 800f).coerceIn(0f, 1f)
        accent = ColorUtils.blendARGB(from, to, t)
        unscheduleSelf(check)
        scheduleSelf(check, now + if (t < 1f) 16 else 1000)
    }

    /** Alfa for hvert punkt: full styrke innenfor overgangen, så mykt ned til null ved kanten. Hjørnene er runde. */
    private fun build(w: Int, h: Int): Bitmap {
        val mw = max(1, w / STEP); val mh = max(1, h / STEP)
        val e = max(1f, edge / STEP); val rad = e * 1.3f
        val hx = mw / 2f; val hy = mh / 2f
        val px = IntArray(mw * mh)
        val rgb = color and 0xFFFFFF
        for (y in 0 until mh) for (x in 0 until mw) {
            val qx = Math.abs(x + 0.5f - hx) - (hx - rad); val qy = Math.abs(y + 0.5f - hy) - (hy - rad)
            val dist = if (qx > 0 && qy > 0) rad - sqrt(qx * qx + qy * qy) else rad - max(qx, qy)
            var k = (dist / e).coerceIn(0f, 1f)
            k = k * k * (3 - 2 * k); k *= k
            px[y * mw + x] = ((peak * k).toInt() shl 24) or if (!above) rgb else {
                var l = max(0f, 1 - kotlin.math.hypot((x - hx) / (mw * 0.42f), (y - e * 0.75f) / (mh * 0.5f)))
                l = l * l * (3 - 2 * l) * 0.62f
                ((3 + 52 * l).toInt() shl 16) or ((3 + 55 * l).toInt() shl 8) or (4 + 63 * l).toInt()
            }
        }
        return Bitmap.createBitmap(px, mw, mh, Bitmap.Config.ARGB_8888)
    }

    override fun draw(c: Canvas) {
        val b = bounds; if (b.isEmpty) return
        if (mask == null || maskFor.width() != b.width() || maskFor.height() != b.height()) {
            mask?.recycle(); mask = build(b.width(), b.height()); maskFor.set(b)
        }
        r.set(b)
        c.drawBitmap(mask!!, null, r, p)
        if (glow <= 0) return
        follow()
        val cx = b.left + b.width() * glowX; val cy = b.top + b.height() * glowY
        val rad = min(b.width(), b.height()) * 0.42f
        val mid = ColorUtils.setAlphaComponent(accent, glow)
        g.shader = RadialGradient(cx, cy, rad, intArrayOf(mid, mid and 0xFFFFFF), null, Shader.TileMode.CLAMP)
        c.save(); c.scale(1.7f, 1f, cx, cy)      // bredere enn høy
        c.drawCircle(cx, cy, rad, g)
        c.restore()
    }

    override fun setAlpha(alpha: Int) { p.alpha = alpha; g.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { p.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * Tegner [panel] bak [target] (et søsken i samme forelder), [pad] større på alle kanter, og eventuelt demping over resten.
 * Brukes der varselet selv ikke kan være større enn innholdet (telefonmenyen).
 */
class PanelBehind(ctx: Context, private val target: View, private val pad: Int, private val panel: Drawable, var dim: Int = 0,
                  /** Showroom: fartsskiltet på hjemmeskjermen skal ikke dempes. */
                  private val sign: Boolean = false) : View(ctx) {
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (sign) SignOver.host(this, true) }
    override fun onDetachedFromWindow() { SignOver.host(this, false); super.onDetachedFromWindow() }
    init {
        panel.callback = this
        target.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> invalidate() }
    }
    override fun verifyDrawable(who: Drawable) = who === panel || super.verifyDrawable(who)
    override fun onDraw(c: Canvas) {
        if (dim != 0) c.drawColor(dim)
        if (sign) SignOver.draw(c, this)
        if (target.visibility != VISIBLE || target.width == 0) return
        panel.setBounds(target.left - pad, target.top - pad, target.right + pad, target.bottom + pad)
        panel.draw(c)
    }
}

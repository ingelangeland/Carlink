package no.carlink

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import androidx.core.graphics.ColorUtils

/**
 * Bakgrunnen fra Lexus-bildene: mørk, med en vannrett glød i fargen fra coveret, og avrundede hjørner.
 * Fargen følger coveret hele tiden (som resten av skjermen), og toner mykt over når den endres.
 */
class CarBackdrop(start: Int, private val radius: Float, private val border: Int, private val horizon: Float = 0.5f,
                  /** Kantene toner ut i stedet for en skarp kant (samtalevinduet). */ private val soft: Float = 0f) : Drawable() {
    private var accent = start
    private var from = start
    private var to = start
    private var changedAt = 0L
    private val check = Runnable { invalidateSelf() }

    /** Coverfargen nå, tonet over ca. 0,8 s fra den forrige. */
    private fun follow() {
        val now = android.os.SystemClock.uptimeMillis()
        val target = Ambient.theme.value.accent
        if (target != to) { from = accent; to = target; changedAt = now }
        val t = ((now - changedAt) / 800f).coerceIn(0f, 1f)
        accent = ColorUtils.blendARGB(from, to, t)
        unscheduleSelf(check)
        scheduleSelf(check, now + if (t < 1f) 16 else 1000)      // mens den toner: hvert bilde, ellers sjekk hvert sekund
    }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()
    private val r = RectF()

    private fun mix(a: Int, t: Float) = ColorUtils.blendARGB(0xFF080608.toInt(), a, t)

    override fun draw(c: Canvas) {
        val b = bounds; if (b.isEmpty) return
        follow()
        val w = b.width().toFloat(); val h = b.height().toFloat(); val hy = b.top + h * horizon
        r.set(b); clip.reset(); clip.addRoundRect(r, radius, radius, Path.Direction.CW)
        val layer = if (soft > 0f) c.saveLayer(r, null) else c.save()
        c.clipPath(clip)
        p.shader = LinearGradient(0f, b.top.toFloat(), 0f, b.bottom.toFloat(),
            intArrayOf(0xFF080608.toInt(), mix(accent, 0.30f), mix(accent, 0.55f), mix(accent, 0.18f), 0xFF080608.toInt()),
            floatArrayOf(0f, horizon * 0.55f, horizon, horizon + (1 - horizon) * 0.35f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(r, p)
        // Mørkere mot kantene
        p.shader = RadialGradient(b.exactCenterX(), hy, maxOf(w, h) * 0.75f, intArrayOf(0x00000000, 0x00000000, 0xA0000000.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(r, p)
        // Glød (uten skarpe linjer)
        for ((frac, alpha) in listOf(0.55f to 70, 0.22f to 55)) {   // bred og myk – ingen strek
            val th = h * frac
            val mid = ColorUtils.setAlphaComponent(accent, alpha)
            p.shader = LinearGradient(0f, hy - th / 2, 0f, hy + th / 2, intArrayOf(mid and 0x00FFFFFF, mid, mid and 0x00FFFFFF), null, Shader.TileMode.CLAMP)
            c.drawRect(b.left.toFloat(), hy - th / 2, b.right.toFloat(), hy + th / 2, p)
        }
        p.shader = null
        if (soft > 0f) {
            // Kantene toner ut mot gjennomsiktig
            val s = minOf(soft, w / 3, h / 3)
            val fx = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN) }
            fx.shader = LinearGradient(r.left, 0f, r.right, 0f, intArrayOf(0, -16777216, -16777216, 0), floatArrayOf(0f, s / w, 1 - s / w, 1f), Shader.TileMode.CLAMP)
            c.drawRect(r, fx)
            fx.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(0, -16777216, -16777216, 0), floatArrayOf(0f, s / h, 1 - s / h, 1f), Shader.TileMode.CLAMP)
            c.drawRect(r, fx)
        }
        c.restoreToCount(layer)
        // Kant (ingen når [border] er 0)
        if (border == 0) return
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f; p.color = border
        r.inset(0.75f, 0.75f); c.drawRoundRect(r, radius, radius, p); p.style = Paint.Style.FILL
    }

    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { p.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

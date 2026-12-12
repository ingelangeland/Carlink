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
 * Bakgrunnen fra Lexus-bildene: mørk, med en glødende vannrett lysstripe i [accent] (fargen fra coveret), og avrundede hjørner.
 */
class CarBackdrop(private val accent: Int, private val radius: Float, private val border: Int, private val horizon: Float = 0.5f) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()
    private val r = RectF()

    private fun mix(a: Int, t: Float) = ColorUtils.blendARGB(0xFF080608.toInt(), a, t)

    override fun draw(c: Canvas) {
        val b = bounds; if (b.isEmpty) return
        val w = b.width().toFloat(); val h = b.height().toFloat(); val hy = b.top + h * horizon
        r.set(b); clip.reset(); clip.addRoundRect(r, radius, radius, Path.Direction.CW)
        c.save(); c.clipPath(clip)
        p.shader = LinearGradient(0f, b.top.toFloat(), 0f, b.bottom.toFloat(),
            intArrayOf(0xFF080608.toInt(), mix(accent, 0.30f), mix(accent, 0.55f), mix(accent, 0.18f), 0xFF080608.toInt()),
            floatArrayOf(0f, horizon * 0.55f, horizon, horizon + (1 - horizon) * 0.35f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(r, p)
        // Mørkere mot kantene
        p.shader = RadialGradient(b.exactCenterX(), hy, maxOf(w, h) * 0.75f, intArrayOf(0x00000000, 0x00000000, 0xA0000000.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(r, p)
        // Lysstripe: en bred glød og tynne, skarpe linjer
        for (i in 0..2) {
            val th = h * (0.10f - i * 0.03f)
            val mid = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(accent, 0xFFFFFFFF.toInt(), 0.15f * i), 40 + i * 30)
            p.shader = LinearGradient(0f, hy - th / 2, 0f, hy + th / 2, intArrayOf(mid and 0x00FFFFFF, mid, mid and 0x00FFFFFF), null, Shader.TileMode.CLAMP)
            c.drawRect(b.left.toFloat(), hy - th / 2, b.right.toFloat(), hy + th / 2, p)
        }
        p.shader = null; p.style = Paint.Style.STROKE
        for ((d, a) in listOf(-0.012f to 110, 0f to 200, 0.016f to 110)) {
            p.strokeWidth = if (d == 0f) 2.2f else 1.2f
            p.color = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(accent, 0xFFFFFFFF.toInt(), if (d == 0f) 0.55f else 0.25f), a)
            c.drawLine(b.left.toFloat(), hy + d * h, b.right.toFloat(), hy + d * h, p)
        }
        p.style = Paint.Style.FILL
        c.restore()
        // Kant (ingen når [border] er 0)
        if (border == 0) return
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f; p.color = border
        r.inset(0.75f, 0.75f); c.drawRoundRect(r, radius, radius, p); p.style = Paint.Style.FILL
    }

    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { p.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

package no.carlink

import android.graphics.*
import android.graphics.drawable.Drawable
import kotlin.math.max

/** Bare på labgrenen: hvilken variant som prøves. Flettes aldri. */
object Lab { @Volatile var v = "" }

/** Bare labben: markeringen slik den var i 0dcc0d1. K = uten streken, L = uten skinnet. */
class ChosenJ(private val radius: Float) : Drawable() {
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint()
    private val box = RectF()
    private var made = 0
    override fun onBoundsChange(b: android.graphics.Rect) { box.set(b); glow.shader = null }
    /** Overgangene lages på nytt bare når raden får ny størrelse eller sangen ny farge. */
    private fun make(a: Int) {
        made = a
        val w = box.width(); val white = Showroom.WHITE
        glow.shader = RadialGradient(0f, 0f, 1f, Showroom.alpha(a, 0.6f), a and 0xFFFFFF, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(android.graphics.Matrix().apply { setScale(max(1f, w * 0.74f), max(1f, box.height() * 1.1f)); postTranslate(box.left + w * 0.3f, box.bottom) })
        }
        line.shader = LinearGradient(box.left, 0f, box.right, 0f, intArrayOf(0x00FFFFFF, white, Showroom.mix(a, 0.7f, white), a and 0xFFFFFF),
            floatArrayOf(0f, 0.26f, 0.45f, 0.92f), Shader.TileMode.CLAMP)
    }
    override fun draw(c: Canvas) {
        val a = Ambient.theme.value.accent
        if (glow.shader == null || made != a) make(a)
        if (Lab.v != "L") c.drawRoundRect(box, radius, radius, glow)
        if (Lab.v != "K") c.drawRect(box.left, box.bottom - 2 * Ui.density, box.right, box.bottom, line)
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}


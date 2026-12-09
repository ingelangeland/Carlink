package no.carlink

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/**
 * Mørk flate uten skarp kant: kantene fader mykt ut over [featherPx] (som en uskarp skygge).
 * Brukes bak klokka, så den smelter inn i coveret i bakgrunnen.
 */
class SoftPanelDrawable(color: Int, private val radiusPx: Float, private val featherPx: Float) : Drawable() {

    /** Bare farge og gjennomsiktighet – selve formen er et ferdig bilde (se [mask]). */
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.color = color }
    private val dst = RectF()

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        dst.set(b)
        canvas.drawBitmap(mask(b.width(), b.height(), radiusPx, featherPx), null, dst, paint)
    }

    companion object {
        private const val SCALE = 0.5f     // formen er uskarp, så halv oppløsning ser likt ut
        private val masks = android.util.LruCache<String, Bitmap>(24)

        /**
         * Formen (uten farge) som et lite gjennomsiktighetsbilde. Uskarpheten er tung å regne ut, så den gjøres
         * én gang per størrelse i stedet for hver gang skjermen tegnes eller coveret bytter farge.
         */
        private fun mask(w: Int, h: Int, radius: Float, feather: Float): Bitmap {
            val key = "$w,$h,$radius,$feather"
            masks.get(key)?.let { return it }
            val bmp = Bitmap.createBitmap((w * SCALE).toInt().coerceAtLeast(1), (h * SCALE).toInt().coerceAtLeast(1), Bitmap.Config.ALPHA_8)
            val c = Canvas(bmp)
            c.scale(bmp.width / w.toFloat(), bmp.height / h.toFloat())
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(feather, BlurMaskFilter.Blur.NORMAL) }
            // Trekk inn med uskarphets-bredden, så hele fadingen havner innenfor viewet
            c.drawRoundRect(RectF(feather, feather, w - feather, h - feather), radius, radius, p)
            masks.put(key, bmp)
            return bmp
        }
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter; invalidateSelf() }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

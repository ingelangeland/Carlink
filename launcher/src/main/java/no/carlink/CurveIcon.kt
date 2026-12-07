package no.carlink

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable

/**
 * Liten kurve i et valg (Settings): viser lysnivået over tid, så du ser hva valget gjør uten å lese.
 * [level] gir lysnivået (0 = mørkt, 1 = lyst) for tid 0–1.
 */
class CurveIcon(private val level: (Double) -> Double, color: Int, density: Float) : Drawable() {
    private val w = (32 * density).toInt()
    private val h = (22 * density).toInt()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 2f * density; this.color = color
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val base = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1f * density; this.color = (color and 0x00FFFFFF) or 0x40000000 }

    override fun getIntrinsicWidth() = w
    override fun getIntrinsicHeight() = h

    override fun draw(c: Canvas) {
        val b = bounds
        val pad = line.strokeWidth
        val left = b.left + pad; val right = b.right - pad
        val top = b.top + pad; val bottom = b.bottom - pad
        c.drawLine(left, bottom, right, bottom, base)   // svak grunnlinje (mørkt)
        val p = Path()
        for (i in 0..24) {
            val t = i / 24.0
            val x = left + (right - left) * t.toFloat()
            val y = bottom - (bottom - top) * level(t).toFloat().coerceIn(0f, 1f)
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        c.drawPath(p, line)
    }

    override fun setAlpha(alpha: Int) { line.alpha = alpha }
    override fun setColorFilter(cf: ColorFilter?) { line.colorFilter = cf }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

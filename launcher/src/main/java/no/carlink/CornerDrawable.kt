package no.carlink

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable

/**
 * Runde hjørner ([RoundCorners]) på noe som fyller hele skjermen, lagt oppå det som forgrunn: billigere enn å klippe bildet for hver tegning. Bare de fire små
 * hjørnene tegnes, ikke en flate over hele skjermen.
 */
class CornerDrawable : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = RoundCorners.COLOR }
    private val corners = Array(4) { Path() }

    override fun onBoundsChange(b: Rect) {
        val r = RoundCorners.radius(b.width(), b.height())
        for (i in 0..3) {
            // Fra hjørnet, langs kanten til der buen begynner, og buen tilbake
            val left = i % 2 == 0; val up = i < 2
            val x = (if (left) b.left else b.right).toFloat(); val y = (if (up) b.top else b.bottom).toFloat()
            val cx = if (left) x + r else x - r; val cy = if (up) y + r else y - r
            corners[i].apply { rewind(); moveTo(x, y); lineTo(cx, y); arcTo(cx - r, cy - r, cx + r, cy + r, if (up) 270f else 90f, if (left == up) -90f else 90f, false); close() }
        }
    }
    override fun draw(c: Canvas) { for (p in corners) c.drawPath(p, paint) }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT

    companion object {
        /** Har hjemmeskjermen runde hjørner? I Showroom og «Classic, new menu», ikke i gamle Classic. */
        fun on(ctx: Context) = CarLook.theme(ctx) != 0
    }
}

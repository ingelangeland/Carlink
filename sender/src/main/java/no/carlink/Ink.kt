package no.carlink

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.view.View
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.PathParser

/** Farger, skrift og lys i telefonappen: samme stil som Showroom på bilskjermen (tegningen i PLAN 2.63). Alle mål er dp på tegningen. */
object Ink {
    const val GREEN = 0xFF3EDB7C.toInt(); const val BLUE = 0xFF4AA8FF.toInt(); const val ORANGE = 0xFFFFB04A.toInt()
    const val YELLOW = 0xFFF2C94C.toInt(); const val LILAC = 0xFFA98BFF.toInt(); const val GREY = 0xFF8D97A5.toInt()
    const val CALM = 0xFF66707E.toInt()                     // himmelen når bilen ikke er der
    const val WHITE = 0xFFFFFFFF.toInt(); const val BLACK = 0xFF000000.toInt(); const val SUB = 0xFFC3C8D0.toInt()
    const val FINE = 0xFF6FE59A.toInt(); const val MISSING = 0xFFFFC36B.toInt()

    val narrow: Typeface by lazy { Typeface.create("sans-serif-condensed", Typeface.BOLD) }
    val plain: Typeface by lazy { Typeface.create("sans-serif", Typeface.NORMAL) }
    val medium: Typeface by lazy { Typeface.create("sans-serif-medium", Typeface.NORMAL) }

    /** [share] av [color] blandet i [into] (0–1). */
    fun mix(color: Int, share: Float, into: Int) = ColorUtils.blendARGB(into, color, share)
    fun alpha(color: Int, a: Float) = ColorUtils.setAlphaComponent(color, (a * 255 + 0.5f).toInt())

    // ---- skinnet rundt en flate: regnes ut én gang per størrelse, i kvart oppløsning, og farges når det tegnes

    private const val SMALL = 4
    private val halos = object : LruCache<String, Bitmap>(256 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount }
    private val tint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val to = RectF()

    /** Som «box-shadow: 0 0 [blur] [color]» i tegningen. */
    fun halo(c: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float, blur: Float, color: Int, a: Float) {
        val w = r - l; val h = b - t
        if (w < 1 || h < 1 || a <= 0) return
        val key = "${w.toInt()},${h.toInt()},${radius.toInt()},${blur.toInt()}"
        val bmp = halos.get(key) ?: Bitmap.createBitmap(((w + 2 * blur) / SMALL).toInt() + 1, ((h + 2 * blur) / SMALL).toInt() + 1, Bitmap.Config.ALPHA_8).also {
            val s = 1f / SMALL
            Canvas(it).drawRoundRect(blur * s, blur * s, (blur + w) * s, (blur + h) * s, radius * s, radius * s,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(((blur * s / 2 - 0.5f) / 0.57735f).coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL) })
            halos.put(key, it)
        }
        tint.color = alpha(color, a)
        to.set(l - blur, t - blur, l - blur + bmp.width * SMALL, t - blur + bmp.height * SMALL)
        c.drawBitmap(bmp, null, to, tint)
    }

    /** Rund flekk som toner ut mot kanten, strukket til en ellipse. */
    fun oval(x: Float, y: Float, rx: Float, ry: Float, colors: IntArray, stops: FloatArray? = null): Shader =
        RadialGradient(0f, 0f, 1f, colors, stops, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(rx, ry); postTranslate(x, y) }) }

    /** Strek under radene: lys til venstre, borte til høyre. */
    fun fade(l: Float, r: Float): Shader = LinearGradient(l, 0f, r, 0f, intArrayOf(0x4DFFFFFF, 0x1FFFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
}

/** Ikonene på tegningen (24 × 24), tegnet rett fra streken. */
enum class Glyph(data: String) {
    HOME("M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z"), PREV("M6 6h2v12H6zM9.5 12l8.5 6V6z"), NEXT("M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z"),
    PAUSE("M6 19h4V5H6v14zM14 5v14h4V5h-4z"), PLAY("M8 5v14l11-7z"),
    SHARE("M16 5l-1.42 1.42-1.59-1.59V16h-1.98V4.83L9.42 6.42 8 5l4-4 4 4zm4 5v11c0 1.1-.9 2-2 2H6a2 2 0 0 1-2-2V10c0-1.11.89-2 2-2h3v2H6v11h12V10h-3V8h3a2 2 0 0 1 2 2z"),
    LOG("M14 2H6c-1.1 0-1.99.9-1.99 2L4 20c0 1.1.89 2 1.99 2H18c1.1 0 2-.9 2-2V8l-6-6zM16 18H8v-2h8v2zM16 14H8v-2h8v2zM13 9V3.5L18.5 9H13z"),
    TUNE("M3 17v2h6v-2H3zM3 5v2h10V5H3zM13 21v-2h8v-2h-8v-2h-2v6h2zM7 9v2H3v2h4v2h2V9H7zM21 13v-2H11v2h10zM15 9h2V7h4V5h-4V3h-2v6z"),
    NOTE("M12 3v10.55A4 4 0 1 0 14 17V7h4V3h-6z"), BOLT("M7 2v11h3v9l7-12h-4l4-8z"),
    SHIELD("M12 1L3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4zm-2 16l-4-4 1.41-1.41L10 14.17l6.59-6.59L18 9l-8 8z"),
    WIFI("M1 9l2 2a12.7 12.7 0 0 1 18 0l2-2C16.93 2.93 7.08 2.93 1 9zm8 8l3 3 3-3a4.24 4.24 0 0 0-6 0zm-4-4l2 2a7.07 7.07 0 0 1 10 0l2-2C15.14 9.14 8.87 9.14 5 13z"),
    BLUETOOTH("M17.71 7.71L12 2h-1v7.59L6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 11 14.41V22h1l5.71-5.71L13.41 12l4.3-4.29zM13 5.83l1.88 1.88L13 9.59V5.83zm1.88 10.46L13 18.17v-3.76l1.88 1.88z"),
    DOWN("M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z"), RIGHT("M10 6L8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z"),
    BACK("M15.41 7.41L14 6l-6 6 6 6 1.41-1.41L10.83 12z"), CHECK("M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z"), OPEN("M7 10l5 5 5-5z");

    val path: android.graphics.Path by lazy { PathParser.createPathFromPathData(data) }

    fun draw(c: Canvas, x: Float, y: Float, size: Float, p: Paint) {
        c.save(); c.translate(x, y); c.scale(size / 24, size / 24); c.drawPath(path, p); c.restore()
    }
}

/** Et ikon som flate for ImageView. */
class GlyphIcon(private val g: Glyph, private val dp: Int, color: Int) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    override fun getIntrinsicWidth() = dp.dp
    override fun getIntrinsicHeight() = dp.dp
    override fun draw(c: Canvas) = g.draw(c, bounds.left.toFloat(), bounds.top.toFloat(), bounds.width().toFloat(), p)
    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(f: ColorFilter?) { p.colorFilter = f }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Bakgrunnen: mørkt gulv med et svakt skinn, og en himmel øverst i fargen til det som gjelder ([set]). Står stille. */
class Sky(ctx: Context) : View(ctx) {
    private val floor = Paint(); private val glow = Paint(); private val sky = Paint()
    private val tall = 230.dp
    private var color = 0

    fun set(c: Int) { if (c == color) return; color = c; paint(); invalidate() }

    private fun paint() {
        sky.shader = LinearGradient(0f, 0f, 0f, tall.toFloat(), intArrayOf(Ink.alpha(color, 0.36f), Ink.alpha(color, 0.10f), Ink.alpha(color, 0f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        floor.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(0xFF0C1016.toInt(), 0xFF080A0E.toInt(), 0xFF040506.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        glow.shader = Ink.oval(w * 0.74f, h * 0.4f, w * 0.9f, h * 0.34f, intArrayOf(0x382B5F66, 0x002B5F66))
    }
    override fun onDraw(c: Canvas) {
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), floor)
        c.drawRect(0f, height * 0.06f, width.toFloat(), height * 0.74f, glow)
        c.drawRect(0f, 0f, width.toFloat(), tall.toFloat(), sky)
    }
}

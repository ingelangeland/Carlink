package no.carlink

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Felles grunnlag for utseendet «Showroom» (UTSEENDE-SHOWROOM.md): farger, skrift, gulv, lys, speiling og knapper.
 * Alle mål er punkter på tegningen (1920 × 720); flaten skaleres én gang ([HotPane.k]).
 * Lys og speiling er ferdige bilder som bare flyttes, strekkes og tones. Ingenting her er i minnet før Showroom er valgt og noe tegnes.
 */
object Showroom {
    const val W = 1920f
    const val H = 720f
    const val WHITE = -1
    /** Forklaringer. */
    const val SUB = 0xFFDCDEE3.toInt()
    /** Det som ikke er valgt i linjen øverst. */
    const val QUIET = 0xFFC9CCD2.toInt()
    const val GREEN = 0xFF5ADC8C.toInt()
    const val AMBER = 0xFFFFC83D.toInt()
    /** Bryter og glider som er av. */
    const val TRACK = 0xFF3C3F46.toInt()
    private const val INK = 0xFF08090B.toInt()

    const val PINK = 0xFFFF4F9A.toInt(); const val ORANGE = 0xFFFFB02E.toInt(); const val BLUE = 0xFF4AA8FF.toInt(); const val VIOLET = 0xFF9A6BFF.toInt()
    const val TEAL = 0xFF2FD6C4.toInt(); const val RED = 0xFFFF6A52.toInt(); const val LIME = 0xFF5FE07A.toInt(); const val SILVER = 0xFFC3CDDB.toInt()

    /** Fargen til hver kategori i menyen, i rekkefølgen de står. */
    val groupColors = intArrayOf(PINK, ORANGE, BLUE, VIOLET, TEAL, RED, LIME, SILVER)

    /** Uten cover: faste turkise farger på gulvet. */
    val FLOOR = Ambient.Theme(0xFF4FC9B8.toInt(), 0xFF0C0D10.toInt(), 0xFFA78CC8.toInt(), 0xFF62DBE2.toInt())

    val narrow: Typeface by lazy { Typeface.create("sans-serif-condensed", Typeface.BOLD) }
    val narrowPlain: Typeface by lazy { Typeface.create("sans-serif-condensed", Typeface.NORMAL) }
    val plain: Typeface by lazy { Typeface.create("sans-serif", Typeface.NORMAL) }

    /** Punkter på skjermen per punkt på tegningen. */
    fun scale(w: Int, h: Int) = min(w / W, h / H).takeIf { it > 0f } ?: 1f

    /** Androids animasjoner er på (Settings → Screen → Display → Animation speed). */
    fun moves(ctx: Context) = ctx.prefs().getInt("sysAnim", 0) != 2 &&
        (android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled())

    /** [share] av fargen, resten nesten svart. */
    fun mix(color: Int, share: Float, base: Int = INK) = ColorUtils.blendARGB(base, color or 0xFF000000.toInt(), share)
    fun alpha(color: Int, a: Float) = (color and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).roundToInt() shl 24)

    /** Så mye av [color] at hvit tekst oppå fortsatt er lett å lese (kontrast 4,5 der teksten begynner). */
    fun shareFor(color: Int, wanted: Float): Float {
        var s = wanted
        while (s > 0.1f && ColorUtils.calculateContrast(WHITE, mix(color, s * 0.88f)) < 4.6) s -= 0.02f
        return s
    }

    // ---------------------------------------------------------------- skrift

    fun text(size: Float, color: Int = WHITE, font: Typeface = narrow) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textSize = size; this.color = color; typeface = font
    }
    /** Fra midten av linjen til grunnlinjen. */
    fun TextPaint.base() = -(ascent() + descent()) / 2

    /** [line] = linjehøyde som andel av skriften (1,25 for forklaringer). */
    fun layout(t: CharSequence, p: TextPaint, width: Float, line: Float = 0f, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): StaticLayout {
        val natural = p.descent() - p.ascent()
        return StaticLayout.Builder.obtain(t, 0, t.length, p, max(1, width.toInt())).setAlignment(align).setIncludePad(false)
            .setLineSpacing(if (line > 0f) max(0f, line * p.textSize - natural) else 0f, 1f).build()
    }
    fun StaticLayout.widest(): Float { var w = 0f; for (i in 0 until lineCount) w = max(w, getLineWidth(i)); return w }

    // ---------------------------------------------------------------- gulvet

    /** Gulvet i menyen: svart, med et svakt skjær nederst (der bilen står). Tegnet i kode – ikke klippet fra et bilde. */
    fun menuFloor(): Drawable = Floor(intArrayOf(0, 0, 6, 18, 25, 28, 25).map { grey(it) }.toIntArray(), floatArrayOf(0f, 0.83f, 0.865f, 0.895f, 0.93f, 0.965f, 1f))
    /** Gulvet i All apps og «What is wrong?». */
    fun roomFloor(): Drawable = Floor(intArrayOf(grey(0), grey(0), ROOM_LOW), floatArrayOf(0f, ROOM_FROM, 1f))
    private const val ROOM_LOW = 0xFF19191B.toInt(); private const val ROOM_FROM = 0.45f
    /** Fargen på det gulvet, [y] = 0 øverst og 1 nederst. */
    fun roomAt(y: Float) = ColorUtils.blendARGB(grey(0), ROOM_LOW, ((y - ROOM_FROM) / (1 - ROOM_FROM)).coerceIn(0f, 1f))
    private fun grey(v: Int) = 0xFF000000.toInt() or (v shl 16) or (v shl 8) or v

    private class Floor(private val colors: IntArray, private val at: FloatArray) : Drawable() {
        private val p = Paint(Paint.DITHER_FLAG)
        override fun onBoundsChange(b: Rect) { p.shader = LinearGradient(0f, b.top.toFloat(), 0f, b.bottom.toFloat(), colors, at, Shader.TileMode.CLAMP) }
        override fun draw(c: Canvas) = c.drawRect(bounds, p)
        override fun setAlpha(alpha: Int) { p.alpha = alpha; invalidateSelf() }
        override fun setColorFilter(f: ColorFilter?) { p.colorFilter = f }
        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.OPAQUE
    }

    // ---------------------------------------------------------------- lyset (ferdige former uten farge)

    private val brush = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()

    /** Rund flekk som toner jevnt ut mot kanten. Alt lys på gulvet er denne, strukket. */
    private val spot: Bitmap by lazy {
        Bitmap.createBitmap(128, 128, Bitmap.Config.ALPHA_8).also {
            Canvas(it).drawRect(0f, 0f, 128f, 128f, Paint().apply { shader = RadialGradient(64f, 64f, 64f, 0xFF000000.toInt(), 0, Shader.TileMode.CLAMP) })
        }
    }
    fun spot(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, color: Int, a: Float) {
        if (a <= 0f) return
        brush.color = alpha(color, a); dst.set(x - rx, y - ry, x + rx, y + ry)
        c.drawBitmap(spot, null, dst, brush)
    }

    /** Strek som toner ut mot begge sider (taklinjen på knappene), og strek som toner ut mot høyre (under radene). */
    private fun ramp(vararg stops: Pair<Float, Float>) = Bitmap.createBitmap(256, 1, Bitmap.Config.ALPHA_8).also { b ->
        Canvas(b).drawRect(0f, 0f, 256f, 1f, Paint().apply {
            shader = LinearGradient(0f, 0f, 256f, 0f, stops.map { alpha(0, it.second) }.toIntArray(), stops.map { it.first }.toFloatArray(), Shader.TileMode.CLAMP)
        })
    }
    private val roof: Bitmap by lazy { ramp(0f to 0f, 0.03f to 0f, 0.34f to 1f, 0.58f to 1f, 0.97f to 0f, 1f to 0f) }
    private val under: Bitmap by lazy { ramp(0f to 0.3f, 0.6f to 0.1f, 1f to 0f) }
    fun roofLine(c: Canvas, l: Float, t: Float, r: Float) { brush.color = alpha(WHITE, 0.8f); dst.set(l, t, r, t + 2); c.drawBitmap(roof, null, dst, brush) }
    fun underLine(c: Canvas, l: Float, t: Float, r: Float) { brush.color = WHITE; dst.set(l, t, r, t + 2); c.drawBitmap(under, null, dst, brush) }

    private val shapes = object : LruCache<String, Bitmap>(1_500) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount / 1024 + 1 }

    /** Skinnet rundt en avrundet flate, laget én gang per størrelse i halv oppløsning (det er bare en myk form). */
    fun halo(c: Canvas, r: RectF, radius: Float, blur: Float, color: Int, a: Float, dy: Float = 0f) {
        if (a <= 0f) return
        val key = "h${r.width().toInt()},${r.height().toInt()},$radius,$blur"
        val b = shapes.get(key) ?: run {
            val w = r.width() + 2 * blur; val h = r.height() + 2 * blur
            Bitmap.createBitmap(max(1, (w / 2).toInt()), max(1, (h / 2).toInt()), Bitmap.Config.ALPHA_8).also { bmp ->
                Canvas(bmp).apply { scale(bmp.width / w, bmp.height / h) }.drawRoundRect(RectF(blur, blur, w - blur, h - blur), radius, radius,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(blur * 0.8f, BlurMaskFilter.Blur.NORMAL) })
                shapes.put(key, bmp)
            }
        }
        brush.color = alpha(color, a); dst.set(r.left - blur, r.top - blur + dy, r.right + blur, r.bottom + blur + dy)
        c.drawBitmap(b, null, dst, brush)
    }

    /** Skinnet rundt et navn under musa: lages første gang, i halv oppløsning. ([x], [y]) = hjørnet til [t]. */
    fun halo(c: Canvas, t: StaticLayout, x: Float, y: Float, color: Int, a: Float) {
        if (a <= 0f) return
        val key = "t${t.text}|${t.paint.textSize}|${t.width}|${t.alignment}"
        val b = shapes.get(key) ?: run {
            val w = t.width + 2 * GLOW; val h = t.height + 2 * GLOW
            Bitmap.createBitmap((w / 2).toInt(), (h / 2).toInt(), Bitmap.Config.ALPHA_8).also { bmp ->
                val p = t.paint; val old = p.maskFilter
                p.maskFilter = BlurMaskFilter(GLOW * 0.62f, BlurMaskFilter.Blur.NORMAL)
                Canvas(bmp).apply { scale(0.5f, 0.5f); translate(GLOW, GLOW) }.let { t.draw(it) }
                p.maskFilter = old
                shapes.put(key, bmp)
            }
        }
        brush.color = alpha(color, a); dst.set(x - GLOW, y - GLOW, x + t.width + GLOW, y + t.height + GLOW)
        c.drawBitmap(b, null, dst, brush)
    }
    private const val GLOW = 26f

    /** Navnet under et ikon, med midten i ([x], [y]). Vokser og lyser under musa; [glow] = hvor sterkt skinnet er. */
    fun name(c: Canvas, t: StaticLayout, x: Float, y: Float, color: Int, hot: Float, glow: Float, grow: Float = 0.1f) {
        c.save()
        c.scale(1 + grow * hot, 1 + grow * hot, x, y)
        val l = x - t.width / 2f; val top = y - t.height / 2f
        halo(c, t, l, top, color, 0.85f * min(glow, 1f))
        c.translate(l, top); t.draw(c)
        c.restore()
    }
    /** Én linje, akkurat så bred som teksten. */
    fun line(t: String, p: TextPaint) = layout(t, p, kotlin.math.ceil(p.measureText(t)) + 1, align = Layout.Alignment.ALIGN_CENTER)

    /** Slipp formene når menyen lukkes. De lages på nytt på noen millisekunder. */
    fun release() = shapes.evictAll()

    // ---------------------------------------------------------------- ikoner med glans og speiling

    /** Et ferdig bilde: ikonet [size] stort, og speilingen [gap] under. */
    class Pic(private val icon: Bitmap, private val mirror: Bitmap?, val size: Float, private val gap: Float, private val tail: Float) {
        private val p = Paint(Paint.FILTER_BITMAP_FLAG)
        private val d = RectF()
        fun draw(c: Canvas, x: Float, y: Float, a: Float = 1f) {
            p.alpha = (a * 255).roundToInt()
            d.set(x, y, x + size, y + size); c.drawBitmap(icon, null, d, p)
            mirror?.let { d.set(x, y + size + gap, x + size, y + size + gap + tail); c.drawBitmap(it, null, d, p) }
        }
    }

    /** Glansen over ikonene: lys øverst, mørkere nederst. */
    enum class Gloss(val top: Float, val mid: Float, val at: Float, val low: Float) { HOME(0.78f, 0.12f, 0.6f, 0.12f), MENU(0.9f, 0.1f, 0.62f, 0.2f), ROOM(0.55f, 0.1f, 0.5f, 0.12f) }

    /**
     * [color] = null: ikonet beholder fargene sine. [px] = punkter på skjermen per punkt på tegningen; bildet lages litt større, så det er
     * skarpt også når det vokser under musa. [tail] = 0: ingen speiling.
     */
    fun pic(d: Drawable, size: Float, color: Int?, gloss: Gloss?, px: Float, gap: Float = 14f, tail: Float = 48f, strength: Float = 0.26f): Pic {
        val n = max(1, (size * px * 1.18f).roundToInt())
        val icon = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        Canvas(icon).let { c ->
            d.setBounds(0, 0, n, n); d.draw(c)
            if (color != null) c.drawColor(color, PorterDuff.Mode.SRC_IN)
            if (gloss != null) c.drawRect(0f, 0f, n.toFloat(), n.toFloat(), Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
                shader = LinearGradient(0f, n / 24f, 0f, n * 23 / 24f, intArrayOf(alpha(WHITE, gloss.top), alpha(WHITE, gloss.mid), alpha(0, gloss.low)),
                    floatArrayOf(0f, gloss.at, 1f), Shader.TileMode.CLAMP)
            })
        }
        return Pic(icon, if (tail > 0f) mirror(n, tail / size, strength) { it.drawBitmap(icon, 0f, 0f, null) } else null, size, gap, tail)
    }

    /** Speilingen under noe som er [n] × [n]: de nederste [share], opp ned, og tonet ut nedover. */
    fun mirror(n: Int, share: Float, strength: Float, draw: (Canvas) -> Unit): Bitmap {
        val h = max(1, (n * share).roundToInt())
        return Bitmap.createBitmap(n, h, Bitmap.Config.ARGB_8888).also { b ->
            Canvas(b).apply {
                save(); translate(0f, n.toFloat()); scale(1f, -1f); draw(this); restore()
                drawRect(0f, 0f, n.toFloat(), h.toFloat(), Paint().apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                    shader = LinearGradient(0f, 0f, 0f, h.toFloat(), alpha(0, strength), 0, Shader.TileMode.CLAMP)
                })
            }
        }
    }

    // ---------------------------------------------------------------- knapper

    const val GREY_TOP = 0xFF41444C.toInt(); const val GREY_MID = 0xFF24262B.toInt(); const val GREY_LOW = 0xFF191A1E.toInt()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val shaders = LruCache<String, Shader>(32)
    private fun down(h: Float, vararg s: Pair<Float, Int>): Shader {
        val key = "$h" + s.joinToString("") { ",${it.second}" }
        return shaders.get(key) ?: LinearGradient(0f, 0f, 0f, h, s.map { it.second }.toIntArray(), s.map { it.first }.toFloatArray(), Shader.TileMode.CLAMP).also { shaders.put(key, it) }
    }

    /**
     * Flaten til en knapp: farge ovenfra og ned, taklinje og skinn rundt. [warm] = hvor mye av den lysere utgaven (under musa) som vises.
     * [low] er fargen nederst; med [mid] går den innom den på veien (grå knapper).
     */
    fun plate(c: Canvas, r: RectF, radius: Float, top: Int, low: Int, mid: Int? = null, halo: Int = 0, haloA: Float = 0f, warm: Float = 0f, blur: Float = 24f) {
        halo(c, r, radius, blur, halo, haloA, blur * 0.2f)
        c.save(); c.translate(r.left, r.top)
        dst.set(0f, 0f, r.width(), r.height())
        fill.alpha = 255
        fill.shader = if (mid == null) down(r.height(), 0f to top, 1f to low) else down(r.height(), 0f to top, 0.6f to mid, 1f to low)
        c.drawRoundRect(dst, radius, radius, fill)
        if (warm > 0f) {
            fill.shader = down(r.height(), 0f to 0xFF686D79.toInt(), 1f to 0xFF3B3E47.toInt()); fill.alpha = (min(1f, warm) * 255).toInt()
            c.drawRoundRect(dst, radius, radius, fill); fill.alpha = 255
        }
        // På små knapper bare over den rette delen av kanten
        val round = if (r.width() < 8 * radius) radius * 0.7f else 0f
        if (r.width() > 2.2f * radius) roofLine(c, round, 0f, r.width() - round)
        c.restore()
    }

    /**
     * En knapp med taklinje. [chosen] = fylt med [color]. [hot] = hvor langt den har vokst under musa (0–1).
     * Bare det tegnede vokser; trykkflaten er en egen flate som står stille ([HotPane]).
     */
    fun button(c: Canvas, r: RectF, label: String, p: TextPaint, chosen: Boolean, color: Int, hot: Float, radius: Float = 20f,
               grow: Float = 0.1f, icon: Drawable? = null) {
        c.save()
        val s = 1 + grow * hot
        c.scale(s, s, r.centerX(), r.centerY())
        val share = if (chosen) shareFor(color, 0.58f) else 0f
        if (chosen) plate(c, r, radius, mix(color, share), mix(color, share * 0.59f), halo = color, haloA = 0.5f + 0.3f * hot)
        else {
            plate(c, r, radius, GREY_TOP, GREY_LOW, GREY_MID, warm = hot)
        }
        c.translate(r.left, r.top)
        val iw = icon?.let { it.intrinsicWidth + 12f } ?: 0f
        val x = (r.width() - p.measureText(label) - iw) / 2
        icon?.let { val y = ((r.height() - it.intrinsicHeight) / 2).toInt(); it.setBounds(x.toInt(), y, x.toInt() + it.intrinsicWidth, y + it.intrinsicHeight); it.draw(c) }
        c.drawText(label, x + iw, r.height() / 2 + p.base(), p)
        c.restore()
    }

    /** Knapp uten flate: bare lyset ovenfra som toner ut mot sidene og bunnen (åpne-måtene i All apps). */
    fun quietButton(c: Canvas, r: RectF, label: String, p: TextPaint, hot: Float, radius: Float = 22f, grow: Float = 0.06f) {
        c.save()
        val s = 1 + grow * hot
        c.scale(s, s, r.centerX(), r.centerY())
        brush.color = WHITE; dst.set(r)
        c.drawBitmap(fall(r.width(), r.height(), radius, false), null, dst, brush)
        val a = min(1f, hot)
        if (a > 0f) { brush.color = alpha(WHITE, a); dst.set(r); c.drawBitmap(fall(r.width(), r.height(), radius, true), null, dst, brush) }
        roofLine(c, r.left, r.top, r.right)
        c.drawText(label, r.centerX() - p.measureText(label) / 2, r.centerY() + p.base(), p)
        c.restore()
    }
    private fun fall(w: Float, h: Float, radius: Float, bright: Boolean): Bitmap {
        val key = "f${w.toInt()},${h.toInt()},$radius,$bright"
        return shapes.get(key) ?: Bitmap.createBitmap((w / 2).toInt(), (h / 2).toInt(), Bitmap.Config.ARGB_8888).also { b ->
            val rx = w * if (bright) 0.70f else 0.64f; val ry = h * if (bright) 1.16f else 1.04f
            val sh = if (bright) RadialGradient(0f, 0f, 1f, intArrayOf(0xC7B0B8CA.toInt(), 0xA86C7281.toInt(), 0x8F3A3E48.toInt(), 0x003A3E48), floatArrayOf(0f, 0.38f, 0.7f, 1f), Shader.TileMode.CLAMP)
                else RadialGradient(0f, 0f, 1f, intArrayOf(0x9E747985.toInt(), 0x8542454E.toInt(), 0x6B202227, 0x00202227), floatArrayOf(0f, 0.38f, 0.68f, 1f), Shader.TileMode.CLAMP)
            sh.setLocalMatrix(android.graphics.Matrix().apply { setScale(rx, ry); postTranslate(w / 2, 0f) })
            Canvas(b).apply { scale(0.5f, 0.5f) }.drawRoundRect(RectF(0f, 0f, w, h), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = sh })
            shapes.put(key, b)
        }
    }

    /** Hvor lenge «What is wrong?» står: streken toner inn fra venstre. */
    fun timeline(c: Canvas, to: Float, width: Float, h: Float, color: Int) {
        fill.alpha = 255; fill.shader = null; fill.color = 0xFF26272B.toInt()
        dst.set(0f, 0f, width, h); c.drawRoundRect(dst, h / 2, h / 2, fill)
        if (to < h) return
        fill.color = WHITE; fill.shader = LinearGradient(0f, 0f, to, 0f, color and 0xFFFFFF, color or 0xFF000000.toInt(), Shader.TileMode.CLAMP)
        dst.set(0f, 0f, to, h); c.drawRoundRect(dst, h / 2, h / 2, fill); fill.shader = null
    }

    /** Lyset på gulvet under et ikon: en hvit strek og et bredt skinn i fargen. [hot] som i [button]. */
    fun floorLight(c: Canvas, x: Float, y: Float, half: Float, color: Int, hot: Float, wide: Float = 0.48f, core: Float = 3.2f, tall: Float = 24f) {
        val h = hot; val g = min(h, 1f)
        spot(c, x, y + 2f, half * 2 * wide * (1 + 0.2f * g), tall * (1 + 0.5f * g), color, 0.66f + 0.24f * h)
        spot(c, x, y, half * 0.68f * (1 + 0.2f * g), core * (1 + 0.4f * g), WHITE, 0.9f + 0.1f * g)
    }
}

/**
 * En tegnet flate med knapper. Alt synlig tegnes av flaten selv ([paint]); hver knapp er en gjennomsiktig [Hot] oppå, og det er den musa,
 * magneten og fingeren treffer. Når innholdet vokser under musa, står trykkflaten – og alle naboene – helt stille.
 */
abstract class HotPane(ctx: Context) : ViewGroup(ctx) {
    /** Punkter på skjermen per punkt på tegningen. */
    var k = 1f
        set(v) { if (field != v) { field = v; requestLayout(); invalidate() } }
    val hots = ArrayList<Hot>()
    /** Trykk på flaten mellom knappene stopper her (ellers går de videre til det som ligger bak). */
    protected var swallow = false
    /** Trykket utføres i det fingeren slippes, ikke like etterpå: det neste trykket skal treffe det som da står der, også når begge ligger i kø. */
    protected var atOnce = false
    private var steppedAt = 0L
    private var kept: List<Triple<String, RectF, Float>> = emptyList()

    init { setWillNotDraw(false) }

    class Hot(ctx: Context, val pane: HotPane, name: String) : View(ctx), Hover.Target {
        var name = name
            internal set
        /** Plassen på tegningen, regnet fra hjørnet av flaten. */
        val box = RectF()
        /** Hvor langt den har vokst, 0–1. */
        var grown = 0f
        override var under = false
            set(v) { if (field != v) { field = v; pane.woken(this) } }
        val wanted get() = if (under || isPressed) 1f else 0f
        val eased get() = 1 - (1 - grown) * (1 - grown)
        override fun onHoverChanged(hovered: Boolean) {
            super.onHoverChanged(hovered)
            if (!Hover.mouse(context)) Hover.point(if (hovered) this else null, this)
        }
        private var letGo = false
        override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
            letGo = pane.atOnce && e.actionMasked == android.view.MotionEvent.ACTION_UP
            return try { super.onTouchEvent(e) } finally { letGo = false }
        }
        /** Android legger selve trykket i kø; går ikke det, utføres det med en gang (View.onTouchEvent). */
        override fun post(r: Runnable) = if (letGo) false else super.post(r)
        override fun setPressed(p: Boolean) { val was = isPressed; super.setPressed(p); if (was != p) { pane.woken(this) } }
    }

    /** Ny knapp. Står det en med samme navn på samme sted fra før (siden er bare tegnet på nytt), fortsetter den der den var. */
    fun hot(name: String, l: Float, t: Float, r: Float, b: Float, long: (() -> Unit)? = null, click: () -> Unit): Hot = Hot(context, this, name).also { h ->
        h.box.set(l, t, r, b)
        kept.firstOrNull { it.first == name && it.second == h.box }?.let { h.grown = it.third }
        h.contentDescription = name
        h.setOnClickListener { click() }
        if (long != null) h.setOnLongClickListener { long(); true }
        hots += h; addView(h)
    }

    /** Den samme knappen med nytt innhold, etter [clearHots]: musa, veksten og et trykk som er i gang, merker ingenting. Trykket gjør det nye. */
    protected fun keep(h: Hot, name: String, l: Float, t: Float, r: Float, b: Float, click: () -> Unit): Hot {
        h.name = name; h.contentDescription = name; h.box.set(l, t, r, b)
        h.setOnClickListener { click() }
        h.visibility = VISIBLE
        hots += h
        return h
    }

    /** [stay] blir stående på flaten, og skal ha nytt innhold ([keep]). */
    fun clearHots(stay: Collection<Hot> = emptyList()) {
        kept = hots.map { Triple(it.name, RectF(it.box), it.grown) }
        hots.forEach { if (it !in stay) removeView(it) }
        hots.clear(); requestLayout()
    }
    fun move(h: Hot, l: Float, t: Float, r: Float, b: Float) { h.box.set(l, t, r, b); requestLayout() }

    /** Knappene har flyttet seg uten ny layout (rulling, linjen som går til toppen). */
    fun shifted() = Hover.changed()

    /** Knappen skal begynne å vokse eller krympe. */
    internal open fun woken(h: Hot) { owns.firstOrNull { it.hot === h }?.invalidate() ?: invalidate() }

    /**
     * Det som tegnes for én knapp ([area] = plassen det trenger, med lyset). Vokser knappen, tegnes bare denne på nytt, og bare den plassen på skjermen
     * lages på nytt. Tegnet flaten alt selv, ble hele flaten og fargen bak den laget på nytt for hvert steg.
     */
    protected inner class Own(val hot: Hot, private val area: RectF, private val show: (Canvas) -> Unit) : View(context) {
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        /** Hele punkter på skjermen, så alt inni står på nøyaktig samme sted som på flaten. */
        fun put() {
            val l = floor(area.left * k).toInt(); val t = floor(area.top * k).toInt(); val r = ceil(area.right * k).toInt(); val b = ceil(area.bottom * k).toInt()
            measure(MeasureSpec.makeMeasureSpec(r - l, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(b - t, MeasureSpec.EXACTLY)); layout(l, t, r, b)
        }
        override fun onDraw(c: Canvas) { turn(this, hot); c.save(); c.translate(-left.toFloat(), -top.toFloat()); c.scale(k, k); show(c); c.restore() }
    }
    private val owns = ArrayList<Own>()
    protected fun own(h: Hot, l: Float, t: Float, r: Float, b: Float, show: (Canvas) -> Unit) { owns += Own(h, RectF(l, t, r, b), show).also { addView(it) } }
    /** Som før: alt på flaten tegnes på nytt. (Kalles også mens Android lager flaten, før listen finnes.) */
    @Suppress("UNNECESSARY_SAFE_CALL")
    override fun invalidate() { super.invalidate(); owns?.forEach { it.invalidate() } }

    private var turnedAt = 0L
    private var turnBy = 0f
    /** Ett steg i veksten for det [v] viser, tegnet nå. Er den ikke framme, tegnes [v] igjen i neste bilde. */
    protected fun turn(v: View, vararg shown: Hot?) {
        if (shown.all { it == null || it.grown == it.wanted }) return
        val now = android.view.animation.AnimationUtils.currentAnimationTimeMillis()
        if (now != turnedAt) { turnBy = pace(turnedAt, now); turnedAt = now }
        var more = false
        for (h in shown) if (h != null && grow(h, turnBy)) more = true
        if (more) v.postInvalidateOnAnimation()
    }

    /** Bare det som kan trykkes nå, skal kunne treffes. */
    open fun live(on: Boolean) = hots.forEach { it.visibility = if (on) VISIBLE else GONE }

    /** Andre felt på flaten (glideren). */
    protected open fun placeOthers() {}
    protected fun place(v: View, b: RectF) {
        val l = (b.left * k).roundToInt(); val t = (b.top * k).roundToInt(); val r = (b.right * k).roundToInt(); val bt = (b.bottom * k).roundToInt()
        v.measure(MeasureSpec.makeMeasureSpec(r - l, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(bt - t, MeasureSpec.EXACTLY))
        v.layout(l, t, r, bt)
    }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), MeasureSpec.getSize(h))
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        hots.forEach { place(it, it.box) }
        owns.forEach { it.put() }
        placeOthers()
        shifted()
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: android.view.MotionEvent) = swallow

    override fun onAttachedToWindow() { super.onAttachedToWindow(); Hover.panes += this }
    override fun onDetachedFromWindow() { Hover.panes -= this; Hover.gone(this); super.onDetachedFromWindow() }

    final override fun onDraw(c: Canvas) {
        step()
        c.save(); c.scale(k, k); paint(c); c.restore()
    }

    /** Veksten: 0,14 s, og ingenting tegnes når musa er i ro. */
    private fun step() {
        if (owns.isNotEmpty()) return          // de går for seg selv
        val now = android.view.animation.AnimationUtils.currentAnimationTimeMillis()
        val by = pace(steppedAt, now)
        steppedAt = now
        var more = false
        for (h in hots) if (grow(h, by)) more = true
        if (more) postInvalidateOnAnimation()
    }
    /** Ett steg. Gir true når den ikke er framme ennå. */
    protected fun grow(h: Hot, by: Float): Boolean {
        val to = h.wanted
        if (h.grown == to) return false
        h.grown = if (to > h.grown) min(to, h.grown + by) else max(to, h.grown - by)
        return h.grown != to
    }
    /** Så langt den vokser i dette bildet. */
    protected fun pace(since: Long, now: Long) = if (Showroom.moves(context)) (now - since).coerceIn(8, 32) / 140f else 1f

    protected abstract fun paint(c: Canvas)
}

/**
 * Hvilken knapp musa er på, av dem som vokser under den (Showroom, og menyen i Classic). Musa (JoyMouseService) velger knappen, og sier fra for hvert
 * bilde mens den går ([take]). Den henter plassene til knappene bare mens den går, og kan derfor ha gamle: en ny side, en rullet liste eller en ny
 * ikonstørrelse. Da gjelder det prikken står på, som er det et trykk treffer. Bare på skjermtråden.
 */
object Hover {
    /** Noe som viser det selv når musa er på det. */
    interface Target {
        var under: Boolean
        /** Musa skal være en liten prikk her. */
        val slim: Boolean get() = false
    }

    internal val panes = LinkedHashSet<HotPane>()
    /** Enkeltknapper på hjemmeskjermen og i vinduene ([Growth]). */
    internal val singles = LinkedHashSet<View>()
    /** Prikken følger alltid denne: den kan ikke bli stående liten når det den sto på, er borte. */
    private val at = HoverNow<Target>({ it.slim }, { h, on ->
        h.under = on
        // Simuleringen teller disse: bare i demomodus, der alt innhold er oppdiktet
        if (on && DemoFeeder.active) AppLog.i("ui", "under the mouse: ${(h as? HotPane.Hot)?.name ?: h.javaClass.simpleName}")
    })
    private var last: Rect? = null
    private var answer = false
    private var askedAt = 0L
    private val loc = IntArray(2)
    private val r = Rect()
    private val box = Rect()
    private const val AGAIN_MS = 100L
    /** Så lenge må knappene ha stått stille før det prikken står på, vokser av seg selv. */
    private const val LOOK_MS = 120L

    private val list = HoverList()
    /** Det musa har: [Places.Found.over] sier hva som ligger over siden, så ingenting vokser under et annet vindu. */
    private var found: Places.Found? = null
    /** Simuleringen: stol på lista når den er ny, som før. */
    var trusting = false
    /** Musa har hentet plassene på nytt; hentingen begynte [asked]. */
    fun listed(asked: Long, f: Places.Found? = null) { list.listed(asked); found = f }
    /** Vokser [t] nå? */
    fun on(t: Target) = at.now === t
    private fun now() = android.os.SystemClock.uptimeMillis()

    /** Musa er på ruta [t] (null = ingen). Kalles for hvert bilde mens musa beveger seg. */
    fun take(t: Rect?) {
        gone = false
        if (t == null) { last = null; rest(); return }
        dot?.let { keep.chosen(now(), it.midX, it.midY) }
        if (panes.isEmpty() && singles.isEmpty()) return
        // Ble den ikke funnet, kan den være på vei fram (et vindu som åpnes): se etter igjen
        if (t == last && (answer || now() - askedAt < AGAIN_MS)) return
        val real = find(t) ?: near(t)?.also { late("other size") }
        val h = real ?: landing(t)?.also { late(if (list.old) "moved" else "wrong") }
        at.set(h)
        // Står det ikke noe i ruta, avhenger svaret av hvor prikken er: det sees etter igjen mens den går, og når den stopper
        last = Rect(t); answer = real != null; askedAt = now()
        if (real == null) look(LOOK_MS)
        if (h == null && !list.old && wrong(t)) late("wrong", false)
    }

    /** Der et trykk nå ville landet, når musa tror knappen står i [t]. */
    private fun landing(t: Rect): Target? {
        val d = dot ?: return null
        // Med «Snap to buttons» på Off flyttes ikke trykket: det treffer der prikken er
        val (x, y) = if (d.context.prefs().getInt("joySnap", 1) == 0) d.midX to d.midY else SnapLogic.land(box(t), d.midX, d.midY)
        return if (list.old) beneath(x, y) else standing(x, y)
    }
    /**
     * Det et trykk på (x, y) treffer på CarLinks side, når musa har en ny liste som likevel ikke stemmer. Ligger et annet vindu over der, er det ingenting.
     * Under rulling vokser ingenting nytt.
     */
    private fun standing(x: Float, y: Float): Target? {
        val over = found?.over ?: return null
        if (trusting || !Places.free(over, x, y) || JoyMouseService.instance?.scrolling == true) return null
        return OwnPage.hit(x, y) as? Target
    }
    /** Er [t] en plass på CarLinks side der det ikke står noe nå? Spørres én gang for hver ny rute, og bare når loggen kan få en linje til. */
    private fun wrong(t: Rect): Boolean {
        if (t == checked || !quiet()) return false
        checked = Rect(t)
        val b = box(t); val real = OwnPage.read(OwnPage.window()) ?: return false
        return Places.stands(b, found?.mine.orEmpty()) != null && Places.stands(b, real.buttons) == null
    }
    private var checked: Rect? = null
    private fun box(t: Rect) = SnapLogic.Box(t.left.toFloat(), t.top.toFloat(), t.right.toFloat(), t.bottom.toFloat())
    private fun quiet() = toldAt == 0L || now() - toldAt > 60_000
    /** Til loggen, høyst én gang i minuttet: musa hadde plasser som ikke stemte. Hvor, hvor mange, og om knappen under den ble funnet likevel. */
    private fun late(how: String, found: Boolean = true) {
        if (!quiet()) return
        toldAt = now()
        val mine = this.found?.mine.orEmpty(); val real = OwnPage.read(OwnPage.window())?.buttons.orEmpty()
        val where = panes.firstNotNullOfOrNull { p -> (p.parent as? ShowroomMenu)?.takeIf { it.isShown }?.where } ?: Perf.where()
        AppLog.i("ui", "the mouse had old places ($how) – ${if (found) "the button under it was found anyway" else "nothing was found under it"} · $where: ${Places.wrong(mine, real)} of ${mine.size} not on the page")
    }
    private var toldAt = 0L

    /** Knappene har flyttet seg: finn på nytt den musa står på. */
    fun changed() {
        list.moved(now())
        last?.let { t -> last = null; find(t)?.let { h -> at.set(h); last = t; answer = true } }
        if (last == null && !inside(at.now as? View)) at.set(null)
        look(LOOK_MS)
    }

    /** Menyen glir i [ms]: ingenting nytt begynner å vokse av seg selv imens (det ville gitt glidningen mer å tegne). */
    fun hold(ms: Long) { quietTo = now() + ms }
    fun ready() { quietTo = 0L; changed() }
    private var quietTo = 0L

    /** Står prikken stille, sier ikke musa fra om noe nytt under den. */
    private fun look(ms: Long) { dot?.let { it.removeCallbacks(looker); it.postDelayed(looker, max(ms, quietTo - now() + LOOK_MS)) } }
    private val looker = Runnable {
        val d = dot
        if (d != null && !gone && d.alpha > 0f && (last == null || !answer)) {
            val t = last
            if (list.old) at.set((t?.let(::landing) ?: beneath(d.midX, d.midY))?.also { late("still") })
            else (if (t != null) landing(t) else standing(d.midX, d.midY))?.let { if (it !== at.now) { at.set(it); late("still, wrong") } }
        }
    }

    /** Prikken er borte (musa er ikke brukt på en stund). */
    private var gone = true
    fun away() { gone = true; last = null; at.set(null) }

    /** Android sin egen musepeker (uten joysticken som mus). */
    internal fun point(h: Target?, from: Target) { if (h != null || at.now === from) at.set(h) }
    internal fun gone(p: HotPane) { if ((at.now as? HotPane.Hot)?.pane === p) at.set(null) }
    internal fun gone(v: Target) { if (at.gone(v)) last = null }
    internal fun mouse(ctx: Context) = JoyMouseService.running() && ctx.prefs().getBoolean("joyMouse", false)

    private var dot: DotView? = null
    internal fun dot(d: DotView, on: Boolean) {
        if (on) { dot = d; at.dot = d::setSlim } else { d.removeCallbacks(again); d.removeCallbacks(looker); if (dot === d) { dot = null; at.dot = null } }
    }
    /** Noe er åpnet eller lukket: det musa sto på, gjelder ikke før musa er funnet på nytt. */
    fun forget() { last = null; at.set(null); list.moved(now()); look(2 * LOOK_MS) }

    private val keep = HoverKeep()
    /** Slipp det prikken sto på, om den ikke skal holdes. Holdes den, sees det etter igjen: musa kan stoppe her, og da kommer det ikke flere bilder. */
    private fun rest() {
        val d = dot; d?.removeCallbacks(again)
        // Musa vet ikke hvor knappene står nå: det prikken er inne på, står, og er den på noe nytt, vokser det når prikken stopper
        if (list.old) { if (!inside(at.now as? View)) at.set(null); look(LOOK_MS); return }
        if (at.now == null) { if (panes.isNotEmpty() || singles.isNotEmpty()) look(LOOK_MS); return }
        if (holds()) d?.postDelayed(again, 60) else { at.set(null); look(LOOK_MS) }
    }
    /** Prikken står. Står den på noe et trykk treffer, blir det stående. */
    private val again = Runnable { if (last == null) { val d = dot; if (d == null || list.old || holds() || standing(d.midX, d.midY)?.also { at.set(it) } == null) rest() } }
    /** Musa har ikke valgt noe nå (den går fort). Er prikken fortsatt inne på det den sto på? */
    private fun holds(): Boolean {
        val v = at.now as? View ?: return false; val d = dot ?: return false
        return keep.keep(now(), d.midX, d.midY, inside(v))
    }
    private fun inside(v: View?): Boolean { val d = dot ?: return false; return v != null && place(v) && r.contains(d.midX.toInt(), d.midY.toInt()) }

    /** Der [v] synes på skjermen, i [r]. Gir false når den ikke synes. */
    private fun place(v: View): Boolean {
        if (!v.isShown || v.windowVisibility != View.VISIBLE || !v.getGlobalVisibleRect(r)) return false
        // Et felt som stikker litt utenfor plassen sin (klokken), får musa bare delen innenfor
        if (v !is HotPane.Hot && (v.parent as? View)?.getGlobalVisibleRect(box) == true && !r.intersect(box)) return false
        v.rootView.getLocationOnScreen(loc); r.offset(loc[0], loc[1])
        return true
    }
    /** Alt som kan vokse. */
    private inline fun first(match: (View) -> Boolean): Target? {
        for (p in panes) if (p.isShown && p.windowVisibility == View.VISIBLE) for (h in p.hots) if (h.visibility == View.VISIBLE && place(h) && match(h)) return h
        for (v in singles) if (place(v) && match(v)) return v as Target
        return null
    }

    // Det som ligger bak et tett gulv (en meny som er åpnet), er det ingen som ser: en gammel plass skal ikke finne igjen ikonet der
    private fun find(t: Rect): Target? = first { v -> matches(v, t) && v.isImportantForAccessibility }
    private fun matches(v: View, t: Rect) =
        if (v is HotPane.Hot) HotPick.same(intArrayOf(r.left, r.top, r.right, r.bottom), t.left, t.top, t.right, t.bottom)
        // Lister kan ha rullet litt siden musa hentet plassene: den raden som nå står midt i ruta, og er like bred, er den rette
        else kotlin.math.abs(r.left - t.left) <= 3 && kotlin.math.abs(r.right - t.right) <= 3 && r.contains(t.centerX(), t.centerY()) && t.contains(r.centerX(), r.centerY())

    /** Den samme knappen i en annen størrelse (Top icon size er endret, og musa har målene fra før). */
    private fun near(t: Rect): Target? = first { HotPick.resized(intArrayOf(r.left, r.top, r.right, r.bottom), t.left, t.top, t.right, t.bottom) && it.isImportantForAccessibility }

    /** Det som ligger på (x, y), og kan trykkes: bare det øverste når noe er åpnet. */
    private fun beneath(x: Float, y: Float): Target? {
        val top = GlassOverlay.top()
        return first { v -> r.contains(x.toInt(), y.toInt()) && v.isClickable && v.isImportantForAccessibility && (top == null || v.rootView !== top.rootView || within(v, top)) }
    }
    private fun within(v: View, top: View): Boolean { var p: android.view.ViewParent? = v.parent; while (p != null) { if (p === top) return true; p = p.parent }; return false }
}

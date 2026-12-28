package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.text.Layout
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import android.widget.FrameLayout
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.PathParser
import no.carlink.Showroom.base
import kotlin.math.max
import kotlin.math.min

/**
 * Det telefon, meldinger, varsler og samtale er tegnet med i Showroom og «Classic, new menu» (kombo 3 B, PLAN 2.62). Alle mål er punkter på
 * tegningen (1920 × 720) og står i [PhoneLook]; flaten skaleres én gang ([scale]). Ingenting tegnes på nytt mens musa og innholdet er i ro.
 */
object PhoneSkin {
    const val SUB = 0xFFDCDEE3.toInt(); const val DIM_TEXT = 0xFFAEB3BC.toInt(); const val SILVER = 0xFFC3CDDB.toInt()
    /** Ansiktet til den som er trykket én gang. */
    const val CALL = 0xFF28AA50.toInt()
    const val HIT = 0xFF5ADC8C.toInt(); const val ASK = 0xFF9DF0B4.toInt()
    const val DARK = 0xFF07080A.toInt()

    /** Bruker telefon, varsler og samtale denne stilen? Den originale Classic gjør ikke. */
    fun on(ctx: Context) = CarLook.theme(ctx) != 0
    /** Punkter på skjermen per punkt på tegningen. */
    fun scale(ctx: Context): Float = screen(ctx).let { Showroom.scale(it.x, it.y) }
    fun screen(ctx: Context) = android.graphics.Point().also { @Suppress("DEPRECATION") (ctx.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.getRealSize(it) }

    private val tints = intArrayOf(0xFF4F7CC4.toInt(), 0xFF3E9B7E.toInt(), 0xFFB0699B.toInt(), 0xFFC0803F.toInt(), 0xFF7E6BC4.toInt(), 0xFF4796AC.toInt())
    /** Den samme personen har alltid samme farge. */
    fun tint(name: String) = tints[Math.floorMod(name.hashCode(), tints.size)]
    fun letter(name: String) = name.trim().firstOrNull()?.takeIf { it.isLetter() }?.uppercase()
    fun white(color: Int, share: Float) = ColorUtils.blendARGB(color, -1, share)
    fun black(color: Int, share: Float) = ColorUtils.blendARGB(color, 0xFF000000.toInt(), share)

    // ---------------------------------------------------------------- tekst

    /** Én linje: litt mindre skrift når den ellers ikke får plass, og så «…». [hit] = det som passer med det som er tastet. */
    class Line(text: String, px: Float, private val color: Int, width: Float, bold: Boolean = true, least: Float = 0.8f, private val hit: IntRange? = null,
               font: android.graphics.Typeface = if (bold) Showroom.narrow else Showroom.plain) {
        private val p: TextPaint = Showroom.text(px, color, font)
        val text: String
        val wide: Float
        private val half = px * 0.6f
        init {
            var z = px
            while (p.measureText(text) > width && z > px * least) { z = max(px * least, z - 0.5f); p.textSize = z }
            this.text = if (p.measureText(text) <= width) text else TextUtils.ellipsize(text, p, max(0f, width), TextUtils.TruncateAt.END).toString()
            wide = p.measureText(this.text)
        }
        /** [x] = venstre kant, midten eller høyre kant etter [at] (0, 0,5 eller 1). [y] = toppen av linjen (1,2 × skriften høy). */
        fun draw(c: Canvas, x: Float, y: Float, at: Float = 0f, hot: Float = 0f, glow: Int = 0, grow: Float = 0.1f) {
            val l = x - wide * at; val mid = y + half
            if (hot <= 0f) { put(c, l, mid); return }
            c.save(); c.scale(1 + grow * hot, 1 + grow * hot, x, mid)
            val g = halo ?: halo(p).also { halo = it }
            put(c, g, l - EDGE, mid - EDGE - half, l - EDGE + g.width * SMALL, mid - EDGE - half + g.height * SMALL, glow, hot); put(c, l, mid)
            c.restore()
        }
        /** Lyset rundt teksten, uten farge. Lages én gang: som skygge på teksten ble det regnet ut på nytt for hvert bilde mens navnet vokste. */
        private var halo: Bitmap? = null
        private fun halo(p: TextPaint) = Bitmap.createBitmap(((wide + 2 * EDGE) / SMALL).toInt() + 1, ((2 * half + 2 * EDGE) / SMALL).toInt() + 1, Bitmap.Config.ALPHA_8).also { b ->
            val soft = TextPaint(p).apply { color = -1; maskFilter = BlurMaskFilter(HALO / SMALL, BlurMaskFilter.Blur.NORMAL); textSize = p.textSize / SMALL }
            Canvas(b).drawText(text, EDGE / SMALL, (EDGE + half + p.base()) / SMALL, soft)
        }
        private fun put(c: Canvas, x: Float, mid: Float) {
            val y = mid + p.base()
            c.drawText(text, x, y, p)
            if (hit == null || hit.last >= text.length) return
            p.color = HIT; c.drawText(text, hit.first, hit.last + 1, x + p.measureText(text, 0, hit.first), y, p); p.color = color
        }
    }

    /** Lyset rundt en tekst: hvor bredt det er, plassen det trenger, og hvor mye mindre det lages (det er bare mykt). */
    private const val HALO = 17.6f; private const val EDGE = 34f; private const val SMALL = 3f

    /** Tekst over flere linjer. */
    fun lines(text: CharSequence, px: Float, color: Int, width: Float, most: Int, line: Float): Layout {
        val p = Showroom.text(px, color, Showroom.plain); val natural = p.descent() - p.ascent()
        return android.text.StaticLayout.Builder.obtain(text, 0, text.length, p, max(1, width.toInt())).setIncludePad(false).setMaxLines(most)
            .setEllipsize(TextUtils.TruncateAt.END).setLineSpacing(max(0f, line * px - natural), 1f).build()
    }
    fun Layout.widest(): Float { var w = 0f; for (i in 0 until lineCount) w = max(w, getLineWidth(i)); return w }

    /** Toppen av hver linje når linjene står midt i [h] fra [y]. */
    fun middle(y: Float, h: Float, vararg px: Float): FloatArray {
        var v = y + (h - px.sum() * 1.2f) / 2
        return FloatArray(px.size) { i -> v.also { v += px[i] * 1.2f } }
    }

    // ---------------------------------------------------------------- lys og streker (små, ferdige former uten farge)

    private val brush = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()
    private fun ramp(vararg s: Pair<Float, Float>) = Bitmap.createBitmap(256, 1, Bitmap.Config.ALPHA_8).also { b ->
        Canvas(b).drawRect(0f, 0f, 256f, 1f, Paint().apply { shader = along(256f, *s) })
    }
    private fun along(w: Float, vararg s: Pair<Float, Float>) =
        LinearGradient(0f, 0f, w, 0f, s.map { Showroom.alpha(0, it.second) }.toIntArray(), s.map { it.first }.toFloatArray(), Shader.TileMode.CLAMP)
    private val weak by lazy { ramp(0f to 0.19f, 0.7f to 0.08f, 1f to 0f) }
    private val strong by lazy { ramp(0f to 0f, 0.12f to 1f, 0.6f to 1f, 1f to 0f) }
    private val core by lazy { ramp(0f to 0f, 0.12f to 0f, 0.34f to 1f, 0.6f to 0f, 1f to 0f) }
    private val both by lazy { ramp(0f to 0f, 0.5f to 1f, 1f to 0f) }
    /** Lysbåndet over stripen: sterkest nederst til venstre. */
    private val band by lazy {
        Bitmap.createBitmap(128, 32, Bitmap.Config.ALPHA_8).also { b ->
            val c = Canvas(b)
            c.drawRect(0f, 0f, 128f, 32f, Paint().apply { shader = along(128f, 0f to 0f, 0.26f to 0.4f, 0.66f to 0.14f, 1f to 0f) })
            c.drawRect(0f, 0f, 128f, 32f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                shader = LinearGradient(0f, 0f, 0f, 32f, 0, 0xFF000000.toInt(), Shader.TileMode.CLAMP) })
        }
    }
    private fun put(c: Canvas, b: Bitmap, l: Float, t: Float, r: Float, u: Float, color: Int, a: Float) {
        if (a <= 0f) return
        brush.color = Showroom.alpha(color, a); dst.set(l, t, r, u); c.drawBitmap(b, null, dst, brush)
    }

    /** Under en rad: en tynn, nøytral linje bare under teksten ([from]), eller stripe og lysbånd i radens farge når musa er på den eller den er valgt ([a]). */
    fun stripe(c: Canvas, x: Float, y: Float, w: Float, color: Int, a: Float, from: Float = 104f, tall: Float = 88f) {
        put(c, weak, x + from, y - 1, x + w, y + 0.5f, -1, 1 - a)
        put(c, band, x, y - tall, x + w, y, color, a)
        put(c, strong, x, y - 1, x + w, y + 2, color, a); put(c, core, x, y - 1, x + w, y + 2, -1, a)
    }
    /** Lyset på gulvet under det som er valgt. */
    fun floor(c: Canvas, x: Float, y: Float, w: Float, color: Int, a: Float) {
        Showroom.spot(c, x, y, w / 2, w * 0.09f, color, a)
        Showroom.spot(c, x, y, w * 0.36f, 2.5f, color, a); Showroom.spot(c, x, y, w * 0.2f, 2.5f, -1, a)
    }
    fun short(c: Canvas, x: Float, y: Float, w: Float, color: Int, a: Float) = put(c, both, x - w / 2, y, x + w / 2, y + 2, color, a)
    private val upright = Paint()
    /** Loddrett strek mellom delene. */
    fun upright(c: Canvas, x: Float, y: Float, h: Float) {
        upright.shader = LinearGradient(0f, y, 0f, y + h, intArrayOf(0, 0x42FFFFFF, 0x42FFFFFF, 0), floatArrayOf(0f, 0.12f, 0.88f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(x, y, x + 2, y + h, upright)
    }

    /** Valg som tekst på en kort lysstripe («Open», «Call»). ([x], [y]) = midten. */
    class Word(text: String, private val px: Float, private val color: Int, private val wide: Float, private val lit: Boolean = false) {
        private val t = Line(text, px, white(color, 0.45f), wide - 8, least = 0.7f)
        fun draw(c: Canvas, x: Float, y: Float, hot: Float) {
            val low = y + px * 0.86f
            if (lit) floor(c, x, low, wide * 0.92f, color, 0.7f) else short(c, x, low, wide * 0.48f, color, 0.75f * (1 - hot))
            if (hot > 0f) { floor(c, x, low, wide * 1.15f, color, hot); floor(c, x, low, wide * 1.15f, color, hot) }
            t.draw(c, x, y - px * 0.6f, 0.5f, hot, color)
        }
    }

    // ---------------------------------------------------------------- ansikter og ikoner

    const val PHONE_ICON = "M6.62 10.79c1.44 2.83 3.76 5.14 6.59 6.59l2.2-2.2c.27-.27.67-.36 1.02-.24 1.12.37 2.33.57 3.57.57.55 0 1 .45 1 1V20c0 .55-.45 1-1 1-9.39 0-17-7.61-17-17 0-.55.45-1 1-1h3.5c.55 0 1 .45 1 1 0 1.25.2 2.45.57 3.57.11.35.03.74-.25 1.02l-2.2 2.2z"
    const val ERASE = "M22 3H7c-.69 0-1.23.35-1.59.88L0 12l5.41 8.11c.36.53.9.89 1.59.89h15c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 16H7.07L2.4 12l4.66-7H22v14zm-11.59-2L14 13.41 17.59 17 19 15.59 15.41 12 19 8.41 17.59 7 14 10.59 10.41 7 9 8.41 12.59 12 9 15.59z"
    const val IN = "M20 5.41 18.59 4 7 15.59V9H5v10h10v-2H8.41z"; const val OUT = "M9 5v2h6.59L4 18.59 5.41 20 17 8.41V15h2V5z"
    const val MISSED = "M19.59 7 12 14.59 6.41 9H11V7H3v8h2v-4.59l7 7 9-9z"
    private val paths = HashMap<String, Path>()
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    /** Et ikon [size] stort med midten i ([x], [y]), dreid [turn] grader. */
    fun icon(c: Canvas, data: String, x: Float, y: Float, size: Float, color: Int, turn: Float = 0f) {
        c.save(); c.translate(x, y); if (turn != 0f) c.rotate(turn); c.scale(size / 24, size / 24); c.translate(-12f, -12f)
        ink.color = color; c.drawPath(paths.getOrPut(data) { PathParser.createPathFromPathData(data) }, ink); c.restore()
    }

    /** Ansiktet: en kule med forbokstav, telefonen når den er trykket én gang, eller appens ikon. Vokser og får en ring av lys under musa. */
    class Face(name: String, private val d: Float, color: Int = tint(name), private val app: Bitmap? = null, private val icon: Boolean = false) {
        var color = color; private set
        private val letter = letter(name)
        private val t: TextPaint? = letter?.takeIf { app == null && !icon }?.let { Showroom.text(d * 0.42f) }
        private val body = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG); private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f }
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f }
        init {
            val r = d / 2
            body.shader = if (app != null) BitmapShader(app, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(d / app.width, d / app.height); postTranslate(-r, -r) }) }
                else LinearGradient(-r * 0.26f, -r, r * 0.26f, r, intArrayOf(white(color, 0.18f), black(color, 0.26f), black(color, 0.6f)), floatArrayOf(0f, 0.46f, 1f), Shader.TileMode.CLAMP)
            body.isFilterBitmap = true
            edge.shader = LinearGradient(0f, -r, 0f, r, intArrayOf(0x78FFFFFF, 0x00FFFFFF, Showroom.alpha(white(color, 0.3f), 0.5f)), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
            ring.shader = SweepGradient(0f, 0f, intArrayOf(color, Showroom.alpha(color, 0.3f), color, -1, color), floatArrayOf(0f, 0.22f, 0.45f, 0.7f, 1f))
        }
        /** ([x], [y]) = midten. [lit] = lyset rundt, [hot] = veksten. [room] = plassen til lyset over og under, så det toner ut innenfor raden. */
        fun draw(c: Canvas, x: Float, y: Float, lit: Float, hot: Float, room: Float = d) {
            val r = d / 2
            if (lit > 0f) Showroom.spot(c, x, y, d, min(d, room), color, 0.5f * lit) else Showroom.spot(c, x, y + r * 0.5f, r * 1.1f, r * 0.95f, 0, 0.8f)
            c.save(); c.translate(x, y); if (hot > 0f) c.scale(1 + 0.15f * hot, 1 + 0.15f * hot)
            if (app != null) { ink.color = 0xFF33363D.toInt(); c.drawCircle(0f, 0f, r, ink) }
            c.drawCircle(0f, 0f, r, body); if (app == null) c.drawCircle(0f, 0f, r - 0.75f, edge)
            if (lit > 0f) { ring.alpha = (min(1f, lit) * 255).toInt(); c.drawCircle(0f, 0f, r + 4.75f, ring) }
            if (t != null && letter != null) c.drawText(letter, -t.measureText(letter) / 2, t.base(), t)
            else if (app == null) icon(c, PHONE_ICON, 0f, 0f, d * 0.5f, -1)
            c.restore()
        }
    }
    /** Rund knapp med telefonrør (Answer, Decline, Hang up). */
    class Dial(private val tint: Int, private val turn: Float) {
        private val r = 32f
        private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(-r * 0.26f, -r, r * 0.26f, r, intArrayOf(white(tint, 0.2f), tint, black(tint, 0.4f)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP) }
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f; shader = LinearGradient(0f, -r, 0f, 0f, 0x90FFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP) }
        fun draw(c: Canvas, x: Float, y: Float, hot: Float) {
            Showroom.spot(c, x, y + 4, 66f, 50f, tint, 0.35f + 0.4f * hot); Showroom.spot(c, x, y, 46f + 8 * hot, 46f + 8 * hot, tint, 0.7f)
            c.save(); c.translate(x, y); c.scale(1 + 0.12f * hot, 1 + 0.12f * hot)
            c.drawCircle(0f, 0f, r, body); c.drawCircle(0f, 0f, r - 0.75f, edge); icon(c, PHONE_ICON, 0f, 0f, 38f, -1, turn)
            c.restore()
        }
    }

    // ---------------------------------------------------------------- flater

    /** Noe som bare er tegnet. */
    @SuppressLint("ViewConstructor")
    open class Still(ctx: Context, protected val u: Float, private val tall: Float = 0f, private val ink: Still.(Canvas) -> Unit) : View(ctx) {
        /** Størrelsen på tegningen. */
        val w get() = width / u
        val h get() = height / u
        override fun onMeasure(ws: Int, hs: Int) = setMeasuredDimension(MeasureSpec.getSize(ws),
            if (MeasureSpec.getMode(hs) == MeasureSpec.EXACTLY) MeasureSpec.getSize(hs) else (tall * u + 0.5f).toInt())
        override fun onDraw(c: Canvas) { c.save(); c.scale(u, u); ink(c); c.restore() }
    }
    /** En rad, en knapp eller en tast. Trykkflaten står stille; bare det som er tegnet, vokser ([hot]) under musa. */
    @SuppressLint("ViewConstructor")
    class Press(ctx: Context, u: Float, tall: Float = 0f, private val ink: Press.(Canvas) -> Unit) : Still(ctx, u, tall, { }), Hover.Target {
        var hot = 0f; private set
        /** Raden er valgt eller trykket én gang. */
        var chosen = false
            set(v) { if (field != v) { field = v; invalidate() } }
        /** Lyset i raden: helt på når den er valgt. */
        val lit get() = if (chosen) 1f else hot
        private val growth = Growth(this) { hot = it; invalidate() }
        override var under by growth::under
        override fun onDraw(c: Canvas) { c.save(); c.scale(u, u); ink(c); c.restore() }
        override fun setPressed(p: Boolean) { val was = isPressed; super.setPressed(p); if (was != p) growth.wake() }
        override fun onHoverChanged(h: Boolean) { super.onHoverChanged(h); growth.hovered(h) }
        override fun onAttachedToWindow() { super.onAttachedToWindow(); growth.attached() }
        override fun onDetachedFromWindow() { growth.detached(); super.onDetachedFromWindow() }
    }

    /**
     * Den mørke flaten: coveret, uskarpt og mørkt, med svart over (36 % øverst, 89 % nederst). Bildet er det lille, uskarpe som hjemmeskjermen alt har
     * ([Ambient.blurred]), så her lages ikke noe nytt. Uten cover, over kart og over andre apper: en fast, mørk tone.
     * ([x], [y]) = hjørnet på skjermen, på tegningen. [full] = temafargen faller inn ovenfra («Full screen»).
     */
    class Glass(private val u: Float, private val x: Float, private val y: Float, private val radius: Float, private val card: Boolean, private val full: Int = 0) : Drawable() {
        var cover: Bitmap? = null
            set(v) { if (field !== v) { field = v; make(); invalidateSelf() } }
        private val under = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val over = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG); private val fall = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        private val box = RectF()
        override fun onBoundsChange(b: android.graphics.Rect) {
            box.set(0f, 0f, b.width() / u, b.height() / u)
            over.shader = if (card) LinearGradient(0f, 0f, 0f, box.bottom, 0x7A070910, 0xD8050608.toInt(), Shader.TileMode.CLAMP)
                else LinearGradient(0f, 0f, 0f, box.bottom, intArrayOf(if (full != 0) 0x70070910 else 0x5C070910, 0xC007080B.toInt(), 0xE4050608.toInt()), floatArrayOf(0f, 0.34f, 1f), Shader.TileMode.CLAMP)
            if (full != 0) fall.shader = LinearGradient(0f, 0f, 0f, 170f, intArrayOf(Showroom.alpha(full, 0.34f), Showroom.alpha(full, 0.09f), full and 0xFFFFFF), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            make()
        }
        private fun make() {
            val b = cover
            under.color = DARK; under.shader = null
            if (b == null || b.isRecycled) return
            // Som på hjemmeskjermen: dekker hele skjermen, litt forstørret
            val s = max(1920f / b.width, 720f / b.height) * 1.15f
            // Fargene gjøres mørke én gang i det lille bildet (32 × 32), ikke for hvert bilde som tegnes
            // Plassen oppgis: uten den skalerer Android etter tettheten til bildet, og i bilen (240) ble høyre tredel av vinduet gjennomsiktig
            val dark = if (card) 0.42f else 0.55f
            val low = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also { o -> Canvas(o).drawBitmap(b, null, android.graphics.Rect(0, 0, b.width, b.height), Paint().apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.25f); postConcat(ColorMatrix().apply { setScale(dark, dark, dark, 1f) }) }) }) }
            under.shader = BitmapShader(low, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(s, s); postTranslate((1920 - b.width * s) / 2 - x, (720 - b.height * s) / 2 - y) }) }
        }
        override fun draw(c: Canvas) {
            c.save(); c.translate(bounds.left.toFloat(), bounds.top.toFloat()); c.scale(u, u)
            c.drawRoundRect(box, radius, radius, under); c.drawRoundRect(box, radius, radius, over)
            if (full != 0) { c.clipRect(0f, 0f, box.right, 170f); c.drawRoundRect(box, radius, radius, fall) }
            c.restore()
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(f: ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}

/**
 * Det som ligger rundt et vindu eller et kort: baklyset og dempingen av resten. Begge er små masker i kvart oppløsning (de er bare myke former), regnet
 * ut i en egen tråd én gang per plass, med hull der pilboksen, skiltet og svingen på kartet skal være udempet og uten farge. Slippes når vinduet er borte.
 */
@SuppressLint("ViewConstructor")
class PhoneShade(ctx: Context, private val u: Float) : View(ctx) {
    /** Alt som bestemmer maskene. [soft] = det store vinduet, som har bredere lys enn kortene. */
    private class Scene(val box: SnapLogic.Box?, val soft: Boolean, val holes: List<SnapLogic.Box>, val dims: Boolean) {
        fun same(o: Scene?) = o != null && soft == o.soft && dims == o.dims && eq(box, o.box) && holes.size == o.holes.size && holes.indices.all { eq(holes[it], o.holes[it]) }
        private fun eq(a: SnapLogic.Box?, b: SnapLogic.Box?) = a === b || a != null && b != null && a.l == b.l && a.t == b.t && a.r == b.r && a.b == b.b
    }
    companion object {
        /** Så mye dempes resten. */
        const val DIM = 0.72f
        private const val W = 480; private const val H = 180
        private val main = Handler(Looper.getMainLooper())
        private val worker by lazy { java.util.concurrent.ThreadPoolExecutor(0, 1, 5, java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.LinkedBlockingQueue()) { Thread(it, "carlink-shade").apply { priority = Thread.NORM_PRIORITY } } }
        /** Uskarpheten i nettsidene tegningen er laget i, som Android regner den. */
        private fun blur(px: Float) = BlurMaskFilter(max(0.5f, (px / 2 - 0.5f) / 0.57735f), BlurMaskFilter.Blur.NORMAL)
        private fun mask(paint: (Canvas) -> Unit) = Bitmap.createBitmap(W, H, Bitmap.Config.ALPHA_8).also { paint(Canvas(it)) }
        private fun holes(c: Canvas, s: Scene) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT); maskFilter = blur(2.5f) }
            for (h in s.holes) c.drawRoundRect(h.l / 4, h.t / 4, h.r / 4, h.b / 4, 10f, 10f, p)
        }
        private fun glow(s: Scene) = mask { c ->
            val b = s.box!!
            fun one(inset: Float, spread: Float, wide: Float, a: Float) = c.drawRoundRect((b.l + inset - spread) / 4, (b.t + inset - spread) / 4, (b.r - inset + spread) / 4, (b.b - inset + spread) / 4,
                (44 + spread) / 4, (44 + spread) / 4, Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = (a * 255).toInt(); maskFilter = blur(wide / 4) })
            if (s.soft) { one(10f, 26f, 130f, 0.30f); one(10f, 6f, 46f, 0.62f) } else { one(6f, 18f, 74f, 0.40f); one(6f, 7f, 24f, 0.82f) }
            holes(c, s)
        }
    }

    private var scene: Scene? = null
    private var glow: Bitmap? = null
    private var dims: Bitmap? = null
    /** Minnet maskene bruker nå, i byte. */
    val bytes get() = (glow?.byteCount ?: 0) + (dims?.byteCount ?: 0)
    private val p = Paint(Paint.FILTER_BITMAP_FLAG)
    private val all = RectF()
    var color = 0
        set(v) { if (field != v) { field = v; invalidate() } }
    /** Hvor mye av dempingen som vises (0–1). */
    var dim = 0f
        set(v) { if (field != v) { field = v; invalidate() } }
    /** Der tegningens (0, 0) er på en skjerm med en annen form enn 1920 × 720 (på bilskjermen er begge 0). */
    private val ox get() = max(0f, (width - 1920 * u) / 2)
    private val oy get() = if (scene?.soft == true) max(0f, (height - 720 * u) / 2) else 0f
    /** «Full screen»: svart bak, også i hjørnene. */
    var solid = false
        set(v) { if (field != v) { field = v; invalidate() } }

    /** [box] = vinduet, [holes] = det som ikke dempes og ikke får farge. Regnes bare ut på nytt når noe er flyttet. */
    fun set(box: SnapLogic.Box?, soft: Boolean, holes: List<SnapLogic.Box>, dims: Boolean) {
        val s = Scene(box, soft, holes, dims)
        if (s.same(scene)) return
        scene = s
        worker.execute {
            val g = if (box != null) glow(s) else null
            val d = if (dims && holes.isNotEmpty()) mask { c -> c.drawColor(0xFF000000.toInt()); holes(c, s) } else null
            main.post { if (scene === s) { glow = g; this.dims = d; ready = true; invalidate() } }
        }
    }
    private var ready = false
    fun release() { scene = null; glow = null; dims = null; ready = false; invalidate() }
    override fun onDetachedFromWindow() { release(); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        if (solid) { c.drawColor(0xFF000000.toInt()); return }
        all.set(ox, oy, ox + 1920 * u, oy + 720 * u)
        val drawn = scene
        if (dim > 0f && drawn != null) {
            val a = (DIM * dim * 255).toInt()
            // Til hullene er regnet ut (noen få tusendeler etter at vinduet begynner å tone inn) dempes ingenting
            if (drawn.holes.isEmpty()) c.drawColor(a shl 24) else dims?.let {
                p.color = a shl 24; c.drawBitmap(it, null, all, p)
                if (ox > 0) { c.drawRect(0f, 0f, ox, height.toFloat(), p); c.drawRect(all.right, 0f, width.toFloat(), height.toFloat(), p) }
                if (all.top > 0) c.drawRect(all.left, 0f, all.right, all.top, p)
                if (all.bottom < height) c.drawRect(all.left, all.bottom, all.right, height.toFloat(), p)
            }
        }
        glow?.let { p.color = color or 0xFF000000.toInt(); c.drawBitmap(it, null, all, p) }
    }
}

/** Baklyset og dempingen rundt telefonvinduet ([card]), i CarLink og over andre apper. Skiltet og svingen på kartsiden dempes aldri. */
@SuppressLint("ViewConstructor")
class PhoneBehind(ctx: Context, private val card: PhoneCard) : FrameLayout(ctx) {
    private val u = PhoneSkin.scale(ctx)
    private val shade = PhoneShade(ctx, u)
    private val place = { place() }
    init { addView(shade, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); HomeSpots.watch(place, true) }
    override fun onDetachedFromWindow() { HomeSpots.watch(place, false); super.onDetachedFromWindow() }

    private var up = false
    fun open() { up = true; shade.solid = card.full; shade.color = card.glow; shade.dim = 1f; place() }
    /** Borte fra skjermen: slipp maskene. */
    fun closed() { up = false; shade.release() }
    private fun place() {
        if (!up || card.full) return
        val s = PhoneLook.sheet(false)
        shade.set(SnapLogic.Box(s.l.toFloat(), s.t.toFloat(), s.r.toFloat(), s.b.toFloat()), true, listOfNotNull(HomeSpots.sign(this, u, 10f, middle = true), HomeSpots.turn()), true)
    }
}

/** Det på hjemmeskjermen og kartsiden som vinduer og kort skal holde seg unna: pilboksen, fartsskiltet og svingen i Google Maps. Mål på tegningen. */
object HomeSpots {
    private var arrowView: View? = null
    private var signView: View? = null
    private val watch = LinkedHashSet<() -> Unit>()
    private val at = IntArray(2)

    fun arrow(v: View, on: Boolean) { if (on) arrowView = v else if (arrowView === v) arrowView = null; changed() }
    fun sign(v: View, on: Boolean) { if (on) signView = v else if (signView === v) signView = null; changed() }
    /** [f] kalles når noe av dette har flyttet seg, kommet eller gått. */
    fun watch(f: () -> Unit, on: Boolean) { if (on) watch += f else watch -= f }
    fun changed() { if (watch.isNotEmpty()) for (f in watch.toList()) f() }

    /** Telefonvinduet er [p] framme (0–1). */
    fun hideArrow(p: Float) {
        val v = arrowView ?: return; val a = 1 - p
        if (v.alpha == a) return
        val was = v.alpha > 0f; v.alpha = a
        if (was != a > 0f) changed()
    }

    /** Er det hjemmeskjermen som ligger bak? */
    private fun home() = !GlassOverlay.covering() && ReceiverActivity.front?.let { it.pageShows == null } == true
    /** Plassen på tegningen. [ctx] sier hvor stor skjermen er; [middle] = tegningen står midt på den også i høyden (vinduene). */
    private fun box(v: View?, ctx: Context, u: Float, air: Float, middle: Boolean): SnapLogic.Box? {
        if (v == null || !v.isShown || v.windowVisibility != View.VISIBLE || v.width == 0 || v.alpha <= 0f || !home()) return null
        v.getLocationOnScreen(at)
        val p = PhoneSkin.screen(ctx); val x = max(0f, (p.x - 1920 * u) / 2); val y = if (middle) max(0f, (p.y - 720 * u) / 2) else 0f
        return SnapLogic.Box((at[0] - x) / u - air, (at[1] - y) / u - air, (at[0] - x + v.width) / u + air, (at[1] - y + v.height) / u + air)
    }
    fun arrow(v: View, u: Float, air: Float = 0f) = box(arrowView, v.context, u, air, false)
    fun sign(v: View, u: Float, air: Float = 0f, middle: Boolean = false) = box(signView, v.context, u, air, middle)
    /** Svingen øverst til venstre i Google Maps på kartsiden, bare mens det navigeres. */
    fun turn() = PhoneLook.TURN.takeIf { !GlassOverlay.covering() && ReceiverActivity.front?.pageShows?.hasMap == true && Hub.localNav.value != null }
    /** Coveret bak vinduet, eller null over kart og andre apper. */
    fun cover(): Bitmap? = Ambient.blurred.value.takeIf { ReceiverActivity.front?.let { it.pageShows == null } == true }
}

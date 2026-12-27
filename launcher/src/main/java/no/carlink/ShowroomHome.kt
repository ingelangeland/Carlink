package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.view.View
import android.widget.LinearLayout
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import no.carlink.Showroom.base
import no.carlink.launcher.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Hjemmeskjermen i Showroom. HomeView bestemmer plassene, størrelsene og hva trykkene gjør, som i Classic; her er bare utseendet til hver del.
 * Hver knapp er én flate som står stille. Ikonene er ferdige bilder, så i ro tegnes ingenting, og under musa flyttes bare bilder.
 */

/** En flate som tegner seg selv og vokser under musa. */
@SuppressLint("ViewConstructor")
abstract class HomePiece(ctx: Context) : View(ctx), Hover.Target {
    protected val growth = Growth(this)
    override var under by growth::under
    override fun setPressed(p: Boolean) { val was = isPressed; super.setPressed(p); if (was != p) growth.wake() }
    override fun onHoverChanged(h: Boolean) { super.onHoverChanged(h); growth.hovered(h) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (face == null) face = layer?.put(this); growth.attached() }
    override fun onDetachedFromWindow() { growth.detached(); face?.let { f -> layer?.removeView(f) }; face = null; super.onDetachedFromWindow() }

    /** Der bildet av knappen ligger ([FaceLayer]). Settes før knappen legges til. */
    var layer: FaceLayer? = null
    private var face: View? = null
    override fun invalidate() { val f = face; if (f != null) f.invalidate() else super.invalidate() }
    abstract fun paint(c: Canvas)
    final override fun onDraw(c: Canvas) { if (face == null) paint(c) }

    /** En app er åpnet over hjemmeskjermen, eller skjermen er av. */
    override fun onWindowVisibilityChanged(v: Int) { super.onWindowVisibilityChanged(v); if (v != VISIBLE) Hover.gone(this) }

    /** Forstørr rundt midten av ikonet. */
    protected inline fun grown(c: Canvas, by: Float, x: Float, y: Float, body: () -> Unit) {
        c.save(); val s = 1 + by * growth.hot; c.scale(s, s, x, y); body(); c.restore()
    }
}

/** Ikonene øverst, All apps, og forrige/neste. [share] = ikonet som andel av knappen. */
@SuppressLint("ViewConstructor")
class HomeIcon(ctx: Context, private val res: Int, private val share: Float, private val color: Int, private val music: Boolean = false) : HomePiece(ctx) {
    companion object {
        private const val WHITE = 0xFFEEF2F8.toInt()
        private const val GROW_MUSIC = 0.25f
    }

    /** Størrelsen på ikonene øverst og All apps, og hvor mye de vokser under musa. Knappen får målene sine av HomeView. */
    var size = IconSize.NORMAL
        set(s) { if (field != s) { field = s; pic = null; tail = null; invalidate() } }
    private val by get() = if (music) GROW_MUSIC else size.grow
    /** Musa er på et ikon som er mindre enn prikken: da er prikken liten, så ikonet synes ([DotView]). */
    override val slim get() = !music

    /** Tallet i det røde merket, 0 = ikke noe merke. */
    var badge = 0
        set(v) { if (field != v) { field = v; invalidate() } }
    private var pic: Bitmap? = null
    private var tail: Bitmap? = null
    private var margin = 0f
    private val p = Paint(Paint.FILTER_BITMAP_FLAG)
    private val red = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xFFE53935.toInt() }
    private val num = Showroom.text(1f)
    private val d = RectF()
    private var white = CarLook.whiteIcons(ctx)
    private var outline = CarLook.outlineIcons(ctx)

    /** Top icon colours eller Top icon background er endret. */
    fun restyle() {
        val w = CarLook.whiteIcons(context); val o = CarLook.outlineIcons(context)
        if (w == white && o == outline) return
        white = w; outline = o; pic = null; tail = null; invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); pic = null; tail = null }

    /** Ikonet med glans, og skygge eller tynn, mørk kant rundt. Lages litt større, så det er skarpt også når det har vokst. */
    private fun make(g: Float) {
        val s = if (music) 1.2f else 1 + by; val n = (g * s).roundToInt().coerceAtLeast(1); val m = (n * 0.2f).roundToInt()
        val icon = ResourcesCompat.getDrawable(resources, res, null)!!.mutate()
        fun shape(col: Int) = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).also { b -> icon.setBounds(0, 0, n, n); icon.colorFilter = PorterDuffColorFilter(col, PorterDuff.Mode.SRC_IN); icon.draw(Canvas(b)) }
        val face = shape(if (white) WHITE else color)
        Canvas(face).drawRect(0f, 0f, n.toFloat(), n.toFloat(), Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP); val k = Showroom.Gloss.HOME
            shader = LinearGradient(0f, 0f, 0f, n.toFloat(), intArrayOf(Showroom.alpha(-1, k.top), Showroom.alpha(-1, k.mid), Showroom.alpha(0, k.low)), floatArrayOf(0f, k.at, 1f), Shader.TileMode.CLAMP)
        })
        val all = Bitmap.createBitmap(n + 2 * m, n + 2 * m, Bitmap.Config.ARGB_8888); val c = Canvas(all)
        val dark = shape(Color.BLACK)
        if (outline && !music) {
            // Åtte mørke kopier rundt, som teksten til batteriet og været
            val o = n * 1.05f / 24; val q = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 255 }
            val ring = Bitmap.createBitmap(all.width, all.height, Bitmap.Config.ARGB_8888); val rc = Canvas(ring)
            for (x in -1..1) for (y in -1..1) if (x != 0 || y != 0) rc.drawBitmap(dark, m + x * o, m + y * o, q)
            c.drawBitmap(ring, 0f, 0f, Paint().apply { alpha = 217 })
        } else {
            val at = IntArray(2)
            val soft = dark.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(n * 0.1f, BlurMaskFilter.Blur.NORMAL) }, at)
            c.drawBitmap(soft, m + at[0].toFloat(), m + at[1].toFloat(), Paint().apply { color = Showroom.alpha(0, 0.75f) })
        }
        c.drawBitmap(face, m.toFloat(), m.toFloat(), null)
        pic = all; margin = m / s
        tail = if (music) null else Showroom.mirror(n, 0.42f, 0.3f) { it.drawBitmap(face, 0f, 0f, null) }
    }

    override fun paint(c: Canvas) {
        val g = width * share; val x = width / 2f; val y = height / 2f
        if (pic == null) make(g)
        val h = growth.hot; val col = if (white) WHITE else color
        if (h > 0f) Showroom.spot(c, x, y, g * 0.95f, g * 0.95f, col, 0.3f * min(1f, h))
        // Lyset følger kanten av ikonet ned når det vokser, som speilingen gjør
        Showroom.floorLight(c, x, y + g * (0.73f + if (music) 0f else 0.5f * by * h), width / 2f, col, h, core = g * 0.05f, tall = g * 0.24f)
        grown(c, by, x, y) {
            tail?.let { d.set(x - g / 2, y + g / 2 + g * 0.15f, x + g / 2, y + g / 2 + g * 0.57f); c.drawBitmap(it, null, d, p) }
            d.set(x - g / 2 - margin, y - g / 2 - margin, x + g / 2 + margin, y + g / 2 + margin); c.drawBitmap(pic!!, null, d, p)
            if (badge > 0) {
                val r = 10 * size.part * Ui.density; val cx = width - r; val cy = r
                c.drawCircle(cx, cy, r, red)
                num.textSize = 12 * size.part * Ui.density
                val t = if (badge > 9) "9+" else "$badge"; c.drawText(t, cx - num.measureText(t) / 2, cy + num.base(), num)
            }
        }
    }
}

/** Spill/pause: en blank kule i coverets farge. */
@SuppressLint("ViewConstructor")
class HomeBall(ctx: Context) : HomePiece(ctx) {
    var playing = false
        set(v) { if (field != v) { field = v; invalidate() } }
    var accent = Ambient.theme.value.accent
        set(v) { if (field != v) { field = v; body.shader = null; invalidate() } }
    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val top = Paint(Paint.ANTI_ALIAS_FLAG)
    private val icons = arrayOf(R.drawable.ic_play, R.drawable.ic_pause).map { ResourcesCompat.getDrawable(resources, it, null)!!.mutate().apply { setTint(Color.WHITE) } }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); body.shader = null }

    private fun paint() {
        // Så lys som tegnet, men aldri lysere enn at det hvite ikonet er lett å se (gule og hvite cover)
        var s = 1f
        while (s > 0.4f && ColorUtils.calculateContrast(Color.WHITE, Showroom.mix(accent, 0.66f * s, Color.BLACK)) < 3.2) s -= 0.04f
        fun at(a: Float) = Showroom.mix(accent, a * s, Color.BLACK)
        val r = width / 2f
        body.shader = RadialGradient(r, height * 0.14f, width * 0.95f, intArrayOf(at(0.88f), at(0.52f), at(0.38f)), floatArrayOf(0f, 0.66f, 1f), Shader.TileMode.CLAMP)
        top.shader = RadialGradient(0f, 0f, 1f, 0x80FFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(width * 0.6f, height * 0.34f); postTranslate(r, height * 0.09f) }) }
    }

    override fun paint(c: Canvas) {
        if (body.shader == null) paint()
        val r = width / 2f; val y = height / 2f; val h = growth.hot
        Showroom.floorLight(c, r, height * 1.045f, width * 0.46f, accent, h, core = 2f, tall = height * 0.12f)
        grown(c, 0.10f, r, y) {
            c.drawCircle(r, y, r, body); c.drawCircle(r, y, r, top)
            val i = icons[if (playing) 1 else 0]; val s = (width * 0.235f).roundToInt()
            i.setBounds(r.roundToInt() - s, y.roundToInt() - s, r.roundToInt() + s, y.roundToInt() + s); i.draw(c)
        }
    }
}

/** En favoritt: appens merke på en hvit kule, med lys i appens farge under. Trykkflaten er hele feltet, som i Classic. */
@SuppressLint("ViewConstructor")
class HomeFavourite(ctx: Context, icon: Drawable?, private val name: String, tinted: Boolean) : HomePiece(ctx) {
    private val pad = 12.dp.toFloat(); private val size = 42.dp.toFloat()
    private val app = icon?.constantState?.newDrawable(resources)?.mutate() ?: icon
    private val color = if (tinted || icon == null) 0xFFDFE7F5.toInt() else mainColor(app!!)
    private val dark = tinted
    private var pic: Bitmap? = null
    private var tail: Bitmap? = null
    private val p = Paint(Paint.FILTER_BITMAP_FLAG)
    private val text = Showroom.text(18f * resources.displayMetrics.scaledDensity).apply { setShadowLayer(5f * Ui.density, 0f, 1f * Ui.density, 0x8C000000.toInt()) }
    private val glow = Showroom.text(text.textSize)
    private val d = RectF()
    /** Det mørke feltet på lyst cover: hvor sterkt (0–1), og fargen. */
    var field = 0f
        set(v) { if (field != v) { field = v; (parent as? View)?.invalidate() } }
    var shade = Color.BLACK
        set(v) { if (field != v) { field = v; (parent as? View)?.invalidate() } }

    /** Tegnes av raden ([HomeFavourites]), før favorittene. */
    fun drawField(c: Canvas) {
        if (field <= 0f) return
        val u = Ui.density; val y = height / 2f
        d.set(pad - 16 * u, y - 23 * u, min(width - 8 * u, pad + 193 * u), y + 23 * u)
        Showroom.halo(c, d, 23 * u, 20 * u, shade, 0.8f * field)
    }

    init { contentDescription = name }

    private fun make() {
        val n = (size * 1.12f).roundToInt(); val i = (n * 28 / 42f).roundToInt(); val o = (n - i) / 2
        val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        Canvas(b).apply {
            drawCircle(n / 2f, n / 2f, n / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xF6FFFFFF.toInt() })
            app?.let { if (dark) it.setTint(0xFF202124.toInt()); it.setBounds(o, o, o + i, o + i); it.draw(this) }
        }
        pic = b; tail = Showroom.mirror(n, 0.24f, 0.26f) { it.drawBitmap(b, 0f, 0f, null) }
    }

    override fun paint(c: Canvas) {
        if (pic == null) make()
        val y = height / 2f; val cx = pad + size / 2; val h = growth.hot
        Showroom.floorLight(c, cx, y + size * 0.56f, size * 0.65f, if (CarLook.whiteIcons(context)) Color.WHITE else color, h, core = 1.6f, tall = size * 0.13f)
        grown(c, 0.17f, cx, y) {
            tail?.let { d.set(cx - size / 2, y + size * 0.58f, cx + size / 2, y + size * 0.82f); c.drawBitmap(it, null, d, p) }
            d.set(cx - size / 2, y - size / 2, cx + size / 2, y + size / 2); c.drawBitmap(pic!!, null, d, p)
        }
        val tx = pad + size + 12 * Ui.density
        // Under musa vokser navnet også, så det må få plass forstørret
        val t = TextUtils.ellipsize(name, text, (width - 10 * Ui.density - tx) / 1.1f, TextUtils.TruncateAt.END).toString()
        grown(c, 0.1f, tx, y) {
            if (h > 0f) { glow.setShadowLayer(14 * Ui.density, 0f, 0f, Showroom.alpha(color, min(1f, 0.9f * h))); c.drawText(t, tx, y + text.base(), glow) }
            c.drawText(t, tx, y + text.base(), text)
        }
    }

    private companion object {
        /** Den tydeligste fargen i et app-merke: den av tolv fargetoner som har mest mettet farge. */
        fun mainColor(icon: Drawable): Int {
            val n = 24; val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
            icon.setBounds(0, 0, n, n); icon.draw(Canvas(b))
            val px = IntArray(n * n); b.getPixels(px, 0, n, 0, 0, n, n)
            val sum = Array(12) { FloatArray(4) }; val hsv = FloatArray(3)
            for (v in px) {
                if (v ushr 24 < 128) continue
                Color.colorToHSV(v, hsv)
                val w = hsv[1] * hsv[2]; if (w < 0.25f) continue
                val s = sum[(hsv[0] / 30).toInt().coerceIn(0, 11)]
                s[0] += w; s[1] += w * Color.red(v); s[2] += w * Color.green(v); s[3] += w * Color.blue(v)
            }
            val top = sum.maxByOrNull { it[0] }!!
            if (top[0] < 6f) return 0xFFDFE7F5.toInt()
            return ColorUtils.blendARGB(Color.rgb((top[1] / top[0]).toInt(), (top[2] / top[0]).toInt(), (top[3] / top[0]).toInt()), Color.WHITE, 0.15f)
        }
    }
}

/** Det lille coveret i musikklinja, med svak speiling. Uten cover: en note på mørk flate. */
@SuppressLint("ViewConstructor")
class HomeCover(ctx: Context) : HomePiece(ctx) {
    private var art: Bitmap? = null
    private var tail: Bitmap? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val empty = Paint(Paint.ANTI_ALIAS_FLAG)
    private val note = ResourcesCompat.getDrawable(resources, R.drawable.ic_music, null)!!.mutate().apply { setTint(Showroom.SILVER) }
    private val d = RectF()

    fun show(b: Bitmap?) { if (b === art && (b != null || p.shader == null)) return; art = b; p.shader = null; tail = null; invalidate() }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); p.shader = null; tail = null }

    override fun paint(c: Canvas) {
        val w = width.toFloat(); val r = 11 * Ui.density; val b = art
        if (b != null && p.shader == null) {
            // Samme utsnitt som CENTER_CROP
            val s = max(w / b.width, w / b.height)
            p.shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(s, s); postTranslate((w - b.width * s) / 2, (w - b.height * s) / 2) }) }
            d.set(0f, 0f, w, w)
            tail = Showroom.mirror(width, 0.2f, 0.22f) { it.drawRoundRect(d, r, r, p) }
        }
        grown(c, 0.08f, w / 2, w / 2) {
            tail?.let { d.set(0f, w * 1.04f, w, w * 1.24f); c.drawBitmap(it, null, d, null) }
            d.set(0f, 0f, w, w)
            if (b != null) c.drawRoundRect(d, r, r, p) else {
                if (empty.shader == null) empty.shader = LinearGradient(0f, 0f, 0f, w, 0xFF2B2E34.toInt(), 0xFF15161A.toInt(), Shader.TileMode.CLAMP)
                c.drawRoundRect(d, r, r, empty)
                val i = (w * 0.26f).toInt(); val m = (w / 2).toInt(); note.setBounds(m - i, m - i, m + i, m + i); note.draw(c)
            }
        }
    }
}

/** Det mørke feltet bak hurtigknappene på lyst cover (Top icon background: Soft dark). Ligger under hele toppstripen, så det ikke demper teksten ved siden av. */
@SuppressLint("ViewConstructor")
class HomeField(ctx: Context, private val row: View) : View(ctx) {
    var field = 0f
        set(v) { if (field != v) { field = v; invalidate() } }
    var shade = Color.BLACK
        set(v) { if (field != v) { field = v; invalidate() } }
    private val d = RectF()
    override fun onDraw(c: Canvas) {
        if (field <= 0f || row.width == 0) return
        val u = Ui.density; val x = row.left + row.translationX; val y = row.top + row.height / 2f
        d.set(x - 18 * u, y - 29 * u, x + row.width + 18 * u, y + 29 * u)
        Showroom.halo(c, d, 25 * u, 20 * u, shade, 0.8f * field)
    }
}

/** En rad favoritter. Feltene bak dem tegnes først, så de aldri ligger over naboen. */
@SuppressLint("ViewConstructor")
class HomeFavourites(ctx: Context) : LinearLayout(ctx) {
    init { clipChildren = false; setWillNotDraw(false) }
    override fun onDraw(c: Canvas) {
        for (i in 0 until childCount) (getChildAt(i) as? HomeFavourite)?.let { c.save(); c.translate(it.left.toFloat(), it.top.toFloat()); it.drawField(c); c.restore() }
    }
}

/** Logoen på det mørke gulvet når det ikke er noe cover. Bildet kommer fra telefonen (CarViews.LOGO); uten det er gulvet tomt. */
@SuppressLint("ViewConstructor")
class HomeLogo(ctx: Context) : View(ctx) {
    private var pic: Bitmap? = null
    private var tail: Bitmap? = null
    private var asked = 0
    private var wanted = false
    private val p = Paint(Paint.FILTER_BITMAP_FLAG)
    private val d = RectF()
    /** Så mye plass skiltet tar til høyre. */
    var keepRight = 0
        set(v) { if (field != v) { field = v; invalidate() } }

    /** Hvor synlig den er. Helt borte: bildet slippes. */
    fun show(a: Float) {
        alpha = a
        if (a > 0f && !wanted) { wanted = true; load() }
        if (a <= 0f && wanted) { wanted = false; asked++; pic = null; tail = null; invalidate() }
    }

    /** Hentes utenom skjermtråden. */
    fun load() {
        if (!wanted) return
        val mine = ++asked
        val path = CarViews.path(context, CarViews.LOGO)
        if (path == null) { pic = null; tail = null; invalidate(); return }
        Thread({
            val b = runCatching {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, o)
                var s = 1; while (o.outWidth / (s * 2) >= 700) s *= 2
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
            }.logFail("the logo on the home screen").getOrNull()
            val t = b?.let { runCatching { mirror(it) }.getOrNull() }
            post { if (mine == asked && wanted) { pic = b; tail = t; invalidate() } }
        }, "carlink-logo").start()
    }

    private fun mirror(b: Bitmap): Bitmap {
        val h = max(1, (b.height * 0.65f).toInt())
        return Bitmap.createBitmap(b.width, h, Bitmap.Config.ARGB_8888).also { m ->
            Canvas(m).apply {
                save(); scale(1f, -1f); drawBitmap(b, 0f, -b.height.toFloat(), null); restore()
                drawRect(0f, 0f, b.width.toFloat(), h.toFloat(), Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN); shader = LinearGradient(0f, 0f, 0f, h.toFloat(), Showroom.alpha(0, 0.2f), 0, Shader.TileMode.CLAMP) })
            }
        }
    }

    override fun onDraw(c: Canvas) {
        val b = pic ?: return
        val room = min(width * 0.77f, (width - keepRight).toFloat())
        val s = min(room / b.width, height * 0.36f / b.height)
        val w = b.width * s; val h = b.height * s; val y = height * 0.48f
        d.set(0f, y - h / 2, w, y + h / 2); c.drawBitmap(b, null, d, p)
        tail?.let { d.set(0f, y + h / 2 - 3 * Ui.density, w, y + h / 2 - 3 * Ui.density + h * 0.65f); c.drawBitmap(it, null, d, p) }
    }
}

/** Den blanke, svarte flaten bak navigasjonsboksen, med lys ovenfra, taklinje og skygge. */
class HomeCard(private val radius: Float) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val r = RectF()
    override fun onBoundsChange(b: android.graphics.Rect) {
        r.set(b)
        p.shader = RadialGradient(0f, 0f, 1f, intArrayOf(0xFF3B3E46.toInt(), 0xFF1D1F23.toInt(), 0xFF0A0A0C.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(max(1f, b.width() * 0.7f), max(1f, b.height() * 1.1f)); postTranslate(b.left + b.width() * 0.45f, b.top.toFloat()) })
        }
    }
    override fun draw(c: Canvas) {
        Showroom.halo(c, r, radius, 22 * Ui.density, Color.BLACK, 0.8f, 12 * Ui.density)
        c.drawRoundRect(r, radius, radius, p)
        Showroom.roofLine(c, r.left, r.top, r.right)
    }
    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(f: ColorFilter?) { p.colorFilter = f }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Streken under klokka: hvit som går over i fargen fra coveret, med et svakt skinn. */
class HomeStripe(private val color: Int) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onBoundsChange(b: android.graphics.Rect) { p.shader = LinearGradient(b.left.toFloat(), 0f, b.left + b.width() * 0.45f, 0f, Color.WHITE, color, Shader.TileMode.CLAMP) }
    override fun draw(c: Canvas) {
        val b = bounds; val h = b.height() / 2f
        Showroom.spot(c, b.exactCenterX(), b.exactCenterY(), b.width() * 0.66f, b.height() * 3f, color, 0.5f)
        c.drawRoundRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), h, h, p)
    }
    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(f: ColorFilter?) { p.colorFilter = f }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

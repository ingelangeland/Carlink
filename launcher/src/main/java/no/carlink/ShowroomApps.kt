package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.text.StaticLayout
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import androidx.core.graphics.ColorUtils
import no.carlink.Showroom.base
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** All apps i Showroom og i Classic med den nye menyen: appene svever over gulvet, med åpne-måtene øverst. Hva som skjer ved trykk og langt trykk bestemmer [AppDrawer]. */
@SuppressLint("ViewConstructor")
class ShowroomApps(ctx: Context, private val open: (AppCatalog.App) -> Unit, private val menu: (View, AppCatalog.App) -> Unit, private val hint: () -> String) : ViewGroup(ctx) {
    companion object {
        private const val HEAD = 134f; private const val SIDE = 36f
        /** Bare for måling i beta og demomodus (extra «appsway»): [LAYERS] = kantene toner i egne lag, som før. [READY] = hver app i ro er ett ferdig bilde. */
        internal var way = 0
        internal const val LAYERS = 1; internal const val READY = 2
        private const val FADE = 30f; private val STEPS = floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        /** Så langt utenfor trykkflaten en app når når den vokser. */
        private const val OUT = 46f; private const val OUT_Y = 10f
    }

    private val f = UiScale.factor(ctx)
    private val modes = Modes(ctx)
    private val grid = Grid(ctx)
    private var k = 1f
    private var theme = Ambient.theme.value
    private val scroll = object : ScrollView(ctx) {
        // Trykk utenfor appene (margene på sidene) går videre og lukker, som i Classic
        override fun dispatchTouchEvent(e: MotionEvent) =
            if (e.actionMasked == MotionEvent.ACTION_DOWN && (e.x < SIDE * k || e.x > width - SIDE * k)) false else super.dispatchTouchEvent(e)
        override fun onScrollChanged(l: Int, t: Int, ol: Int, ot: Int) { super.onScrollChanged(l, t, ol, ot); grid.shifted() }
        private val edge = Paint(Paint.DITHER_FLAG)
        /**
         * Appene toner ut øverst og nederst når det er mer å rulle til. Androids egen måte lager et eget lag for hver kant i hvert bilde. Gulvet under er
         * tett, så det gir det samme å tegne gulvet over appene, sterkest ytterst.
         */
        override fun dispatchDraw(c: Canvas) {
            super.dispatchDraw(c)
            if (isVerticalFadingEdgeEnabled || childCount == 0) return
            val len = min((FADE * k).toInt(), height / 2)
            if (len < 1) return
            val over = min(scrollY, len); val left = min(getChildAt(0).bottom - scrollY - height, len)
            if (over > 1) fade(c, scrollY.toFloat(), over.toFloat(), false)
            if (left > 1) fade(c, (scrollY + height).toFloat(), left.toFloat(), true)
        }
        private fun fade(c: Canvas, y: Float, tall: Float, low: Boolean) {
            val end = if (low) y - tall else y + tall
            // Gulvets egen farge ved hvert av stegene
            fun floor(at: Float) = Showroom.roomAt((top + y - scrollY + (end - y) * at) / this@ShowroomApps.height)
            edge.shader = LinearGradient(0f, y, 0f, end, STEPS.map { Showroom.alpha(floor(it), 1 - it) }.toIntArray(), STEPS, Shader.TileMode.CLAMP)
            c.drawRect(0f, min(y, end), width.toFloat(), max(y, end), edge)
        }
    }.apply { isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER; addView(grid) }

    init { addView(scroll); addView(modes) }

    fun set(apps: List<AppCatalog.App>) = grid.set(apps)
    fun theme(t: Ambient.Theme) { theme = t; if (isShown) { grid.redraw(); modes.invalidate() } }
    fun opening() { scroll.isVerticalFadingEdgeEnabled = way and LAYERS != 0; grid.ready = way and READY != 0; theme = Ambient.theme.value; scroll.scrollTo(0, 0); grid.redraw(); modes.invalidate() }
    /** Lukket: speilingene lages på nytt neste gang. */
    fun release() { grid.release(); Showroom.release() }

    override fun onMeasure(w: Int, h: Int) {
        val pw = MeasureSpec.getSize(w); val ph = MeasureSpec.getSize(h)
        setMeasuredDimension(pw, ph)
        k = Showroom.scale(pw, ph); modes.k = k; grid.k = k
        scroll.setFadingEdgeLength((FADE * k).toInt())
        modes.measure(exactly(pw), exactly((HEAD * k).roundToInt()))
        scroll.measure(exactly(pw), MeasureSpec.makeMeasureSpec(ph - (HEAD * k).roundToInt(), MeasureSpec.AT_MOST))
    }
    private fun exactly(v: Int) = MeasureSpec.makeMeasureSpec(v, MeasureSpec.EXACTLY)
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        modes.layout(0, 0, modes.measuredWidth, modes.measuredHeight)
        val y = (HEAD * k).roundToInt(); scroll.layout(0, y, scroll.measuredWidth, y + scroll.measuredHeight)
    }

    /** De tre fargene fra coveret, fra venstre mot høyre. */
    private fun colorAt(x: Float): Int {
        val s = (x / Showroom.W * 2).coerceIn(0f, 2f)
        return if (s < 1) ColorUtils.blendARGB(theme.accent, theme.second, s) else ColorUtils.blendARGB(theme.second, theme.third, s - 1)
    }

    private inner class Modes(ctx: Context) : HotPane(ctx) {
        private val all = Launch.Mode.entries
        private val boxes = all.indices.map { RectF(SIDE + it * 466f, 14f, SIDE + it * 466f + 452f, 94f) }
        private val text = Showroom.text(min(30f * f, 36f)); private val small = Showroom.text(min(20f * f, 25f), Showroom.SUB, Showroom.plain)
        init {
            swallow = true
            all.forEachIndexed { i, m -> val b = boxes[i]; hot(m.label, b.left, b.top, b.right, b.bottom) { Launch.setDefaultMode(context, m); invalidate() } }
        }
        override fun paint(c: Canvas) {
            val now = Launch.defaultMode(context)
            all.forEachIndexed { i, m ->
                if (m == now) Showroom.button(c, boxes[i], m.label, text, true, theme.accent, hots[i].eased, 22f, 0.06f)
                else Showroom.quietButton(c, boxes[i], m.label, text, hots[i].eased)
            }
            val t = hint()
            c.drawText(t, (Showroom.W - small.measureText(t)) / 2, 117f + small.base(), small)
        }
    }

    private inner class Grid(ctx: Context) : HotPane(ctx) {
        private inner class Tile(val app: AppCatalog.App, val x: Float, val y: Float, val name: StaticLayout) {
            /** Egen utgave av ikonet: det samme bildet, men plassen deles ikke med hjemmeskjermen. */
            val icon: Drawable get() = own ?: (app.icon.constantState?.newDrawable(resources)?.mutate() ?: app.icon).also { own = it }
            private var own: Drawable? = null
            /** Speilingen, laget når den først vises og sluppet når oversikten lukkes. */
            var mirror: Bitmap? = null
            /** [READY]: hele appen i ro. Da slippes det den er laget av, til musa kommer. */
            var whole: Bitmap? = null
            fun loose() { mirror = null; own = null }
            lateinit var face: Face
        }

        /**
         * Én app. Hver har sin egen flate, så bare den som vokser, tegnes på nytt, og bare plassen dens på skjermen. Flaten er større enn trykkflaten: lyset
         * og navnet når ut over den når appen vokser. (Før var alle appene ett bilde, og hvert steg i veksten tegnet hele siden: bil-økt 5.)
         */
        private inner class Face(val t: Tile, val hot: Hot) : View(context) {
            init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
            /** Hele punkter på skjermen, så alt inni står på nøyaktig samme sted som på siden. */
            fun put() {
                val l = floor((t.x - OUT * g) * k).toInt(); val u = floor((t.y - OUT_Y) * k).toInt()
                val r = ceil((t.x + wide + OUT * g) * k).toInt(); val b = ceil((t.y + high + OUT_Y) * k).toInt()
                measure(MeasureSpec.makeMeasureSpec(r - l, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(b - u, MeasureSpec.EXACTLY)); layout(l, u, r, b)
            }
            override fun onDraw(c: Canvas) {
                val now = android.view.animation.AnimationUtils.currentAnimationTimeMillis()
                if (hot.grown != hot.wanted) {
                    if (now != steppedAt) { by = pace(steppedAt, now); steppedAt = now }
                    if (grow(hot, by)) postInvalidateOnAnimation()
                }
                count(now)
                if (ready && hot.grown == 0f) {
                    // I ro når ingenting utenfor trykkflaten
                    val x = (t.x * k).toInt() - left; val y = (t.y * k).toInt() - top
                    val b = t.whole ?: Bitmap.createBitmap(ceil(wide * k).toInt() + 1, ceil(high * k).toInt() + 1, Bitmap.Config.ARGB_8888).also {
                        t.whole = it; it.density = 0; draw(Canvas(it).apply { density = 0; translate(-x.toFloat(), -y.toFloat()) }, 0f)
                    }
                    t.loose(); c.drawBitmap(b, x.toFloat(), y.toFloat(), null); return
                }
                draw(c, hot.eased)
            }
            private fun draw(c: Canvas, h: Float) { c.save(); c.translate(-left.toFloat(), -top.toFloat()); c.scale(k, k); paint(c, t, h); c.restore() }
        }
        var ready = false
        private var steppedAt = 0L
        private var by = 0f

        private val g = max(1f, f)
        private val cols = max(1, ((1836f + 14f) / (185f * g)).toInt())
        private val pitch = (1836f + 14f) / cols
        private val wide = pitch - 14f
        private val high = 268f * g
        private val row = high + 14f
        private val size = 128f * g
        private val text = Showroom.text(24.5f * g)
        private var tiles: List<Tile> = emptyList()
        private val soft = Paint(Paint.FILTER_BITMAP_FLAG)
        private val at = RectF()

        fun set(apps: List<AppCatalog.App>) {
            clearHots(); tiles.forEach { removeView(it.face) }
            tiles = apps.mapIndexed { i, a ->
                val x = SIDE + 6f + i % cols * pitch; val y = 11f + i / cols * row
                Tile(a, x, y, Showroom.line(TextUtils.ellipsize(a.label, text, wide - 4f, TextUtils.TruncateAt.END).toString(), text)).also { t ->
                    val h = hot(a.label, x, y, x + wide, y + high, long = { menu(this, a) }) { open(a) }
                    t.face = Face(t, h).also { addView(it) }
                }
            }
            requestLayout()
        }
        fun redraw() = tiles.forEach { it.whole = null; it.face.invalidate() }
        fun release() {
            tiles.forEach { it.mirror = null; it.whole = null }
            if (DemoFeeder.active && pictures > 0) AppLog.i("ui", "all apps: $pictures pictures drawn, $laid layouts, $drawn icons, at most $most in one picture after the first")
            pictures = 0; laid = 0; drawn = 0; most = 0; inThis = 0
        }

        // Tellingen i demomodus: hvor mange apper som tegnes i hvert bilde, og hvor mange ganger siden legges ut
        private var pictures = 0; private var laid = 0; private var drawn = 0; private var most = 0; private var inThis = 0; private var countedAt = 0L
        private fun count(now: Long) {
            if (!DemoFeeder.active) return
            if (now != countedAt) { countedAt = now; pictures++; inThis = 0 }
            drawn++; inThis++; if (pictures > 1) most = max(most, inThis)
        }

        // Flaten selv tegner ingenting: da ville hele siden blitt tegnet på nytt
        init { setWillNotDraw(true) }
        override fun woken(h: Hot) { tiles.firstOrNull { it.face.hot === h }?.face?.invalidate() }
        override fun paint(c: Canvas) {}
        override fun placeOthers() { laid++; tiles.forEach { it.face.put() } }

        override fun onMeasure(w: Int, h: Int) =
            setMeasuredDimension(MeasureSpec.getSize(w), ceil((ceil(tiles.size / cols.toFloat()) * row + 20f) * k).toInt())

        private fun paint(c: Canvas, t: Tile, h: Float) {
            val glow = h; val color = colorAt(t.x); val cx = t.x + wide / 2
            val top = t.y + 14f * g
            Showroom.floorLight(c, cx, t.y + high * 0.63f, wide / 2, color, h, core = 2.9f * g, tall = 18.8f * g)
            c.save()
            val s = 1 + 0.15f * h
            c.translate(0f, -6f * h); c.scale(s, s, cx, top + size * 0.6f)
            val m = t.mirror ?: run {
                val n = max(1, (size * k).roundToInt())
                Showroom.mirror(n, 0.28f, 0.22f) { b -> t.icon.setBounds(0, 0, n, n); t.icon.draw(b) }.also { t.mirror = it }
            }
            at.set(cx - size / 2, top + size + 12f * g, cx + size / 2, top + size + 12f * g + size * 0.28f)
            c.drawBitmap(m, null, at, soft)
            t.icon.setBounds((cx - size / 2).roundToInt(), top.roundToInt(), (cx - size / 2).roundToInt() + size.roundToInt(), top.roundToInt() + size.roundToInt())
            t.icon.draw(c)
            c.restore()
            Showroom.name(c, t.name, cx, top + size + 56f * g, color, h, glow)
        }
    }
}

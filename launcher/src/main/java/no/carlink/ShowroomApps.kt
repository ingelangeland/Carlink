package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** All apps i Showroom og i Classic med den nye menyen: appene svever over gulvet, med åpne-måtene øverst. Hva som skjer ved trykk og langt trykk bestemmer [AppDrawer]. */
@SuppressLint("ViewConstructor")
class ShowroomApps(ctx: Context, private val open: (AppCatalog.App) -> Unit, private val menu: (View, AppCatalog.App) -> Unit, private val hint: () -> String) : ViewGroup(ctx) {
    private companion object { const val HEAD = 134f; const val SIDE = 36f }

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
    }.apply { isVerticalScrollBarEnabled = false; isVerticalFadingEdgeEnabled = true; overScrollMode = OVER_SCROLL_NEVER; addView(grid) }

    init { addView(scroll); addView(modes) }

    fun set(apps: List<AppCatalog.App>) = grid.set(apps)
    fun theme(t: Ambient.Theme) { theme = t; if (isShown) { grid.invalidate(); modes.invalidate() } }
    fun opening() { theme = Ambient.theme.value; scroll.scrollTo(0, 0); grid.invalidate(); modes.invalidate() }
    /** Lukket: speilingene lages på nytt neste gang. */
    fun release() { grid.release(); Showroom.release() }

    override fun onMeasure(w: Int, h: Int) {
        val pw = MeasureSpec.getSize(w); val ph = MeasureSpec.getSize(h)
        setMeasuredDimension(pw, ph)
        k = Showroom.scale(pw, ph); modes.k = k; grid.k = k
        scroll.setFadingEdgeLength((30 * k).toInt())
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
        private inner class Tile(val app: AppCatalog.App, val x: Float, val y: Float, val icon: Drawable, val name: StaticLayout)
        private val g = max(1f, f)
        private val cols = max(1, ((1836f + 14f) / (185f * g)).toInt())
        private val pitch = (1836f + 14f) / cols
        private val wide = pitch - 14f
        private val high = 268f * g
        private val row = high + 14f
        private val size = 128f * g
        private val text = Showroom.text(24.5f * g)
        private var tiles: List<Tile> = emptyList()
        /** Speilingene, laget når de først vises og sluppet når oversikten lukkes. */
        private val mirrors = HashMap<Tile, Bitmap>()
        private val soft = Paint(Paint.FILTER_BITMAP_FLAG)
        private val at = RectF()

        fun set(apps: List<AppCatalog.App>) {
            clearHots(); mirrors.clear()
            tiles = apps.mapIndexed { i, a ->
                val x = SIDE + 6f + i % cols * pitch; val y = 11f + i / cols * row
                hot(a.label, x, y, x + wide, y + high, long = { menu(this, a) }) { open(a) }
                // Egen utgave av ikonet: det samme bildet, men plassen deles ikke med hjemmeskjermen
                Tile(a, x, y, a.icon.constantState?.newDrawable(resources)?.mutate() ?: a.icon, Showroom.line(TextUtils.ellipsize(a.label, text, wide - 4f, TextUtils.TruncateAt.END).toString(), text))
            }
            requestLayout(); invalidate()
        }
        fun release() = mirrors.clear()

        override fun onMeasure(w: Int, h: Int) =
            setMeasuredDimension(MeasureSpec.getSize(w), ceil((ceil(tiles.size / cols.toFloat()) * row + 20f) * k).toInt())

        override fun paint(c: Canvas) = tiles.forEachIndexed { i, t ->
            val h = hots[i].eased; val glow = h; val color = colorAt(t.x); val cx = t.x + wide / 2
            val top = t.y + 14f * g
            Showroom.floorLight(c, cx, t.y + high * 0.63f, wide / 2, color, h, core = 2.9f * g, tall = 18.8f * g)
            c.save()
            val s = 1 + 0.15f * h
            c.translate(0f, -6f * h); c.scale(s, s, cx, top + size * 0.6f)
            val m = mirrors.getOrPut(t) {
                val n = max(1, (size * k).roundToInt())
                Showroom.mirror(n, 0.28f, 0.22f) { b -> t.icon.setBounds(0, 0, n, n); t.icon.draw(b) }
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

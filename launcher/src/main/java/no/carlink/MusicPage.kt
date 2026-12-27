package no.carlink

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import no.carlink.launcher.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Musikksiden: Google Maps og musikken side om side, uten menylinja til venstre (eier, 23. desember 2026, PLAN 2.26). Alle mål er fra den låste tegningen
 * (musikk-knapper-6, 1920 x 720) og følger skjermens størrelse, ikke tekststørrelsen i Settings. [leave] = til hjemmeskjermen.
 * [start]: visningen siden åpnes i, uten at eierens valg fra coveret endres. [broken]: kartet kom ikke i gang. [changed]: en annen visning.
 */
@SuppressLint("ViewConstructor")
class MusicPage(private val act: Activity, start: MusicView?, private val leave: () -> Unit, private val broken: () -> Unit, private val changed: (MusicView) -> Unit) : FrameLayout(act) {
    private val s = android.graphics.Point().let { @Suppress("DEPRECATION") act.windowManager.defaultDisplay.getRealSize(it); RoundCorners.scale(it.x, it.y) }
    private fun px(v: Int) = (v * s + 0.5f).toInt()

    private var chosen = start ?: MusicView.read(act.prefs().getString(MusicView.KEY, null))
    private var works = true
    val view get() = MusicView.shown(chosen, works)

    private val field = MapFieldView(act, RoundCorners.RADIUS * s, leave) { works = false; show(false); broken() }
    private val card = MusicCard(act, s)
    private val mapBtn = button(R.drawable.ic_page_map, "Map") { step(view.moreMap(), again = true) }
    private val musicBtn = button(R.drawable.ic_page_music, "Music") { step(view.moreMusic()) }
    private val switch = LinearLayout(act).apply {
        background = round(0xEE0E1114.toInt(), 44 * s); setPadding(px(6), px(6), px(6), px(6))
        addView(mapBtn, LinearLayout.LayoutParams(-2, -1)); addView(musicBtn, LinearLayout.LayoutParams(-2, -1).apply { leftMargin = px(4) })
    }

    init {
        setBackgroundColor(BACK)
        isClickable = false
        addView(field); addView(card); addView(switch)
        show(false)
    }

    private fun button(icon: Int, text: String, run: () -> Unit) = LinearLayout(act).apply {
        gravity = Gravity.CENTER_VERTICAL; setPadding(px(24), 0, px(32), 0)
        background = round(0x1FFFFFFF, 38 * s)
        addView(ImageView(act).apply { setImageResource(icon) }, LinearLayout.LayoutParams(px(44), px(44)).apply { rightMargin = px(12) })
        addView(act.text(text, 32 * s, Color.WHITE, true))
        contentDescription = text; isFocusable = false
        setOnClickListener { run() }
    }

    private fun step(v: MusicView, again: Boolean = false) {
        if (v == view) return
        if (again) { works = true; field.carOn() }     // et trykk: bilen er på
        chosen = v
        act.prefs().edit().putString(MusicView.KEY, v.name).apply()
        AppLog.i("map", "view: $v")
        show(again); changed(view)
    }

    /** Åpnet på nytt utenfra (Maps-knappen, et sted fra telefonen). */
    fun go(v: MusicView) {
        card.back(); card.back()
        val again = !works; works = true
        if (v != chosen || again) { chosen = v; AppLog.i("map", "view: $v"); show(again); changed(view) }
    }
    fun openLink() = field.openLink()

    private fun show(again: Boolean) {
        val v = view
        val left = PageShape.card(v)
        field.visibility = if (v.hasMap) VISIBLE else GONE
        if (v.hasMap) field.layoutParams = place(0, v.map)
        card.visibility = if (v == MusicView.MAP) GONE else VISIBLE
        if (v != MusicView.MAP) { card.layoutParams = place(left, PageShape.WIDE - left); card.arrange(v) }
        for ((b, on) in listOf(mapBtn to (v != MusicView.MAP), musicBtn to (v != MusicView.MUSIC))) { b.alpha = if (on) 1f else 0.32f; b.isClickable = on }
        // Bare kart og kartet stort: øverst til høyre. Ellers øverst til venstre i musikken
        val right = v == MusicView.MAP || v == MusicView.BIG_MAP
        switch.layoutParams = LayoutParams(-2, px(88), Gravity.TOP or if (right) Gravity.END else Gravity.START).apply { topMargin = px(40); if (right) rightMargin = px(40) else leftMargin = px(PageShape.inside(v) + 24) }
        field.wanted(v.hasMap, again)
    }
    private fun place(left: Int, width: Int) = LayoutParams(px(width), px(PageShape.TALL)).apply { leftMargin = px(left) }

    /** Ett steg tilbake i musikken (Songs, Favorites). */
    fun back(): Boolean = card.visibility == VISIBLE && card.back()
    val listOpen get() = card.visibility == VISIBLE && (card.listsOpen || card.songsOpen)

    // ---- fra CarLink
    val mapRunning get() = field.running
    fun visible(on: Boolean) = field.visible(on)
    fun carlinkFocus(on: Boolean) = field.carlinkFocus(on)
    fun backSent() = field.backSent()
    /** Siden lukkes. */
    fun end() = field.end()
    fun carOff() = field.carOff()
    fun carOn() = field.carOn()

    companion object {
        const val BACK = RoundCorners.COLOR
        fun round(color: Int, r: Float) = GradientDrawable().apply { setColor(color); cornerRadius = r }
        fun Context.text(t: String, size: Float, color: Int, bold: Boolean = false) = label(t, 1f, color, bold).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, size); includeFontPadding = false; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        }
    }
}

/** Musikken på musikksiden, i de tre størrelsene fra tegningen. Alt om selve musikken ligger i [NowPlayingPanel]. */
@SuppressLint("ViewConstructor")
class MusicCard(ctx: Context, private val s: Float) : NowPlayingPanel(ctx, page = true) {
    private fun px(v: Int) = (v * s + 0.5f).toInt()
    private val ground = Ground(RoundCorners.RADIUS * s)
    private val body = FrameLayout(ctx)
    private var small = false
    private val songsPill = pill("Songs") { toggleSongs() }
    private val favPill = pill("Favorites") { toggleLists() }
    private val songsRound = icon(R.drawable.ic_page_list, "Songs") { toggleSongs() }
    private val favRound = icon(R.drawable.ic_page_heart, "Favorites") { toggleLists() }
    /** Bare i den smale: veien ut av en oversikt (Songs og Favorites ligger under den). */
    private val backRound = icon(R.drawable.ic_page_back, "Back") { back() }

    init {
        background = ground
        clipToOutline = true; outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        cover.background = MusicPage.round(0x1FFFFFFF, 24 * s)
        progress.setPadding(0, 0, 0, 0); progress.minimumHeight = 0
        for (t in listOf(title, artist, source, time, length)) { t.includeFontPadding = false; t.ellipsize = TextUtils.TruncateAt.END }
        under = body
        addView(body, LayoutParams(-1, -1))
        addView(songsPill); addView(favPill); addView(backRound)
        onLists = { header() }
    }

    private fun pill(t: String, run: () -> Unit) = with(MusicPage) { context.text(t, 28 * s, Color.WHITE, true) }.apply {
        gravity = Gravity.CENTER; setPadding(px(30), 0, px(30), 0); background = MusicPage.round(0x1FFFFFFF, 36 * s); isFocusable = false; setOnClickListener { run() }
    }
    private fun icon(res: Int, what: String, run: () -> Unit) = ImageView(context).apply {
        setImageResource(res); scaleType = ImageView.ScaleType.FIT_CENTER; setPadding(px(23), px(23), px(23), px(23)); contentDescription = what
        background = MusicPage.round(0x1FFFFFFF, 46 * s); isFocusable = false; setOnClickListener { run() }
    }

    private fun size(t: TextView, v: Int, lines: Int = 1, side: Int = Gravity.START) { t.setTextSize(TypedValue.COMPLEX_UNIT_PX, v * s); t.maxLines = lines; t.gravity = side }
    private fun <V : View> V.free(): V { (parent as? ViewGroup)?.removeView(this); return this }
    private fun lp(w: Int, h: Int, top: Int = 0, left: Int = 0, weight: Float = 0f) = LinearLayout.LayoutParams(if (w > 0) px(w) else w, if (h > 0) px(h) else h, weight).apply { topMargin = px(top); leftMargin = px(left) }
    private fun row(vararg v: Pair<View, LinearLayout.LayoutParams>) = LinearLayout(context).apply { gravity = Gravity.CENTER; v.forEach { addView(it.first.free(), it.second) } }

    private fun buttons(side: Int, play: Int, gap: Int): View {
        for ((b, d) in listOf(prevBtn to side, playBtn to play, nextBtn to side)) { val p = px(d / 4); b.setPadding(p, p, p, p) }
        for (b in listOf(prevBtn, nextBtn)) b.background = MusicPage.round(0x1FFFFFFF, side * s)
        return row(prevBtn to lp(side, side), playBtn to lp(play, play, left = gap), nextBtn to lp(side, side, left = gap))
    }
    /** Strek og tider. Streken er 10 høy i tegningen, men kan treffes på 40. */
    private fun LinearLayout.line(top: Int) {
        (progress.progressDrawable as? android.graphics.drawable.LayerDrawable)?.let { d -> for (i in 0..1) d.setLayerHeight(i, px(10)) }
        addView(progress.free(), lp(-1, 40, top - 15))
        addView(LinearLayout(context).apply {
            addView(time.free(), lp(0, -2, weight = 1f)); addView(length.free(), lp(-2, -2))
        }, lp(-1, -2, -5))
    }

    fun arrange(v: MusicView) {
        small = v == MusicView.BIG_MAP
        // Flaten går ut til skjermkanten. Alt som står på den, står der det sto
        px(PageShape.EDGE).let { setPadding(px(PageShape.inside(v) - PageShape.card(v)), it, it, it) }
        body.removeAllViews()
        for (x in listOf(time, length)) size(x, 24)
        size(source, 24, side = if (small) Gravity.CENTER else Gravity.START)
        if (small) {
            size(title, 38, side = Gravity.CENTER); size(artist, 26, side = Gravity.CENTER)
            body.addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(px(32), px(132), px(32), px(28))
                addView(row(songsRound to lp(92, 92), cover to lp(220, 220, left = 34), favRound to lp(92, 92, left = 34)), lp(-1, -2))
                addView(title.free(), lp(-1, -2, 14)); addView(artist.free(), lp(-1, -2, 6)); addView(source.free(), lp(-1, -2, 4))
                line(12)
                addView(View(context), lp(1, 0, weight = 1f))
                addView(buttons(100, 120, 36), lp(-1, -2))
            }, LayoutParams(-1, -1))
        } else {
            val big = v == MusicView.MUSIC; val side = if (big) 180 else 0; val pic = if (big) 360 else 300
            size(title, if (big) 60 else 48, 2); size(artist, 32)
            body.addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; setPadding(px(36), px(112), px(36), px(28))
                addView(row(cover to lp(pic, pic), LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(title.free(), lp(-1, -2)); addView(artist.free(), lp(-1, -2, 12)); addView(source.free(), lp(-1, -2, 8))
                    line(38)
                } to lp(0, -2, left = if (big) 80 else 36, weight = 1f)), lp(-1, -2, if (big) 20 else 26).apply { leftMargin = px(side); rightMargin = px(side) })
                addView(buttons(112, 140, 44), lp(-1, -2, if (big) 10 else 34))
            }, LayoutParams(-1, -1))
        }
        overTop = px(if (small) 128 else 124)
        listOf(favPill to 36, songsPill to 0).forEach { (p, right) -> p.layoutParams = LayoutParams(-2, px(72), Gravity.TOP or Gravity.END).apply { topMargin = px(32); rightMargin = px(right) } }
        favPill.measure(0, 0)
        (songsPill.layoutParams as LayoutParams).rightMargin = px(36 + 16) + favPill.measuredWidth
        backRound.layoutParams = LayoutParams(px(88), px(88)).apply { topMargin = px(24); leftMargin = px(24) }
        header()
    }

    private fun header() {
        val open = listsOpen || songsOpen
        songsPill.visibility = if (small) GONE else VISIBLE; favPill.visibility = songsPill.visibility
        backRound.visibility = if (small && open) VISIBLE else GONE
        songsPill.background = MusicPage.round(if (songsOpen) 0x55FFFFFF else 0x1FFFFFFF, 36 * s)
        favPill.background = MusicPage.round(if (listsOpen) 0x55FFFFFF else 0x1FFFFFFF, 36 * s)
    }

    override fun onStart(scope: CoroutineScope) {
        super.onStart(scope)
        scope.launch {
            Ambient.accent.collect { a ->
                ground.set(ColorUtils.blendARGB(a, Color.BLACK, 0.58f), ColorUtils.blendARGB(a, Color.BLACK, 0.81f))
                val soft = ColorUtils.blendARGB(a, 0xFFD0D0D0.toInt(), 0.75f)
                for (t in listOf(artist, time, length)) t.setTextColor(soft)
                playBtn.setColorFilter(if (ColorUtils.calculateLuminance(a) > 0.3) ColorUtils.blendARGB(a, Color.BLACK, 0.84f) else Color.WHITE)
                progress.progressBackgroundTintList = android.content.res.ColorStateList.valueOf(0x33FFFFFF)
            }
        }
    }

    /** Coverets farge, 160 grader, som i tegningen. */
    private class Ground(private val r: Float) : Drawable() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var a = 0; private var b = 0
        fun set(from: Int, to: Int) { if (from == a && to == b) return; a = from; b = to; shade(); invalidateSelf() }
        override fun onBoundsChange(bounds: android.graphics.Rect) = shade()
        private fun shade() {
            val w = bounds.width().toFloat(); val h = bounds.height().toFloat(); if (w <= 0f) return
            val x = sin(Math.toRadians(160.0)).toFloat(); val y = -cos(Math.toRadians(160.0)).toFloat()
            val half = (abs(w * x) + abs(h * y)) / 2
            p.shader = LinearGradient(w / 2 - x * half, h / 2 - y * half, w / 2 + x * half, h / 2 + y * half, intArrayOf(a, b, b), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
        }
        override fun draw(c: Canvas) = c.drawRoundRect(0f, 0f, bounds.width().toFloat(), bounds.height().toFloat(), r, r, p)
        override fun getOutline(o: android.graphics.Outline) = o.setRoundRect(bounds, r)
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(f: android.graphics.ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}

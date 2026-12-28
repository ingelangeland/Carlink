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
    private val keys = SizeKeys(act, s)
    private val mapBtn = SizeKey(act, "Map", keys, 0) { step(view.moreMap(), it, again = true) }
    private val musicBtn = SizeKey(act, "Music", keys, 1) { step(view.moreMusic(), it) }

    init {
        setBackgroundColor(BACK)
        isClickable = false
        addView(field); addView(card); addView(keys, at(1484 - SizeKeys.GLOW, 612 - SizeKeys.GLOW, 208 + 2 * SizeKeys.GLOW, 92 + SizeKeys.GLOW + 16))
        for ((b, k) in listOf(mapBtn to PageKeys.map, musicBtn to PageKeys.music)) addView(b, at(k.x, k.y, k.w, k.h))
        show(false)
    }

    private fun at(x: Int, y: Int, w: Int, h: Int) = LayoutParams(px(w), px(h)).apply { leftMargin = px(x); topMargin = px(y) }

    private fun step(v: MusicView, key: SizeKey, again: Boolean = false) {
        if (v == view) return
        if (again) { works = true; field.carOn() }     // et trykk: bilen er på
        chosen = v
        act.prefs().edit().putString(MusicView.KEY, v.name).apply()
        AppLog.i("map", "view: $v")
        show(again, key); changed(view)
    }

    /** Åpnet på nytt utenfra (Maps-knappen, et sted fra telefonen). */
    fun go(v: MusicView) {
        card.back(); card.back()
        val again = !works; works = true
        if (v != chosen || again) { chosen = v; AppLog.i("map", "view: $v"); show(again); changed(view) }
    }
    fun openLink() = field.openLink()

    /** [by]: knappen som ble trykket. */
    private fun show(again: Boolean, by: SizeKey? = null) {
        val v = view
        val left = PageShape.card(v)
        field.visibility = if (v.hasMap) VISIBLE else GONE
        if (v.hasMap) field.layoutParams = place(0, v.map)
        card.visibility = if (v == MusicView.MAP) GONE else VISIBLE
        if (v != MusicView.MAP) { card.layoutParams = place(left, PageShape.WIDE - left); card.arrange(v) }
        mapBtn.show(PageKeys.hasMap(v), by === mapBtn); musicBtn.show(PageKeys.hasMusic(v), by === musicBtn)
        keys.invalidate()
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

/** Det som er tegnet av Map og Music: den mørke flaten, tegnene, og lyset under musa. Tar ikke imot trykk ([SizeKey]). */
@SuppressLint("ViewConstructor")
class SizeKeys(ctx: Context, private val s: Float) : View(ctx) {
    companion object { /** Så langt når skinnet ut. */ const val GLOW = 34 }
    private val icons = listOf(R.drawable.ic_page_map, R.drawable.ic_page_music).map { ctx.getDrawable(it)!!.mutate() }
    private val on = BooleanArray(2)
    private val hot = FloatArray(2)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glowOf = 0

    fun show(i: Int, shown: Boolean) { if (on[i] != shown) { on[i] = shown; invalidate() } }
    fun hot(i: Int, v: Float) { if (hot[i] != v) { hot[i] = v; if (on[i]) invalidate() } }

    override fun onDraw(c: Canvas) {
        val first = on.indexOf(true); if (first < 0) return
        c.scale(s, s); c.translate(GLOW.toFloat(), GLOW.toFloat())
        val w = PageKeys.map.w.toFloat(); val h = PageKeys.map.h.toFloat(); val r = h / 2
        p.color = 0xEE0E1114.toInt()
        c.drawRoundRect(first * w, 0f, (on.lastIndexOf(true) + 1) * w, h, r, r, p)
        val a = Ambient.accent.value
        for (i in 0..1) if (on[i]) {
            val x = i * w; val lit = hot[i]
            if (lit > 0f) {
                if (glowOf != a) { glowOf = a; val b = r + GLOW; glow.shader = android.graphics.RadialGradient(0f, 0f, b, intArrayOf(ColorUtils.setAlphaComponent(a, 0x88), ColorUtils.setAlphaComponent(a, 0x88), ColorUtils.setAlphaComponent(a, 0x22), a and 0xFFFFFF), floatArrayOf(0f, (r - 6) / b, (r + 14) / b, 1f), Shader.TileMode.CLAMP) }
                glow.alpha = (255 * lit).toInt()
                val n = c.save(); c.translate(x + w / 2, r); c.drawCircle(0f, 0f, r + GLOW, glow); c.restoreToCount(n)
                p.color = ColorUtils.setAlphaComponent(a, (255 * lit).toInt()); c.drawRoundRect(x, 0f, x + w, h, r, r, p)
            }
            val d = (24 + 4 * lit).toInt(); val mx = (x + w / 2).toInt(); val my = r.toInt()
            icons[i].setTint(ColorUtils.blendARGB(Color.WHITE, onAccent(a), lit))
            icons[i].setBounds(mx - d, my - d, mx + d, my + d); icons[i].draw(c)
        }
    }
}

/** Fargen på tegnet når knappen er fylt med fargen fra coveret (spill/pause, og Map og Music under musa). */
private fun onAccent(a: Int) = if (ColorUtils.calculateLuminance(a) > 0.3) ColorUtils.blendARGB(a, Color.BLACK, 0.84f) else Color.WHITE

/**
 * Trykkflaten til Map eller Music. Kan den ikke gjøre mer etter trykket, er den borte, men stedet tar imot trykk litt til ([SpentKey]). Den er en vanlig knapp
 * imens: ellers drar musas magnet neste trykk over på naboen (den når 95 punkter sidelengs, det er 52 dit), og visningen ble den forrige igjen.
 */
@SuppressLint("ViewConstructor")
class SizeKey(ctx: Context, what: String, private val drawn: SizeKeys, private val i: Int, private val press: (SizeKey) -> Unit) : View(ctx), Hover.Target {
    private val growth = Growth(this) { drawn.hot(i, it) }
    private val spent = SpentKey()
    private var works = true
    private fun now() = android.os.SystemClock.uptimeMillis()
    private val end = Runnable { rest() }

    init {
        contentDescription = what; isFocusable = false
        setOnClickListener { if (works) press(this) }
    }

    /** [pressed]: visningen kom av et trykk på denne. */
    fun show(works: Boolean, pressed: Boolean) {
        this.works = works
        if (pressed) spent.stepped(works, now()) else spent.clear()
        drawn.show(i, works); rest()
    }
    private fun rest() {
        removeCallbacks(end)
        val left = spent.left(now())
        visibility = if (works || left > 0) VISIBLE else GONE
        if (!works && left > 0) postDelayed(end, left)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        if (!works && (e.actionMasked == android.view.MotionEvent.ACTION_DOWN || e.actionMasked == android.view.MotionEvent.ACTION_UP)) { spent.again(now()); rest() }
        return super.onTouchEvent(e)
    }
    override var under by growth::under
    override fun setPressed(p: Boolean) { val was = isPressed; super.setPressed(p); if (was != p) growth.wake() }
    override fun onHoverChanged(h: Boolean) { super.onHoverChanged(h); growth.hovered(h) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); growth.attached() }
    override fun onDetachedFromWindow() { removeCallbacks(end); growth.detached(); super.onDetachedFromWindow() }
    override fun onVisibilityChanged(v: View, how: Int) { super.onVisibilityChanged(v, how); if (how != VISIBLE) @Suppress("UNNECESSARY_SAFE_CALL") growth?.let { Hover.gone(this) } }
}

/** Musikken på musikksiden, i de tre størrelsene fra tegningen (løsning 3). Knappene står på samme sted på skjermen i alle ([PageKeys]). Alt om selve musikken ligger i [NowPlayingPanel]. */
@SuppressLint("ViewConstructor")
class MusicCard(ctx: Context, private val s: Float) : NowPlayingPanel(ctx, page = true) {
    private fun px(v: Int) = (v * s + 0.5f).toInt()
    private val ground = Ground(RoundCorners.RADIUS * s)
    private val body = FrameLayout(ctx)
    private var small = false
    private val songsPill = pill("Songs") { toggleSongs() }
    private val favPill = pill("Favorites") { toggleLists() }
    /** Bare i den smale: veien ut av en oversikt. */
    private val backRound = icon(R.drawable.ic_page_back, "Back") { back() }

    /** Sangen, artisten og beskjeden. Er tittelen på to linjer, får den nederste én, så den aldri kommer ned i streken. */
    private val texts = object : LinearLayout(ctx) {
        override fun onMeasure(w: Int, h: Int) {
            val room = MeasureSpec.getSize(h); val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            val gap = source.layoutParams as LinearLayout.LayoutParams
            gap.topMargin = sourceGap; source.maxLines = 2; super.onMeasure(w, free)
            if (measuredHeight > room) { source.maxLines = 1; super.onMeasure(w, free) }
            // Fortsatt litt for høyt (tittel på to linjer i bare musikk): bare luften over linja krymper, så tittel og artist står stille
            if (measuredHeight > room) { gap.topMargin = (sourceGap - (measuredHeight - room)).coerceAtLeast(0); super.onMeasure(w, free) }
            setMeasuredDimension(measuredWidth, room)
        }
    }
    private var sourceGap = 0
    private var view = MusicView.BIG_MAP
    private val listMark = context.getDrawable(R.drawable.ic_page_list)!!.mutate()
    private var marked = false

    /** De tre strekene foran navnet på spillelista, som i tegningen. Beskjedene på samme linje har dem ikke. */
    override fun listShown(on: Boolean) {
        if (on != marked) { marked = on; mark() }
    }
    private fun mark() {
        val z = (source.textSize * 1.1f).toInt()
        listMark.setBounds(0, 0, z, z)
        source.setCompoundDrawables(if (marked) listMark else null, null, null, null)
        source.compoundDrawablePadding = px(10)
    }

    init {
        background = ground
        clipToOutline = true; outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        cover.background = MusicPage.round(0x1FFFFFFF, 24 * s)
        progress.setPadding(0, 0, 0, 0); progress.minimumHeight = 0
        for (t in listOf(title, artist, source, time, length)) { t.includeFontPadding = false; t.ellipsize = TextUtils.TruncateAt.END }
        under = body
        addView(body, LayoutParams(-1, -1))
        // Alt ligger fast i [body]; [arrange] endrer bare plass og størrelse
        texts.orientation = LinearLayout.VERTICAL
        for (t in listOf(title, artist, source)) { t.gravity = Gravity.START; texts.addView(t, LinearLayout.LayoutParams(-1, -2)) }
        title.maxLines = 2; artist.maxLines = 1
        for (t in listOf(time, length)) t.setTextSize(TypedValue.COMPLEX_UNIT_PX, 24 * s)
        time.gravity = Gravity.START; length.gravity = Gravity.END
        (progress.progressDrawable as? android.graphics.drawable.LayerDrawable)?.let { d -> for (i in 0..1) d.setLayerHeight(i, px(10)) }
        for ((b, k) in listOf(prevBtn to PageKeys.prev, playBtn to PageKeys.play, nextBtn to PageKeys.next)) {
            val p = px(k.w) / 4; b.setPadding(p, p, p, p)
            if (b !== playBtn) b.background = MusicPage.round(0x1FFFFFFF, k.w * s)
        }
        for (v in listOf(cover, texts, progress, time, length, prevBtn, playBtn, nextBtn)) body.addView(v)
        addView(songsPill); addView(favPill); addView(backRound)
        onLists = { header() }
    }

    private fun pill(t: String, run: () -> Unit) = with(MusicPage) { context.text(t, 28 * s, Color.WHITE, true) }.apply {
        gravity = Gravity.CENTER; background = MusicPage.round(0x1FFFFFFF, 36 * s); isFocusable = false; setOnClickListener { run() }
    }
    private fun icon(res: Int, what: String, run: () -> Unit) = ImageView(context).apply {
        setImageResource(res); scaleType = ImageView.ScaleType.FIT_CENTER; setPadding(px(23), px(23), px(23), px(23)); contentDescription = what
        background = MusicPage.round(0x1FFFFFFF, 46 * s); isFocusable = false; setOnClickListener { run() }
    }

    /** Plassen på skjermen, i en 1920 bred tegning. */
    private fun at(x: Int, y: Int, w: Int, h: Int) = LayoutParams(px(w), if (h > 0) px(h) else h).apply {
        leftMargin = px(x) - px(PageShape.inside(view)); topMargin = px(y) - px(PageShape.EDGE) }
    private fun at(k: PageKeys.Spot) = at(k.x, k.y, k.w, k.h)

    fun arrange(v: MusicView) {
        view = v; small = v == MusicView.BIG_MAP
        val big = v == MusicView.MUSIC
        // Flaten går ut til skjermkanten. Alt som står på den, står der det sto
        px(PageShape.EDGE).let { setPadding(px(PageShape.inside(v)) - px(PageShape.card(v)), it, it, it) }
        val from = if (small) 1308 else if (big) 700 else 1340; val wide = RIGHT - from
        cover.layoutParams = if (small) at(1308, 150, 200, 200) else if (big) at(100, 100, 520, 520) else at(1004, 150, 300, 300)
        val top = if (small) 164 else if (big) 156 else 166
        texts.layoutParams = if (small) at(1528, top, RIGHT - 1528, LINE - 13 - top) else at(from, top, wide, LINE - 13 - top)
        for ((t, z) in listOf(title to if (small) 38f else if (big) 60f else 48f, artist to if (small) 26f else 32f, source to if (small) 24f else if (big) 28.6f else 26f)) t.setTextSize(TypedValue.COMPLEX_UNIT_PX, z * s)
        (artist.layoutParams as LinearLayout.LayoutParams).topMargin = px(if (small) 6 else 10)
        sourceGap = px(if (small) 12 else 11)
        mark()
        // Streken er 10 høy i tegningen, men kan treffes på 40
        progress.layoutParams = at(from, LINE + 5 - 20, wide, 40)
        time.layoutParams = at(from, LINE + 20, 200, -2); length.layoutParams = at(RIGHT - 200, LINE + 20, 200, -2)
        prevBtn.layoutParams = at(PageKeys.prev); playBtn.layoutParams = at(PageKeys.play); nextBtn.layoutParams = at(PageKeys.next)
        songsPill.layoutParams = at(PageKeys.songs); favPill.layoutParams = at(PageKeys.favorites)
        backRound.layoutParams = at(PageShape.inside(v) + 24, 40, 88, 88)
        overTop = px(PageKeys.LIST_TOP) - px(PageShape.EDGE); overEnd = px(PageShape.TALL - PageKeys.LIST_END) - px(PageShape.EDGE)
        over?.let { it.layoutParams = (it.layoutParams as LayoutParams).apply { topMargin = overTop; bottomMargin = overEnd } }
        header()
    }

    private fun header() {
        val open = listsOpen || songsOpen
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
                playBtn.setColorFilter(onAccent(a)); listMark.setTint(a)
                progress.progressBackgroundTintList = android.content.res.ColorStateList.valueOf(0x33FFFFFF)
            }
        }
    }

    private companion object { /** Høyre kant på alt i musikken, og høyden streken står i. */ const val RIGHT = 1868; const val LINE = 398 }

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

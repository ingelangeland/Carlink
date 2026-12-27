package no.carlink

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.PathParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Kalenderen (eier, 27. desember 2026: trykk på klokka). Bygges når den åpnes og kastes når den er lukket, så den koster ingenting ellers. Alt den viser
 * kommer fra [CarCalendar] (avtalene og turnusen fra telefonen) og [CalendarRules].
 */
@SuppressLint("ViewConstructor")
class CalendarPanel(ctx: Context, blurTarget: View, private val gone: (CalendarPanel) -> Unit) :
    GlassOverlay(ctx, blurTarget, floor = if (CarLook.showroom(ctx)) Showroom.menuFloor() else ColorDrawable(0xFF000000.toInt())) {
    private val page = CalendarPage(ctx) { close() }
    override val body: View get() = page

    init { addView(page, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)) }

    override fun onStart(scope: CoroutineScope) {
        super.onStart(scope)
        scope.launch { combine(CarCalendar.appointments, CarCalendar.shift, Hub.connected) { a, s, c -> Triple(a, s, c) }.collect { (a, s, c) -> page.set(a, s, c) } }
        // Midnatt, og klokka eller tidssonen som stilles. Bare mens kalenderen er åpen
        ContextCompat.registerReceiver(context, clock, IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
    }
    override fun onStop() { runCatching { context.unregisterReceiver(clock) }; super.onStop() }
    private val clock = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { page.tick() } }

    override fun onTheme(t: Ambient.Theme) = page.colour(t.accent)
    override fun onOpening() { CarCalendar.load(context); page.open() }
    override fun onClosing() { page.settle(); AppLog.i("ui", "calendar closed") }
    override fun onClosed() { post { gone(this) } }
}

/** Selve siden, på tegningen 1920 × 720. Alt som står stille, tegnes i ett. Dagene og knappene er egne små flater, så bare de tegnes når de vokser. */
@SuppressLint("ViewConstructor")
class CalendarPage(ctx: Context, private val back: () -> Unit) : ViewGroup(ctx) {
    private companion object {
        const val WORK = 0xFFFFB64D.toInt(); const val RED = 0xFFFF7D74.toInt()
        const val WEEK = 0xFF8F949E.toInt(); const val DAYS = 0xFFAEB3BC.toInt(); const val BLACK = 0xFF000000.toInt()
        /** Dagene utenfor måneden. */
        const val AWAY = 0.36f
        const val LEFT = 36f; const val WIDE = 590f; const val TOP = 104f; const val LOW = 712f; const val RIGHT = 1884f; const val FROM = 676f
        /** Midten av navnet på måneden. */
        const val MID = 1322f
        const val ROWS = 6
        const val HOME = "M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z"
        const val JOB = "M20 6h-4V4c0-1.11-.89-2-2-2h-4c-1.11 0-2 .89-2 2v2H4c-1.11 0-1.99.89-1.99 2L2 19c0 1.11.89 2 2 2h16c1.11 0 2-.89 2-2V8c0-1.11-.89-2-2-2zm-6 0h-4V4h4v2z"
        const val FLAG = "M14.4 6L14 4H5v17h2v-7h5.6l.4 2h7V6z"
        const val OUT = "M12 4l-1.41 1.41L16.17 11H4v2h12.17l-5.58 5.59L12 20l8-8z"
        const val PHONE = "M2.1 2.1.7 3.5 5 7.8V21c0 1.1.9 2 2 2h10c1 0 1.8-.7 2-1.7l1.5 1.5 1.4-1.4zM7 18V9.8L15.2 18zM17 5v9.2l2 2V3c0-1.1-.9-2-2-2H7c-.6 0-1.1.2-1.5.6L8.9 5z"
    }

    private val f = UiScale.factor(ctx)
    private var k = 1f
    private var accent = Ambient.theme.value.accent
    private val soft get() = ColorUtils.blendARGB(Showroom.WHITE, accent, 0.55f)

    private var got: Appointments? = null
    private var shift: Rotation? = null
    private var shiftKnown = false
    private var connected = false
    private var byDay: Map<Int, List<Entry>> = emptyMap()

    private var today = 0
    private var month = 0
    /** Dagen du har trykket på. null = i dag. */
    private var chosen: Int? = null
    private val day get() = chosen ?: today

    // ---------------------------------------------------------------- flatene

    /** En dag eller en knapp. Trykkflaten står stille; det som er tegnet i den vokser. */
    private inner class Spot(val paint: (Canvas, Float) -> Unit) : View(context), Hover.Target {
        val box = RectF()
        private val growth = Growth(this) { invalidate() }
        val hot get() = growth.hot
        override var under by growth::under
        override fun onDraw(c: Canvas) { c.scale(k, k); c.translate(-box.left, -box.top); paint(c, growth.hot) }
        override fun setPressed(p: Boolean) { val was = isPressed; super.setPressed(p); if (was != p) growth.wake() }
        override fun onHoverChanged(h: Boolean) { super.onHoverChanged(h); growth.hovered(h) }
        override fun onAttachedToWindow() { super.onAttachedToWindow(); growth.attached() }
        override fun onDetachedFromWindow() { growth.detached(); super.onDetachedFromWindow() }
        override fun onWindowVisibilityChanged(v: Int) { super.onWindowVisibilityChanged(v); if (v != VISIBLE) Hover.gone(this) }
    }
    private fun spot(l: Float, t: Float, r: Float, b: Float, name: String, click: () -> Unit, paint: (Canvas, Float) -> Unit) =
        Spot(paint).also { it.box.set(l, t, r, b); it.contentDescription = name; it.setOnClickListener { click() }; addView(it) }

    private val title = Showroom.text(33f * f); private val arrow = Showroom.text(52f * f); private val todayText = Showroom.text(32f * f)
    private val monthWide = 470f * max(1f, f * 0.88f)
    private val weekWide = 70f * max(1f, f * 0.9f); private val cellWide = (RIGHT - FROM - weekWide) / 7
    private val headTall = 36f * max(1f, f * 0.92f); private val cellTall = (LOW - TOP - headTall) / ROWS

    private val cells: List<Spot>

    /**
     * En måned som glir: hele bildet tegnes én gang til et lag i grafikkbrikken, og så flyttes bare laget. Dagene under står alt på plassen sin (uten å
     * tegnes), så et trykk treffer den nye måneden der den stopper.
     */
    private inner class Sheet(val box: RectF) : View(context) {
        var paint: ((Canvas) -> Unit)? = null
            set(p) { field = p; setLayerType(if (p == null) LAYER_TYPE_NONE else LAYER_TYPE_HARDWARE, null); translationX = 0f; invalidate() }
        override fun onDraw(c: Canvas) { c.scale(k, k); c.translate(-box.left, -box.top); paint?.invoke(c) }
    }
    /** Åpningen månedene glir i, så de ikke går over resten av siden. Synes bare mens de glir. */
    private inner class Window(val box: RectF) : ViewGroup(context) {
        val old = Sheet(box); val new = Sheet(box)
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS; visibility = INVISIBLE; addView(old); addView(new) }
        override fun onMeasure(w: Int, h: Int) { setMeasuredDimension(MeasureSpec.getSize(w), MeasureSpec.getSize(h)); old.measure(w, h); new.measure(w, h) }
        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) { old.layout(0, 0, r - l, b - t); new.layout(0, 0, r - l, b - t) }
        fun set(from: ((Canvas) -> Unit)?, to: ((Canvas) -> Unit)?) { if (to == null && visibility != VISIBLE) return; old.paint = from; new.paint = to; visibility = if (to == null) INVISIBLE else VISIBLE }
        fun move() { old.translationX = (slide.old * width).roundToInt().toFloat(); new.translationX = (slide.new * width).roundToInt().toFloat() }
    }
    private val slide = MonthSlide()
    private val days = Window(RectF(FROM, TOP + headTall, Showroom.W, Showroom.H))
    private val head = Window(RectF(MID - monthWide / 2 + 100f, 24f, MID + monthWide / 2 - 100f, 100f))

    init {
        setWillNotDraw(false)
        addView(days); addView(head)
        val arrowWide = arrow.measureText("‹")
        spot(24f, 24f, LEFT + arrowWide + 14f + title.measureText("Calendar") + 18f, 100f, "Back", back) { c, hot ->
            arrow.color = accent; centre(c, "‹", LEFT + arrowWide / 2, 58f, arrow, 0.2f * hot, hot)
            left(c, "Calendar", LEFT + arrowWide + 14f, 62f, title, 0.08f * hot, hot)
        }
        val a = MID - monthWide / 2; val b = MID + monthWide / 2 - 100f
        spot(a, 24f, a + 100f, 100f, "Previous month", { step(-1) }) { c, hot -> arrow.color = accent; centre(c, "‹", a + 50f, 58f, arrow, 0.25f * hot, hot) }
        spot(b, 24f, b + 100f, 100f, "Next month", { step(1) }) { c, hot -> arrow.color = accent; centre(c, "›", b + 50f, 58f, arrow, 0.25f * hot, hot) }
        val w = 150f * max(1f, f)
        spot(RIGHT - w, 24f, RIGHT, 100f, "Today", { today() }) { c, hot ->
            todayText.color = soft; val tw = todayText.measureText("Today"); centre(c, "Today", RIGHT - 10f - tw / 2, 62f, todayText, 0.1f * hot, hot)
        }
        cells = List(ROWS * 7) { i ->
            val x = FROM + weekWide + i % 7 * cellWide; val y = TOP + headTall + i / 7 * cellTall
            spot(x, y, x + cellWide, y + cellTall, "", { pick(i) }) { c, hot -> if (!slide.running) number(c, month, i, hot) }
        }
    }

    // ---------------------------------------------------------------- det som skjer

    fun set(a: Appointments?, s: CarCalendar.Shift?, on: Boolean) {
        got = a.takeIf { on }; shift = s?.rotation; shiftKnown = s?.known == true; connected = on
        sort(); show()
    }
    private fun sort() { byDay = got?.days(TimeZone.getDefault()).orEmpty() }
    /** Fargen fra coveret glir over i den nye: tegnes når den er framme, ikke for hvert steg. */
    fun colour(c: Int) { removeCallbacks(recolour); wanted = c; if (c != accent) postDelayed(recolour, 300) }
    private var wanted = accent
    private val recolour = Runnable { accent = wanted; show() }
    private fun now() = CalendarRules.dayOf(System.currentTimeMillis(), TimeZone.getDefault())

    /** Når kalenderen åpnes: rett til i dag. */
    fun open() { today = now(); month = CalendarRules.month(today); chosen = null; show() }
    /** Knappen Today. Ligger måneden et annet sted, glir den inn fra den siden, i ett glid uansett hvor langt det er. */
    private fun today() { today = now(); chosen = null; turn(CalendarRules.month(today)) }
    /** Pilene og rulleknappene. */
    private fun step(by: Int) = turn(CalendarRules.month(month, by))

    /** Glid til måneden [to]. Glir det alt, er det gamle glidet over med en gang. */
    private fun turn(to: Int) {
        val from = month
        month = to; show()
        if (width == 0 || !Showroom.moves(context) || !slide.start(from, to)) return
        days.set(sheet(from), sheet(to)); head.set(name(from), name(to))
        glide()
        removeCallbacks(tick); at = AnimationUtils.currentAnimationTimeMillis(); postOnAnimation(tick)
    }
    private fun glide() { days.move(); head.move() }
    private var at = 0L
    private val tick = object : Runnable {
        override fun run() {
            val now = AnimationUtils.currentAnimationTimeMillis()
            slide.step(now - at); at = now
            if (slide.running) { glide(); postOnAnimation(this) } else settle()
        }
    }
    /** Ingenting glir (lenger), og lagene er borte fra minnet. */
    private fun rest() { removeCallbacks(tick); slide.stop(); days.set(null, null); head.set(null, null) }
    /** Måneden rett på plass, om den glir. */
    fun settle() { if (days.visibility == VISIBLE) { rest(); redraw() } }
    override fun onDetachedFromWindow() { rest(); super.onDetachedFromWindow() }
    private fun pick(i: Int) {
        val n = CalendarRules.grid(month) + i
        chosen = n.takeIf { it != today }; month = CalendarRules.month(n); show()
    }

    private var zone = TimeZone.getDefault().id
    /** Hvert minutt: bare når dagen eller tidssonen er en annen, er det noe å gjøre. */
    fun tick() {
        val n = now(); val z = TimeZone.getDefault().id
        if (n == today && z == zone) return
        // Sto måneden på i dag, følger den med inn i den nye
        if (month == CalendarRules.month(today) && chosen == null) month = CalendarRules.month(n)
        today = n; zone = z; if (chosen == n) chosen = null
        sort(); show()
    }

    private fun show() {
        rest()
        if (month == 0 && today == 0) return
        val from = CalendarRules.grid(month)
        cells.forEachIndexed { i, c -> CalendarRules.date(from + i).let { c.contentDescription = "${it.day} ${CalendarRules.MONTHS[it.month - 1]}" } }
        plan(); redraw()
    }
    private fun redraw() { for (i in 0 until childCount) getChildAt(i).invalidate(); invalidate() }

    // ---------------------------------------------------------------- plass

    override fun onMeasure(w: Int, h: Int) {
        val pw = MeasureSpec.getSize(w); val ph = MeasureSpec.getSize(h)
        setMeasuredDimension(pw, ph); k = Showroom.scale(pw, ph)
        for (i in 0 until childCount) getChildAt(i).let { v -> val b = place(v); v.measure(exactly(b.right, b.left), exactly(b.bottom, b.top)) }
    }
    private fun place(v: View) = (v as? Spot)?.box ?: (v as Window).box
    private fun exactly(to: Float, from: Float) = MeasureSpec.makeMeasureSpec((to * k).roundToInt() - (from * k).roundToInt(), MeasureSpec.EXACTLY)
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (i in 0 until childCount) getChildAt(i).let { val x = (place(it).left * k).roundToInt(); val y = (place(it).top * k).roundToInt(); it.layout(x, y, x + it.measuredWidth, y + it.measuredHeight) }
    }

    // Rulleknappene (eier, 27. desember 2026) er sveip der musa står: rull ned = neste måned, rull opp = forrige
    private val swipe = MonthSwipe()
    /** Er dette et sveip? Da skifter måneden, høyst én gang for hvert sveip. */
    private fun swiped(e: MotionEvent): Boolean {
        val by = swipe.move(e.x, e.y, e.eventTime, height) ?: return false
        if (by != 0) { step(by); AppLog.i("ui", "calendar scrolled to the ${if (by > 0) "next" else "previous"} month") }
        return true
    }
    /** Begynte sveipet på en dag eller en knapp, tas det fra den, så den ikke blir trykket. */
    override fun onInterceptTouchEvent(e: MotionEvent) = when (e.actionMasked) {
        MotionEvent.ACTION_DOWN -> { swipe.down(e.x, e.y); false }
        MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> swiped(e)
        else -> false
    }
    /** Trykk mellom knappene gjør ingenting (ellers lukket de kalenderen). */
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_MOVE || e.actionMasked == MotionEvent.ACTION_UP) swiped(e)
        return true
    }

    // ---------------------------------------------------------------- tegning

    /** Det som står stille, regnet ut én gang for hver endring. [shown] = det som hører til måneden: borte mens den glir. */
    private val still = ArrayList<(Canvas) -> Unit>()
    private val shown = ArrayList<(Canvas) -> Unit>()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val icons = HashMap<String, Path>()

    override fun onDraw(c: Canvas) { c.save(); c.scale(k, k); still.forEach { it(c) }; if (!slide.running) shown.forEach { it(c) }; c.restore() }

    private fun icon(c: Canvas, name: String, x: Float, y: Float, size: Float, color: Int) {
        val path = icons.getOrPut(name) { PathParser.createPathFromPathData(name) }
        p.shader = null; p.color = color
        c.save(); c.translate(x, y); c.scale(size / 24f, size / 24f); c.drawPath(path, p); c.restore()
    }
    /** Ett ord med midten i ([x], [y]), [grow] større, med skinn når musa er på det. */
    private fun centre(c: Canvas, s: String, x: Float, y: Float, t: TextPaint, grow: Float = 0f, hot: Float = 0f) {
        c.save(); if (grow > 0f) c.scale(1 + grow, 1 + grow, x, y)
        if (hot > 0f) Showroom.line(s, TextPaint(t)).let { Showroom.halo(c, it, x - it.width / 2f, y - it.height / 2f, accent, 0.85f * min(hot, 1f)) }
        c.drawText(s, x - t.measureText(s) / 2, y - (t.ascent() + t.descent()) / 2, t)
        c.restore()
    }
    private fun left(c: Canvas, s: String, x: Float, y: Float, t: TextPaint, grow: Float = 0f, hot: Float = 0f) {
        c.save(); if (grow > 0f) c.scale(1 + grow, 1 + grow, x, y); centre(c, s, x + t.measureText(s) / 2, y, t, 0f, hot); c.restore()
    }

    private fun work(n: Int) = shift?.at(n)

    private val numbers = TextPaint(Showroom.text(36f)); private val trips = TextPaint(Showroom.text(23f))
    /** Dagen i rute [i]: tallet, flagget, reisen og prikkene. */
    private fun number(c: Canvas, month: Int, i: Int, hot: Float) {
        val n = CalendarRules.grid(month) + i; val d = CalendarRules.date(n)
        val w = work(n); val trip = w != null && (w.out || w.home); val holiday = CalendarRules.holiday(n); val list = byDay[n].orEmpty()
        val away = CalendarRules.month(n) != month; val see = if (away) AWAY else 1f; val now = n == today
        val x = FROM + weekWide + i % 7 * cellWide; val y = TOP + headTall + i / 7 * cellTall; val mid = x + cellWide / 2
        val size = min(f, if (trip) 1.05f else 1.16f)
        val nw = (44 * size * if (d.day > 9) 1.15f else 1f).roundToInt().toFloat(); val nh = (44 * size).roundToInt().toFloat()
        val ny = y + (cellTall - nh) / 2 - if (trip || list.isNotEmpty()) 12f else 0f
        val dark = trip && !away
        numbers.textSize = 36f * size
        numbers.color = Showroom.alpha(if (now || dark) BLACK else if (holiday != null && !trip) RED else Showroom.WHITE, see)
        val grow = 0.22f * hot
        if (now) {
            c.save(); c.scale(1 + grow, 1 + grow, mid, ny + nh / 2)
            if (hot > 0f) { box.set(mid - nw / 2, ny, mid + nw / 2, ny + nh); Showroom.halo(c, box, 14f, 16f, accent, 0.8f * min(hot, 1f)) }
            p.shader = null; p.color = Showroom.alpha(Showroom.WHITE, see); c.drawRoundRect(mid - nw / 2, ny, mid + nw / 2, ny + nh, 14f, 14f, p)
            c.restore()
        }
        centre(c, d.day.toString(), mid, ny + nh / 2, numbers, grow, if (now) 0f else hot)
        if (holiday != null) icon(c, FLAG, mid + nw / 2 + 6f, ny - 2f, 26f, Showroom.alpha(if (dark) BLACK else if (trip) Showroom.WHITE else RED, see))
        if (trip) {
            val name = if (w!!.out) "Out" else "Home"; val s = 22f * min(f, 1.15f); val tall = 26f * min(f, 1.08f); val top = ny + nh - 1f
            trips.textSize = 23f * min(f, 1.08f); trips.color = Showroom.alpha(if (dark) BLACK else Showroom.WHITE, see)
            val l = mid - (s + 6f + trips.measureText(name)) / 2
            icon(c, if (w.out) OUT else HOME, l, top + (tall - s) / 2, s, trips.color)
            left(c, name, l + s + 6f, top + tall / 2, trips)
        }
        if (list.isEmpty()) return
        p.shader = null
        if (trip) { p.color = Showroom.alpha(if (dark) BLACK else accent, see); c.drawCircle(x + 20.5f, y + 18.5f, 4.5f, p); return }
        p.color = Showroom.alpha(accent, see)
        val dots = min(3, list.size)
        for (j in 0 until dots) c.drawCircle(mid + (j - (dots - 1) / 2f) * 17f, ny + nh + 11f, 4.5f, p)
    }

    /** Hele måneden [m] slik den står i ro, med det musa er på forstørret: til glidet. */
    private fun sheet(m: Int): (Canvas) -> Unit {
        val under = grid(m)
        return { c ->
            under(c)
            cells.forEachIndexed { i, v -> c.save(); c.clipRect(v.box); number(c, m, i, v.hot); c.restore() }
        }
    }
    private fun name(m: Int): (Canvas) -> Unit {
        val d = CalendarRules.date(m); val name = "${CalendarRules.MONTHS[d.month - 1]} ${d.year}"; val head = Showroom.text(36f * min(f, 1.2f))
        return { c -> centre(c, name, MID, 62f, head) }
    }
    private fun month() {
        val weeks = Showroom.text(22f * f, WEEK, Showroom.narrowPlain); val names = Showroom.text(23f * f, DAYS, Showroom.narrowPlain); val x0 = FROM + weekWide
        still += { c ->
            centre(c, "Week", FROM + (weekWide - 10f) / 2, TOP + headTall / 2, weeks)
            for (i in 0..6) centre(c, CalendarRules.WEEKDAYS[i].take(3), x0 + i * cellWide + (cellWide - 20f) / 2, TOP + headTall / 2, names)
        }
        shown += name(month); shown += grid(month)
    }
    /** Båndene over dagene på jobb, ukene og streken under den valgte dagen, i måneden [m]. */
    private fun grid(m: Int): (Canvas) -> Unit {
        val from = CalendarRules.grid(m); val weeks = Showroom.text(22f * f, WEEK, Showroom.narrowPlain); val x0 = FROM + weekWide; val y0 = TOP + headTall
        val i = (chosen ?: -1) - from; val line = chosen != null && i in 0 until ROWS * 7
        return { c ->
            for (r in 0 until ROWS) centre(c, CalendarRules.week(from + r * 7).toString(), FROM + (weekWide - 10f) / 2, y0 + (r + 0.5f) * cellTall, weeks)
            for (r in 0 until ROWS) bands(c, m, from + r * 7, x0, y0 + r * cellTall + 4f)
            if (line) {
                val x = x0 + i % 7 * cellWide - 10f; val y = y0 + (i / 7 + 1) * cellTall - 6f; val w = cellWide + 20f
                Showroom.spot(c, x + w / 2, y, w / 2, 9f, accent, 0.85f)
                Showroom.spot(c, x + w / 2, y, w * 0.36f, 2.2f, Showroom.WHITE, 1f)
            }
        }
    }

    private val corners = FloatArray(8)
    private val shape = Path()
    /** Dagene på jobb i én uke. Like dager etter hverandre er ett bånd, så det ikke blir streker mellom dem. */
    private fun bands(c: Canvas, month: Int, from: Int, x: Float, y: Float) {
        var i = 0
        while (i < 7) {
            val d = work(from + i); val away = CalendarRules.month(from + i) != month; var to = i + 1
            if (d != null && d.working) {
                if (!d.out && !d.home) while (to < 7 && work(from + to)!!.let { it.working && !it.home } && (CalendarRules.month(from + to) != month) == away) to++
                band(c, x + i * cellWide, x + to * cellWide + 0.5f, y, d, away)
            }
            i = to
        }
    }
    private fun band(c: Canvas, x: Float, r: Float, y: Float, d: Rotation.Day, away: Boolean) {
        val see = if (away) AWAY else 1f; val b = y + cellTall - 8f
        val l = if (d.out) 20f else 0f; val e = if (d.home) 20f else 0f
        fun outline(by: Float) {
            box.set(if (d.out) x + by else x, y + by, if (d.home) r - by else r, b - by)
            corners[0] = max(0f, l - by); corners[1] = corners[0]; corners[6] = corners[0]; corners[7] = corners[0]
            corners[2] = max(0f, e - by); corners[3] = corners[2]; corners[4] = corners[2]; corners[5] = corners[2]
            shape.rewind(); shape.addRoundRect(box, corners, Path.Direction.CW)
        }
        // Tonet mot svart i stedet for gjennomsiktig, så kanten ikke synes gjennom flaten
        fun tone(color: Int) = if (away) ColorUtils.blendARGB(BLACK, color, see) else color
        p.shader = null
        outline(0f); p.color = tone(WORK); c.drawPath(shape, p)
        if ((d.out || d.home) && !away) return
        outline(3f); p.color = tone(ColorUtils.blendARGB(BLACK, WORK, 0.3f)); c.drawPath(shape, p)
    }

    // ---------------------------------------------------------------- venstre side

    private fun paint(size: Float, color: Int = Showroom.WHITE, font: Typeface = Showroom.narrow) = Showroom.text(size * f, color, font)
    private val small get() = paint(21f, Showroom.SUB, Showroom.plain)

    /** Teksten i en rute som er [wide] bred, høyst [lines] linjer. Linjehøyden er [high] av skriften. */
    private fun block(s: String, t: TextPaint, wide: Float, lines: Int, high: Float): StaticLayout {
        val natural = t.descent() - t.ascent()
        return StaticLayout.Builder.obtain(s, 0, s.length, t, max(1, wide.toInt())).setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false)
            .setLineSpacing(high * t.textSize - natural, 1f).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build()
    }
    /** Høyden teksten tar. (Den siste linjen har ikke mellomrommet under seg.) */
    private fun StaticLayout.tall(high: Float) = lineCount * high * paint.textSize
    private fun put(l: StaticLayout, x: Float, y: Float) { still += { c -> c.save(); c.translate(x, y); l.draw(c); c.restore() } }
    /** Legger inn teksten og gir der den slutter. */
    private fun write(s: String, t: TextPaint, x: Float, y: Float, wide: Float = WIDE, lines: Int = 1, high: Float = 1.2f): Float { val l = block(s, t, wide, lines, high); put(l, x, y); return y + l.tall(high) }

    private fun plan() {
        still.clear(); shown.clear(); month()
        var y = status(108f) + 30f
        val n = day; val rest = CalendarRules.holiday(n)
        y = write(if (n == today) "Today, ${CalendarRules.short(n)}" else CalendarRules.long(n), paint(33f), LEFT, y)
        if (chosen != null) work(n)?.let { d ->
            y = write(when {
                d.out -> "At work, travel day out"; d.home -> "At work, travel day home"
                d.working -> "At work, day ${d.index + 1} of ${shift!!.on}"; else -> "At home, day off ${d.index - shift!!.on + 1} of ${shift!!.off}"
            }, small, LEFT, y, high = 1.25f)
        }
        if (rest != null) y = write(rest, paint(21f, RED, Showroom.plain), LEFT, y, high = 1.25f)
        y += 2f
        val a = got
        if (!connected) return missing(y + 20f, "Phone not connected", if (shift == null) "Shift and appointments come from the phone and show here when it is connected."
            else "Appointments show here when the phone is connected. The shift is the last one received.")
        if (a == null) return missing(y + 20f, "No appointments received", "They come from CarLink Sender on the phone, with «Calls and messages» on.")
        if (!a.access) return missing(y + 20f, "No access to the calendar", "Allow Calendar for CarLink Sender on the phone.")
        if (n !in a.first..a.last) return Unit.also { write("Appointments are not shown this far away", paint(26f, Showroom.SUB, Showroom.plain), LEFT, y + 12f, lines = 2) }
        val list = byDay[n].orEmpty()
        if (list.isEmpty()) { write("No appointments", paint(26f, Showroom.SUB, Showroom.plain), LEFT, y + 12f); y += 50f * f }
        else y = rows(list.map { row(it, null) }, y, 704f, more = true)
        if (y > 704f - 120f * f) return
        val next = byDay.keys.filter { it > n }.sorted().asSequence().flatMap { d -> byDay.getValue(d).filter { it.starts }.map { row(it, d) } }.take(5).toList()
        if (next.isEmpty()) return
        write("Next", paint(26f, DAYS, Showroom.narrowPlain), LEFT, y + 16f)
        rows(next, y + 16f + 32f * f, 708f, more = false)
    }

    private class Row(val tall: Float, val add: (Float) -> Unit)
    /** Én avtale: klokka til venstre. Med [on]: dagen over, for dem som kommer. */
    private fun row(e: Entry, on: Int?): Row {
        val x = if (on == null) LEFT + 112f * f + 16f else LEFT
        val name = block(e.title.ifBlank { "No title" }, paint(29f), LEFT + WIDE - x, 2, 1.2f)
        val time = if (on == null) block(e.time, paint(29f, soft), 112f * f + 12f, 1, 1.2f)
            else block(CalendarRules.short(on) + if (e.time == Appointments.ALL_DAY) "" else " · " + e.time, paint(23f, soft), WIDE, 1, 1.2f)
        val place = if (on == null && e.place.isNotBlank()) block(e.place, small, LEFT + WIDE - x, 1, 1.25f) else null
        val above = if (on == null) 0f else time.tall(1.2f)
        val tall = 9f + above + name.tall(1.2f) + (place?.tall(1.25f) ?: 0f) + 11f
        return Row(tall) { y ->
            put(time, LEFT, y + 9f); put(name, x, y + 9f + above); place?.let { put(it, x, y + 9f + above + name.tall(1.2f)) }
            still += { c -> Showroom.underLine(c, LEFT, y + tall - 2f, LEFT + WIDE) }
        }
    }
    /** Så mange som får plass over [low]. [more] = si fra om resten, og hold av plass til det. */
    private fun rows(list: List<Row>, from: Float, low: Float, more: Boolean): Float {
        var n = 0; var y = from
        fun fit(to: Float) { n = 0; y = from; while (n < list.size && y + list[n].tall <= to) y += list[n++].tall }
        fit(low); if (more && n < list.size) fit(low - 30f * f)
        y = from; for (i in 0 until n) { list[i].add(y); y += list[i].tall }
        if (more && n < list.size) { write("+${list.size - n} more", small, LEFT, y + 4f, high = 1.25f); y = low }
        return y
    }

    private fun missing(y: Float, what: String, why: String) {
        still += { c -> icon(c, PHONE, LEFT, y, 58f, WORK) }
        val t = write(what, paint(31f), LEFT + 78f, y, WIDE - 78f, 2)
        write(why, small, LEFT + 78f, t + 6f, WIDE - 78f, 5, 1.25f)
    }

    /** Hjemme eller på jobb, og dager til neste reise. Gir der den slutter. */
    private fun status(y: Float): Float {
        val s = shift
        if (s == null) {
            val head = block("No shift yet", paint(31f), WIDE - 80f, 1, 1.2f)
            val sub = block(if (shiftKnown || !connected) "Set it in the Turnus app on the phone" else "Comes from the Turnus app on the phone", small, WIDE - 80f, 1, 1.25f)
            val inside = head.tall(1.2f) + sub.tall(1.25f); val tall = max(60f, inside); val t = y + (tall - inside) / 2
            still += { c -> icon(c, JOB, LEFT, y + (tall - 60f) / 2, 60f, WEEK) }
            put(head, LEFT + 80f, t); put(sub, LEFT + 80f, t + head.tall(1.2f))
            return y + tall
        }
        val d = s.at(today); val left = s.left(today)
        val note = if (!d.working) (if (left == 1) "day to next trip" else "days to next trip") else if (left == 0) "Home today" else if (left == 1) "day until home" else "days until home"
        val number = Showroom.text(78f * min(f, 1.1f)); val digits = if (d.working && left == 0) "" else left.toString()
        val side = 150f * f; val sideX = LEFT + WIDE - side; val numberX = sideX - 20f - number.measureText(digits)
        val room = numberX - 10f - (LEFT + 86f)
        val head = Showroom.text(40f * min(f, 1.2f)); fit(head, if (d.working) "At work" else "At home", room)
        val line = if (d.out) "Travel day out" else if (d.home) "Travel day home" else if (d.working) "Day ${d.index + 1} of ${s.on}" else "Day off ${d.index - s.on + 1} of ${s.off}"
        val sub = small; fit(sub, line, room)
        val a = block(if (d.working) "At work" else "At home", head, room + 2f, 1, 1.15f); val b = block(line, sub, room + 2f, 1, 1.25f)
        val e = block(note, paint(25f), side, 2, 1.1f); val g = block(CalendarRules.short(today + left), small, side, 1, 1.25f)
        val ab = a.tall(1.15f) + b.tall(1.25f); val eg = e.tall(1.1f) + g.tall(1.25f); val tall = ceil(max(max(66f, 78f * min(f, 1.1f)), max(ab, eg)))
        still += { c ->
            icon(c, if (d.working) JOB else HOME, LEFT, y + (tall - 66f) / 2, 66f, if (d.working) WORK else accent)
            left(c, digits, numberX, y + tall / 2, number)
        }
        put(a, LEFT + 86f, y + (tall - ab) / 2); put(b, LEFT + 86f, y + (tall - ab) / 2 + a.tall(1.15f))
        put(e, sideX, y + (tall - eg) / 2); put(g, sideX, y + (tall - eg) / 2 + e.tall(1.1f))
        val bar = y + tall + 16f; val at = LEFT + WIDE * (d.index + 0.5f) / s.length
        still += { c ->
            p.shader = null; p.color = Showroom.TRACK; c.drawRoundRect(LEFT, bar, LEFT + WIDE, bar + 12f, 6f, 6f, p)
            p.color = WORK; c.drawRoundRect(LEFT, bar, LEFT + WIDE * s.on / s.length, bar + 12f, 6f, 6f, p)
            Showroom.spot(c, at, bar + 6f, 28f, 28f, accent, 0.95f)
            p.shader = null; p.color = Showroom.WHITE; c.drawCircle(at, bar + 6f, 13f, p)
        }
        return bar + 12f
    }
    /** Litt mindre skrift når teksten ellers ikke får plass. */
    private fun fit(t: TextPaint, s: String, room: Float) { val least = t.textSize * 0.7f; while (t.textSize > least && t.measureText(s) > room) t.textSize -= 0.5f }
}

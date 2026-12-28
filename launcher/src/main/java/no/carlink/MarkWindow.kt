package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import no.carlink.launcher.R
import kotlin.math.roundToInt

/**
 * «Something is wrong» (PLAN 2.13): åpnes med to raske trykk på Legg på. Steg 1: hvilken funksjon. Steg 2: hva som var galt. Tiden er alt
 * lagret når vinduet åpnes. Reglene, valgene og logglinjene står i MarkRules (core); her er bare det som vises.
 *
 * Alle mål er punkter på 1920 × 720 ganget med [k] – ikke dp/sp, så stor skrift i Settings ikke sprenger flisene.
 * Visningen bygges når den trengs og slippes når den lukkes. Bare én tidtaker, og den går bare mens vinduet er åpent.
 */
class MarkWindow(private val ctx: Context, private val wm: WindowManager, private val raisePointer: () -> Unit) {
    private companion object { const val FADE_IN = 160L; const val FADE_OUT = 130L }

    private val main = Handler(Looper.getMainLooper())
    private var root: FrameLayout? = null
    private var session: MarkSession? = null
    private var timeline: Timeline? = null
    private var confirm: View? = null
    private var usedAt = 0L
    private var steppedAt = -1_000_000L
    private var k = 1f
    /** Utseendet vinduet ble åpnet med. */
    private var look = CarLook.CLASSIC

    val isOpen get() = root != null
    /** Når trykket som åpnet vinduet kom fra bilen. */
    val openedBy get() = session?.facts?.at ?: 0L

    private val tick = object : Runnable {
        override fun run() {
            val left = MarkRules.IDLE_MS - (SystemClock.elapsedRealtime() - usedAt)
            if (left <= 0) { close(MarkSession.End.ITSELF); return }
            timeline?.show(left)
            main.postDelayed(this, minOf(1000L, left))
        }
    }

    /** Skjermen eller musa er i bruk: tiden begynner på nytt. Koster ett tall, så musa kan si fra ved hver bevegelse. */
    fun used() { usedAt = SystemClock.elapsedRealtime() }

    fun open(s: MarkSession) {
        close(MarkSession.End.CLOSE, now = true)
        MarkReader.read(ctx, s.facts.clock)   // det skjermen selv skrev, i bakgrunnen
        val pt = Point(); @Suppress("DEPRECATION") wm.defaultDisplay.getRealSize(pt)
        k = pt.x / 1920f
        val v = object : FrameLayout(ctx) {
            override fun dispatchTouchEvent(e: MotionEvent): Boolean {
                if (e.actionMasked == MotionEvent.ACTION_DOWN) restart() else used()
                super.dispatchTouchEvent(e)
                return true        // trykk mellom flisene gjør ingenting
            }
        }
        look = CarLook.of(ctx)
        if (look == CarLook.SHOWROOM) v.background = Showroom.roomFloor() else v.setBackgroundColor(0xED080A0E.toInt())
        session = s
        fill(v, s)
        v.alpha = 0f
        if (runCatching { wm.addView(v, params(ViewGroup.LayoutParams.MATCH_PARENT, 0)) }.isFailure) {
            session = null; timeline = null
            s.end(MarkSession.End.FAILED)?.let { log(it) }
            return
        }
        root = v
        v.animate().alpha(1f).setDuration(FADE_IN).start()
        restart()
        raisePointer()
    }

    private fun restart() { used(); main.removeCallbacks(tick); tick.run() }

    /** Meny som Tilbake: steg 2 → steg 1 → lukket. */
    fun back() {
        val s = session ?: return
        if (s.back()) { root?.let { fill(it, s) }; restart() } else close(MarkSession.End.BACK)
    }

    /** [now] = rygging, samtale og bil av: alt bort med en gang, også bekreftelsen. */
    fun close(why: MarkSession.End, now: Boolean = false) {
        if (now || why == MarkSession.End.DOOR) hideConfirm()
        val s = session
        s?.end(why)?.let { log(it) }
        remove(now)
        if (why == MarkSession.End.ITSELF && s != null) showConfirm(s)
    }

    private fun choose(o: MarkOption) {
        val s = session ?: return
        // To raske trykk på en flis i steg 1 skal ikke også velge det som dukker opp på samme sted
        if (SystemClock.elapsedRealtime() - steppedAt < 300) return
        val line = s.choose(o, SystemClock.elapsedRealtime()) ?: return
        log(line)
        remove(false)
        showConfirm(s)
    }

    private fun log(line: String) { AppLog.i("mark", line); saveLog() }

    /** Til fil med en gang, så merket er trygt om strømmen går. Aldri på skjermtråden. */
    fun saveLog() { Thread({ AppLog.saveNow() }, "carlink-mark").start() }

    private fun remove(now: Boolean) {
        main.removeCallbacks(tick)
        val v = root
        root = null; session = null; timeline = null
        if (v != null) fadeAway(v, now)
    }

    /** [v] er laget sin egen referanse: ingenting i vinduet leser feltene over mens det toner ut (blinket i 3.10.0). */
    private fun fadeAway(v: View, now: Boolean) {
        fun gone() { if (v.isAttachedToWindow) runCatching { wm.removeViewImmediate(v) } }
        v.animate().cancel()
        if (now) { gone(); return }
        // Mens det toner ut skal trykk gå til appen under
        (v.layoutParams as? WindowManager.LayoutParams)?.let { p ->
            p.flags = p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            runCatching { wm.updateViewLayout(v, p) }
        }
        v.animate().alpha(0f).setDuration(FADE_OUT).withEndAction { gone() }.start()
        main.postDelayed({ gone() }, FADE_OUT + 600)
    }

    private fun params(size: Int, extra: Int) = WindowManager.LayoutParams(size, size, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or extra, PixelFormat.TRANSLUCENT)

    // ---- Innholdet
    private fun Int.px() = (this * k).roundToInt()

    private fun FrameLayout.put(v: View, x: Int, y: Int, w: Int, h: Int) =
        addView(v, FrameLayout.LayoutParams(w.px(), h.px()).apply { leftMargin = x.px(); topMargin = y.px() })

    private fun fill(root: FrameLayout, s: MarkSession) {
        root.removeAllViews()
        val f = s.function
        if (look == CarLook.SHOWROOM) {
            root.addView(ShowroomMark(ctx, k, s, { drawable(it) }, { fn -> s.pick(fn); steppedAt = SystemClock.elapsedRealtime(); fill(root, s); restart() },
                { choose(it) }, { back() }, { close(MarkSession.End.CLOSE) }), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            timeline = Timeline(ctx, f?.let { ShowroomMark.color(it) } ?: Ambient.theme.value.accent, k, fading = true).also { root.put(it, 36, 154, 1848, 6) }
            return
        }
        root.put(header(s, f), 36, 12, 1600, 132)
        root.put(button("Close") { close(MarkSession.End.CLOSE) }, 1664, 12, 220, 132)
        timeline = Timeline(ctx, f?.color ?: WHITE, k).also { root.put(it, 36, 154, 1848, 6) }
        if (f == null) MarkRules.functions.forEachIndexed { i, fn ->
            root.put(tile(fn.name, disc(fn, 128, 80), 128, 20) { s.pick(fn); steppedAt = SystemClock.elapsedRealtime(); fill(root, s); restart() }, 36 + i % 4 * 467, if (i < 4) 172 else 444, 447, 252)
        } else {
            val speed = f.options.size > 5
            val xs = intArrayOf(36, 410, 783, 1157, 1530)
            f.options.forEachIndexed { i, o ->
                val number = o.icon == null
                val v = when {
                    number -> signTile(o, s.facts.limit) { choose(o) }
                    speed -> tile(o.text, icon(o.icon!!), 84, 20) { choose(o) }
                    else -> tile(o.text, icon(o.icon!!), 120, 34) { choose(o) }
                }
                root.put(v, xs[i % 5], if (i < 5) 172 else 444, 354, if (speed) 252 else 468)
            }
        }
    }

    private fun header(s: MarkSession, f: MarkFunction?) = LinearLayout(ctx).apply {
        gravity = Gravity.CENTER_VERTICAL
        fun next(v: View, w: Int, h: Int) = addView(v, LinearLayout.LayoutParams(if (w > 0) w.px() else w, if (h > 0) h.px() else h).apply { if (childCount > 0) leftMargin = 28.px() })
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        if (f != null) { next(button("Back") { back() }, 220, 132); next(disc(f, 100, 64), 100, 100) }
        next(text(f?.title ?: "What is wrong?", 48, f?.color ?: WHITE), wrap, wrap)
        next(icon(MarkIcon.CHECK, GREEN), 36, 36)
        addView(text("${s.facts.time} saved", 32, GREEN), LinearLayout.LayoutParams(wrap, wrap).apply { leftMargin = 12.px() })
    }

    private fun text(t: String, size: Int, color: Int = WHITE, bold: Boolean = true) = ctx.label(t, 10f, color, bold).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * k)
        gravity = Gravity.CENTER; maxLines = 1
    }

    private fun shape(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = radius * k }

    /** Flate som lyser opp mens den trykkes. */
    private fun surface(color: Int) = GradientDrawable().apply {
        this.color = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf()), intArrayOf(0x57FFFFFF, color))
        cornerRadius = 28 * k
    }

    private fun button(t: String, onClick: () -> Unit): TextView = text(t, 36).apply { background = surface(0x24FFFFFF); setOnClickListener { onClick() } }

    private fun tile(name: String, picture: View, size: Int, gap: Int, onClick: () -> Unit) = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        background = surface(0x1FFFFFFF); contentDescription = name
        addView(picture, LinearLayout.LayoutParams(size.px(), size.px()))
        addView(text(name, 44), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = gap.px() })
        setOnClickListener { onClick() }
    }

    private fun signTile(o: MarkOption, now: Int?, onClick: () -> Unit) = FrameLayout(ctx).apply {
        background = surface(0x1FFFFFFF); contentDescription = o.text
        addView(LimitSign(ctx, o.text, k), FrameLayout.LayoutParams(164.px(), 164.px(), Gravity.CENTER))
        if (o.text == now?.toString()) addView(text("shown now", 26, 0xFFFFD27A.toInt()).apply { includeFontPadding = false },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = 6.px() })
        setOnClickListener { onClick() }
    }

    private fun icon(i: MarkIcon, tint: Int? = null) = ImageView(ctx).apply { setImageResource(drawable(i)); tint?.let { setColorFilter(it) } }

    /** Rund skive med hvitt ikon. Fartsskiltet er sin egen skive. */
    private fun disc(f: MarkFunction, size: Int, inner: Int): View = icon(f.icon).apply {
        if (f.icon == MarkIcon.SPEED) return@apply
        background = shape(f.disc, size)
        val p = ((size - inner) / 2).px(); setPadding(p, p, p, p)
    }

    // ---- «Saved 14:32:07», midt på skjermen i 1,5 s. Tar ikke imot trykk og regnes ikke som en knapp av musa.
    private fun showConfirm(s: MarkSession) {
        hideConfirm()
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        val v = LinearLayout(ctx).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = shape(0xF0050508.toInt(), 44)
            contentDescription = JoyMouseService.PASSIVE
            setPadding(36.px(), 30.px(), 54.px(), 30.px())
            addView(icon(MarkIcon.CHECK).apply { background = shape(0xFF28AA50.toInt(), 112); val p = 20.px(); setPadding(p, p, p, p) }, LinearLayout.LayoutParams(112.px(), 112.px()))
            addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                addView(text("Saved ${s.facts.time}", 52), LinearLayout.LayoutParams(wrap, wrap))
                addView(text(s.summary(), 38, bold = false), LinearLayout.LayoutParams(wrap, wrap))
            }, LinearLayout.LayoutParams(wrap, wrap).apply { leftMargin = 32.px() })
        }
        v.alpha = 0f
        // Målt her: et vindu med WRAP_CONTENT prøver Android først i dialogbredde (320 dp), og da brøt teksten og klokkeslettet falt bort
        v.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val p = params(wrap, WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE).apply { gravity = Gravity.CENTER; width = v.measuredWidth; height = v.measuredHeight }
        if (runCatching { wm.addView(v, p) }.isFailure) return
        confirm = v
        v.animate().alpha(1f).setDuration(FADE_IN).start()
        main.postDelayed(confirmDone, MarkRules.CONFIRM_MS)
        raisePointer()
    }

    private val confirmDone = Runnable { val v = confirm; confirm = null; if (v != null) fadeAway(v, false) }
    private fun hideConfirm() { main.removeCallbacks(confirmDone); val v = confirm; confirm = null; if (v != null) fadeAway(v, true) }

    private fun drawable(i: MarkIcon) = when (i) {
        MarkIcon.SPEED -> R.drawable.ic_mark_speed; MarkIcon.MUSIC -> R.drawable.ic_music; MarkIcon.MOUSE -> R.drawable.ic_joystick
        MarkIcon.LINK -> R.drawable.ic_wifi; MarkIcon.PHONE -> R.drawable.ic_phone; MarkIcon.NAV -> R.drawable.ic_nav
        MarkIcon.SCREEN -> R.drawable.ic_screen; MarkIcon.SMS -> R.drawable.ic_sms; MarkIcon.PLAY -> R.drawable.ic_play
        MarkIcon.PAUSE -> R.drawable.ic_pause; MarkIcon.NEXT -> R.drawable.ic_next; MarkIcon.HOME -> R.drawable.ic_home
        MarkIcon.OTHER, MarkIcon.DOTS -> R.drawable.ic_mark_dots; MarkIcon.COVER -> R.drawable.ic_mark_cover; MarkIcon.NONE -> R.drawable.ic_mark_none
        MarkIcon.CLOCK -> R.drawable.ic_mark_clock; MarkIcon.MISS -> R.drawable.ic_mark_miss; MarkIcon.DROP -> R.drawable.ic_mark_drop
        MarkIcon.GLOBE -> R.drawable.ic_mark_globe; MarkIcon.WINDOW -> R.drawable.ic_mark_window; MarkIcon.SOUND -> R.drawable.ic_mark_sound
        MarkIcon.TURN -> R.drawable.ic_mark_turn; MarkIcon.NO_TURN -> R.drawable.ic_mark_no_turn; MarkIcon.PIN -> R.drawable.ic_mark_pin
        MarkIcon.STUCK -> R.drawable.ic_mark_stuck; MarkIcon.MOON -> R.drawable.ic_mark_moon; MarkIcon.SUN -> R.drawable.ic_mark_sun
        MarkIcon.JUMP -> R.drawable.ic_mark_jump; MarkIcon.DOOR -> R.drawable.ic_mark_door; MarkIcon.CAMERA -> R.drawable.ic_mark_camera
        MarkIcon.CHECK -> R.drawable.ic_mark_check
    }

    /** Hvor lenge vinduet står: tegnes på nytt én gang i sekundet, ingen løpende animasjon. */
    @SuppressLint("ViewConstructor")
    private class Timeline(ctx: Context, private val front: Int, private val k: Float, private val fading: Boolean = false) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var share = 1f
        fun show(leftMs: Long) { val s = (leftMs + 999) / 1000 * 1000f / MarkRules.IDLE_MS; if (s != share) { share = s; invalidate() } }
        override fun onDraw(c: Canvas) {
            val r = 3 * k
            if (fading) { Showroom.timeline(c, width * share.coerceIn(0f, 1f), width.toFloat(), height.toFloat(), front); return }
            p.color = 0x2EFFFFFF; c.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, p)
            p.color = front; c.drawRoundRect(0f, 0f, width * share.coerceIn(0f, 1f), height.toFloat(), r, r, p)
        }
    }

    /** Fartsgrensen som skilt, samme farger og smale skrift som SpeedSignView. */
    @SuppressLint("ViewConstructor")
    internal class LimitSign(ctx: Context, private val number: String, private val k: Float) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val num = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD); color = 0xFF1A1A1A.toInt()
            textSize = (if (number.length >= 3) 62 else 79) * k
        }
        override fun onDraw(c: Canvas) {
            val r = width / 2f; val edge = 20 * k
            p.style = Paint.Style.FILL; p.color = WHITE; c.drawCircle(r, r, r - 1, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = edge; p.color = 0xFFE53935.toInt(); c.drawCircle(r, r, r - edge / 2, p)
            c.drawText(number, r, r - (num.descent() + num.ascent()) / 2, num)
        }
    }
}

private const val WHITE = -1
private const val GREEN = 0xFF5ADC8C.toInt()

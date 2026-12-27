package no.carlink

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout

/**
 * Feltet på musikksiden der ekte Google Maps vises. Maps tegner rett på flaten her fra en egen skjerm ([MapHelper]); trykk i feltet sendes dit.
 * Når hjelperen skal gå og slutte, bestemmes av [MapLife]. [out] kalles når Maps er forlatt med Tilbake, [broken] når kartet ikke kan vises.
 */
@SuppressLint("ViewConstructor")
class MapFieldView(private val act: Activity, private val radius: Float, private val out: () -> Unit, private val broken: () -> Unit) : FrameLayout(act) {
    private val main = Handler(Looper.getMainLooper())
    private val life = MapLife()
    private val surface = SurfaceView(act)
    /** Dekker den tomme flaten til Maps har tegnet noe. */
    private val veil = act.label("Opening Google Maps …", 20f, C.SUB).apply { gravity = Gravity.CENTER; setBackgroundColor(0xFF24313D.toInt()) }
    private var visible = false
    private var wanted = false
    private var shows = false           // Maps står i feltet
    private var away = false            // vanlig Maps er åpnet i hele skjermen
    private var openedAt = 0L
    private var picture = false
    private var moves = 0

    val running get() = life.running
    private fun now() = SystemClock.elapsedRealtime()

    init {
        surface.holder.setFormat(PixelFormat.RGBX_8888)
        surface.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(h: SurfaceHolder) {}
            override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, hgt: Int) { if (life.running) sendSurface() }
            override fun surfaceDestroyed(h: SurfaceHolder) { MapLink.send(this@MapFieldView, "nosurface") }
        })
        surface.setOnTouchListener { _, e -> touch(e) }
        surface.setOnGenericMotionListener { _, e ->
            if (e.actionMasked != MotionEvent.ACTION_SCROLL || !life.running) false else { val copy = MotionEvent.obtain(e); MapLink.send(this, "touch") { putParcelable("event", copy) }; true }
        }
        addView(surface, LayoutParams(-1, -1)); addView(veil, LayoutParams(-1, -1)); addView(Corners(act, radius), LayoutParams(-1, -1))
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun touch(e: MotionEvent): Boolean {
        if (!life.running) return false
        when (e.actionMasked) {
            // Bevegelsene sendes videre med en gang, ikke samlet til CarLinks neste bilde: Maps samler dem selv til sitt eget
            MotionEvent.ACTION_DOWN -> { moves = 0; if (e.isFromSource(InputDevice.SOURCE_CLASS_POINTER)) surface.requestUnbufferedDispatch(e) }
            MotionEvent.ACTION_MOVE -> moves++
            MotionEvent.ACTION_UP -> if (moves > 0) AppLog.i("map", "drag sent: $moves moves in ${e.eventTime - e.downTime} ms")
        }
        val copy = MotionEvent.obtain(e)
        MapLink.send(this, "touch") { putParcelable("event", copy) }
        return true
    }

    private fun sendSurface() {
        val s = surface.holder.surface
        if (!s.isValid || surface.width <= 0) return
        val at = IntArray(2); surface.getLocationOnScreen(at)
        MapLink.place = android.graphics.Rect(at[0], at[1], at[0] + surface.width, at[1] + surface.height)
        val size = android.graphics.Point()
        @Suppress("DEPRECATION") act.windowManager.defaultDisplay.getRealSize(size)
        MapLink.send(this, "surface") {
            putParcelable("surface", s); putInt("w", surface.width); putInt("h", surface.height); putInt("dpi", resources.configuration.densityDpi)
            putInt("screenW", size.x); putInt("screenH", size.y); putBinder("window", surface.windowToken)
        }
    }

    // ---- livet
    /** Skal siden ha kart nå? [again]: et trykk på Map prøver på nytt etter en feil. */
    fun wanted(on: Boolean, again: Boolean = false) {
        wanted = on
        if (again) life.retry()
        if (on && !away) run(if (supported(act)) life.page(true, now()) else { life.failed(now()); MapLife.Do.NOTHING }) else run(life.page(false, now()))
        if (on && life.failed) broken()
    }

    /** CarLink vises, eller er dekket av kameraet, en annen app eller skjermspareren. */
    fun visible(on: Boolean) {
        if (visible == on) return
        visible = on
        main.removeCallbacks(tooLong)
        val d = life.visible(on, now())
        if (on && away) { away = false; if (wanted) wanted(true) } else run(d)
        if (!on && life.running) main.postDelayed(tooLong, MapLife.HIDDEN_MS)
        update()
    }
    private val tooLong: Runnable = object : Runnable {
        override fun run() { run(life.tooLong(Reversing.known, now())); if (life.running && !visible) main.postDelayed(this, 10_000) }
    }

    fun carOff() { if (life.running) AppLog.i("map", "car off – the map and the helper are closed"); run(life.carOff(now())) }
    fun carOn() = run(life.carOn(now()))

    /** Vanlig Maps åpnes over CarLink. Kommer den likevel ikke, vises kartet i feltet igjen. */
    fun outside() {
        if (!wanted || away) return
        away = true
        AppLog.i("map", "normal Google Maps is opened – the field lets go")
        run(life.page(false, now()))
        main.postDelayed({ if (away && visible) { away = false; if (wanted) wanted(true) } }, 4000)
    }

    /** CarLinks eget tekstfelt trenger tastaturet (navn på en spilleliste). */
    fun keyboardForCarLink(on: Boolean) { own = on; keys(); if (life.running) MapLink.send(this, if (on) "own" else "disown") }

    /** Tilbake er sendt til Maps: se etter med en gang om Maps ble forlatt. */
    fun backSent() { for (ms in longArrayOf(250, 700)) main.postDelayed({ if (life.running) MapLink.send(this, "look") }, ms) }
    fun carlinkFocus(on: Boolean) { if (life.running) MapLink.send(this, if (on) "focus" else "nofocus") }

    private fun run(d: MapLife.Do) {
        when (d) {
            MapLife.Do.NOTHING -> Unit
            MapLife.Do.OPEN -> {
                openedAt = now(); picture = false; shows = false; veil.visibility = VISIBLE
                AppLog.i("map", "field opened (${width}x$height) · ${Perf.memSummary()}")
                MapLink.start(act, this)
                sendSurface()          // finnes flaten ikke ennå, sendes den når den er laget
                main.removeCallbacks(startCheck); main.postDelayed(startCheck, MapLife.START_MS + 100)
            }
            MapLife.Do.CLOSE -> { AppLog.i("map", "field closed after ${(now() - openedAt) / 1000} s"); MapLink.send(this, "close"); gone() }
        }
        update()
    }
    private val startCheck = Runnable { if (life.giveUp(shows, now())) { AppLog.w("map", "Maps did not come up – showing the music only"); MapLink.send(this, "close"); fail() } }

    private var component: String? = null
    private fun launch() {
        val c = component ?: return
        val l = MapLink.linkForField; MapLink.linkForField = null
        MapLink.send(this, "launch") { putString("component", c); l?.let { putString("link", it) } }
        lastLink = l
    }
    private var lastLink: String? = null
    /** Et sted fra telefonen venter ([MapLink.linkForField]). Er feltet ikke i gang ennå, tas det med når Maps startes der. */
    fun openLink() { if (life.running && component != null) launch() }
    private fun refused() { val l = lastLink ?: return; lastLink = null; AppLog.w("map", "Maps in the field did not take the place from the phone – normal Google Maps instead"); Launch.normal(act, l) }

    private fun gone() { display = null; keys(); component = null; lastLink = null; shows = false; main.removeCallbacks(startCheck); main.removeCallbacks(tooLong); main.removeCallbacks(look); veil.visibility = VISIBLE }
    private fun fail() { if (!shows && MapLink.linkForField == null) MapLink.linkForField = lastLink; life.failed(now()); MapLink.failedAt = now(); gone(); update(); broken() }
    private fun update() { if (MapLink.owner === this) { MapLink.inField = life.running && visible && !away; keys() } }

    /** Skjermen Maps står på, null når den er borte. */
    private var display: Int? = null
    private var own = false
    private fun keys() { if (MapLink.owner === this) MapLink.keys(display, own) }

    /** En nyere side har tatt over kartet. */
    fun replaced() { life.ended(); gone() }

    fun helperGone() {
        if (MapLink.owner !== this || !life.running) return
        AppLog.w("map", "the helper stopped by itself – showing the music only"); fail()
    }

    fun helperSaid(what: String, text: String = "") {
        if (!life.running) return
        when (what) {
            "display-created" -> {
                display = text.split(' ').getOrNull(1)?.toIntOrNull(); keys()
                val c = act.packageManager.getLaunchIntentForPackage(target)?.component
                if (c == null) { AppLog.w("map", "Google Maps is not installed"); MapLink.send(this, "close"); fail() }
                else { component = c.flattenToShortString(); launch(); if (!picture) { main.removeCallbacks(look); main.postDelayed(look, 200) } }
            }
            "resized" -> { main.postDelayed(refreshFocus, 700); main.postDelayed(refreshFocus, 2500) }
            "field-shows" -> { shows = true; main.postDelayed(refreshFocus, 300) }
            "link-refused" -> refused()
            "left" -> if (visible && !away) { AppLog.i("map", "Maps was left with Back"); out() }
        }
    }

    /**
     * Android 9 regner bare ut fokus på nytt når et vindu på hovedskjermen endrer seg (WindowManagerService.relayoutWindow). En app som tegner vinduet sitt
     * på nytt i feltet, blir ellers stående uten fokus, og første tastetrykk gir «isn't responding». Å slå «kan ikke få fokus» på og av i CarLinks eget
     * vindu utløser regningen. Vinduet får ikke fokus selv.
     */
    private val refreshFocus = Runnable {
        if (!life.running || !visible) return@Runnable
        act.window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        main.postDelayed({ act.window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) }, 100)
    }

    /** Når det første bildet er der, tas sløret bort. */
    private val look: Runnable = object : Runnable {
        private val bmp = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888)
        override fun run() {
            if (picture || !life.running) return
            val again = this
            if (now() - openedAt > 60_000 || !surface.holder.surface.isValid) { if (now() - openedAt <= 60_000) main.postDelayed(again, 250) else veil.visibility = GONE; return }
            runCatching {
                PixelCopy.request(surface, bmp, { r ->
                    val px = IntArray(64 * 36); if (r == PixelCopy.SUCCESS) bmp.getPixels(px, 0, 64, 0, 0, 64, 36)
                    if (picture || !life.running) return@request
                    if (r == PixelCopy.SUCCESS && px.toSet().size > 8) {
                        MapLink.failedAt = null
                        picture = true; veil.visibility = GONE
                        AppLog.i("map", "first picture ${now() - openedAt} ms after the field was opened")
                    } else main.postDelayed(again, 250)
                }, main)
            }.onFailure { main.postDelayed(again, 250) }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        end()
    }

    /**
     * Siden lukkes. Kalles alltid av den som lukker: lukkes siden før den er festet til vinduet, kommer onDetachedFromWindow aldri, og et felt som var glemt, åpnet
     * vanlig Maps 12 s senere (27. desember 18:22:49). Trygt å kalle flere ganger.
     */
    fun end() {
        wanted = false
        run(life.page(false, now()))
        main.removeCallbacksAndMessages(null)
        act.window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        if (MapLink.owner === this) { MapLink.inField = false; display = null; keys(); MapLink.release(this) }
    }

    /** Hjørner i sidens farge over kartet: billigere enn å klippe selve bildet for hver tegning. */
    private class Corners(ctx: Context, private val radius: Float) : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MusicPage.BACK }
        private val path = Path()
        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
            path.reset(); path.fillType = Path.FillType.INVERSE_WINDING
            path.addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), radius, radius, Path.Direction.CW)
        }
        override fun onDraw(c: Canvas) = c.drawPath(path, paint)
    }

    companion object {
        /** Appen i feltet. Bare simuleringen bytter den (emulatorens Maps er for gammel til alt). */
        var target = Launch.MAPS
        /** Uten denne egenskapen legger Android 9 Maps på hovedskjermen i stedet, over CarLink. Da prøves det ikke. */
        fun supported(ctx: Context) = ctx.packageManager.hasSystemFeature("android.software.activities_on_secondary_displays") && Launch.installed(ctx, target)
    }
}

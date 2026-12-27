package no.carlink

import android.app.Activity
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import java.io.File

/**
 * Oppstartsbildet (eier, 13.–14. desember): et eget bilde fra telefonen («carlink-oppstart.jpg», delt som dørbildene, ligger bare
 * på skjermen). Det legges klart over CarLinks hjemmeskjerm allerede når bilen slås av (eller når CarLink startes mens bilen står),
 * så hjemmeskjermen aldri rekker å vises først. Tiden (Settings → Car screen → Start-up picture) teller først når skjermen er på,
 * baklyset lyser, CarLink er fremme og bildet er tegnet på den tente skjermen. Så toner det bort. Alt annet starter som vanlig
 * bak bildet. Et trykk tar det bort med en gang; under rygging bort med en gang (ryggekameraet går foran).
 * Ikke når CarLink bare startes på nytt mens du kjører (oppdatering o.l.).
 */
object StartPicture {
    private const val SHOW_MS_DEFAULT = 5000L
    /** Valgene i Settings → Car screen → «Start-up picture» (0 = av). */
    val choices = intArrayOf(0, 3, 5, 8)
    fun seconds(ctx: Context) = ctx.prefs().getInt("startPicSecs", (SHOW_MS_DEFAULT / 1000).toInt())
    private const val FADE_MS = 500L
    /** Er bilen på og skjermen lys så lenge uten at alt ble «klart» (f.eks. lyset kan ikke leses): tell ned likevel. */
    private const val READY_FALLBACK_MS = 12_000L
    /** Senest så lenge etter at bilen er på før det telles ned uansett. */
    private const val CAR_ON_FALLBACK_MS = 4_000L
    private val main = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var host: ViewGroup? = null
    private var wm: WindowManager? = null
    private var armedAt = 0L
    private var litSince = 0L
    private var counting = false

    /** CarLink hadde ikke levd det siste minuttet da prosessen startet, eller skjermen startet nettopp fra null. Settes i [CarLinkApp]. */
    @Volatile var freshStart = false
        private set

    fun noteProcessStart(ctx: Context) {
        val alive = ctx.prefs().getLong("resumeAliveAt", 0)
        freshStart = alive == 0L || System.currentTimeMillis() - alive > 60_000 || SystemClock.elapsedRealtime() < 180_000
    }

    private fun carIsOff(ctx: Context) = ctx.prefs().getBoolean("carIsOff", false)
    private fun displayOn(ctx: Context) = (ctx.getSystemService(Context.DISPLAY_SERVICE) as android.hardware.display.DisplayManager)
        .getDisplay(android.view.Display.DEFAULT_DISPLAY)?.state == android.view.Display.STATE_ON
    private val backlight = File("/sys/class/leds/lcd-backlight/brightness")
    /** Lyser baklyset? (Kan det ikke leses, regnes det som på.) */
    private fun lit(): Boolean = runCatching { backlight.readText().trim().toInt() > 0 }.getOrDefault(true)

    /** Hjemmeskjermen lages: legg bildet klart før første tegning når bilen er av, nettopp startet, eller skjermen er mørk. */
    fun atActivityStart(ctx: Context, host: ViewGroup) {
        // Hjemmeskjermen bygges på nytt mens bildet står (19. desember 11:55:51: hjemmeskjermen ble laget to ganger, og den nye
        // viste seg et halvt sekund uten bildet): flytt bildet over hit nå, før noe er tegnet
        view?.let { v -> freshStart = false; if (this.host != null) reattach(v); return }
        val why = when { freshStart -> "screen started"; carIsOff(ctx) -> "car is off"; !displayOn(ctx) -> "screen dark"; else -> return }
        freshStart = false
        arm(ctx, host, null, why)
    }

    /** Bilen slås av (skjermspareren kom): legg bildet klart bak skjermspareren til neste start. */
    fun atCarOff() {
        val a = ReceiverActivity.shown?.get() ?: return
        main.post { if (!a.isFinishing) arm(a, a.window.decorView as ViewGroup, null, "car switched off – ready for the next start") }
    }

    /** Bilen slått på: ligger bildet klart, er alt i orden; ellers legges det på nå (over alt). */
    fun atCarOn(ctx: Context, wm: WindowManager?) {
        if (view != null) return
        val host = ReceiverActivity.shown?.get()?.takeIf { !it.isFinishing }?.window?.decorView as? ViewGroup
        arm(ctx, host, wm, "car switched on")
    }

    /** Musetjenesten startet i en ny prosess (og hjemmeskjermen fantes ikke): som en bilstart. */
    fun atServiceStart(ctx: Context, wm: WindowManager?) {
        if (!freshStart) return
        freshStart = false
        atCarOn(ctx, wm)
    }

    private fun arm(ctx: Context, host: ViewGroup?, wm: WindowManager?, why: String) {
        if (view != null || (host == null && wm == null)) return
        if (seconds(ctx) <= 0) return
        if (Reversing.known) { AppLog.i("app", "start picture skipped: reversing"); return }
        val path = CarViews.path(ctx, CarViews.STARTUP) ?: return
        val b = runCatching { BitmapFactory.decodeFile(path) }.getOrNull() ?: return
        val v = ImageView(ctx).apply {
            setImageBitmap(b); scaleType = ImageView.ScaleType.CENTER_CROP; setBackgroundColor(Color.BLACK)
            if (CornerDrawable.on(ctx)) foreground = CornerDrawable()          // samme form som hjemmeskjermen den toner bort fra
            setOnClickListener { hide(now = true) }
        }
        val added = if (host != null) runCatching { host.addView(v, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) }.isSuccess
        else runCatching {
            wm!!.addView(v, WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_FULLSCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.OPAQUE))
        }.isSuccess
        if (!added) return
        view = v; this.host = host; this.wm = if (host != null) null else wm
        armedAt = SystemClock.elapsedRealtime(); litSince = 0L; counting = false
        AppLog.i("app", "start picture ready ($why)")
        watch(ctx.applicationContext)
    }

    /** Bilen er på (sett av [watch]); brukes til nødløsningen om skjermen aldri melder seg klar. */
    private var carOnSince = 0L
    private var waitLogs = 0

    /**
     * Venter til skjermen er tent og CarLink fremme; sjekker sjelden mens bilen står av.
     * 14. desember 19:07 og 19:10 (2.0.2): bildet ble lagt klart, men nedtellingen startet aldri. Tellingen ventet på et bilde
     * tegnet av selve bildet (postOnAnimation), og det kommer aldri om hjemmeskjermen er laget på nytt og bildet hang igjen
     * på den gamle. Nå: bildet flyttes til hjemmeskjermen som vises, tellingen går på klokka, og senest 4 s etter at bilen
     * er på telles det ned uansett.
     */
    private fun watch(ctx: Context) {
        carOnSince = 0L; waitLogs = 0
        val check = object : Runnable {
            override fun run() {
                val v = view ?: return
                if (counting) return
                if (Reversing.known) { hide(now = true); return }
                if (seconds(ctx) <= 0) { hide(now = true); return }
                val now = SystemClock.elapsedRealtime()
                // Står CarLink fremme på en tent skjerm, er bilen på selv om merket «bilen er av» ikke er tatt bort (skjermspareren står når bilen er av)
                val off = carIsOff(ctx) && !(displayOn(ctx) && lit() && ReceiverActivity.shown?.get()?.hasWindowFocus() == true)
                if (off) { carOnSince = 0L; litSince = 0L; main.postDelayed(this, 1000); return }
                if (carOnSince == 0L) carOnSince = now
                reattach(v)
                val disp = displayOn(ctx); val l = lit()
                val screenUp = disp && l
                if (screenUp && litSince == 0L) litSince = now
                val a = ReceiverActivity.shown?.get()
                val front = host == null || a?.hasWindowFocus() == true
                val ready = screenUp && front && v.isShown && now - litSince >= 300
                val forced = !ready && (now - carOnSince >= CAR_ON_FALLBACK_MS || litSince > 0 && now - litSince >= READY_FALLBACK_MS)
                if (!ready && !forced && waitLogs < 4 && (now - carOnSince) / 1000 >= waitLogs) {
                    waitLogs++
                    AppLog.i("app", "start picture waiting: display ${if (disp) "on" else "off"}, light ${if (l) "on" else "off"}, CarLink in front $front, picture on screen ${v.isShown}")
                }
                if (ready || forced) {
                    counting = true
                    // Telle først når skjermen faktisk har tegnet et nytt bilde (to bilder fram i tid)
                    android.view.Choreographer.getInstance().postFrameCallback {
                        android.view.Choreographer.getInstance().postFrameCallback {
                            val ms = seconds(ctx) * 1000L
                            AppLog.i("app", "start picture: on a lit screen ${(SystemClock.elapsedRealtime() - armedAt) / 100 / 10.0} s after it was put ready – " +
                                "showing it ${ms / 1000} s${if (forced) " (did not hear that the screen was ready – counting anyway)" else ""}")
                            main.postDelayed({ hide(now = false) }, ms.coerceAtLeast(1000))
                        }
                    }
                    // Kommer ingen bilder (skjermen tegner ikke), bort uansett etter tiden + litt
                    main.postDelayed({ if (view === v) { AppLog.i("app", "start picture: screen drew nothing – taking it away"); hide(now = true) } },
                        seconds(ctx) * 1000L + 3000)
                } else main.postDelayed(this, 150)
            }
        }
        main.post(check)
    }

    /** Er hjemmeskjermen laget på nytt, ligger bildet på den gamle: flytt det til den som vises. */
    private fun reattach(v: View) {
        val h = host ?: return
        val a = ReceiverActivity.shown?.get()?.takeIf { !it.isFinishing } ?: return
        val now = a.window.decorView as ViewGroup
        if (now === h && v.isAttachedToWindow) return
        runCatching { (v.parent as? ViewGroup)?.removeView(v) }
        if (runCatching { now.addView(v, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) }.isSuccess) {
            host = now; AppLog.i("app", "start picture moved to the home screen that is showing")
        }
    }

    private fun hide(now: Boolean) {
        val v = view ?: return
        view = null; counting = false
        val wm = this.wm; val host = this.host
        this.wm = null; this.host = null
        // Ikke recycle(): vinduet kan tegne én gang til etter at det er fjernet (krasj 13. desember 17:47:18). Minnet ryddes av seg selv.
        val done = { runCatching { if (host != null) host.removeView(v) else wm?.removeViewImmediate(v) }; Unit }
        if (now) done() else v.animate().alpha(0f).setDuration(FADE_MS).withEndAction { done() }.start()
    }
}

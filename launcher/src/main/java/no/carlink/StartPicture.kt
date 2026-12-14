package no.carlink

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import android.widget.ImageView

/**
 * Oppstartsbildet (eier, 13. desember): et eget bilde fra telefonen («carlink-oppstart.jpg», delt som dørbildene, ligger bare
 * på skjermen) vises over hele skjermen når bilen slås på (5 s etter at skjermen lyser), og toner så bort. Alt annet starter som vanlig bak bildet,
 * så oppstarten blir ikke tregere. Et trykk tar det bort med en gang. Aldri mens bilen rygger (ryggekameraet går foran),
 * og ikke når CarLink bare startes på nytt mens du kjører (oppdatering o.l.).
 */
object StartPicture {
    /** Så lenge bildet står etter at skjermen faktisk lyser og CarLink er klar (eier, 13. desember: 2 s var for kort; 5 s fra 13. desember kveld). */
    private const val SHOW_MS_DEFAULT = 5000L
    /** Valgene i Settings → Car screen → «Start picture» (0 = av). */
    val choices = intArrayOf(0, 3, 5, 8)
    fun seconds(ctx: Context) = ctx.prefs().getInt("startPicSecs", (SHOW_MS_DEFAULT / 1000).toInt())
    private const val FADE_MS = 500L
    /** Lengst bildet kan stå i alt, om skjermen aldri melder at den er klar. */
    /** Lengst skjermen får bruke på å bli klar før tiden begynner å telle uansett. */
    private const val WAIT_MAX_MS = 9_000L
    private val main = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var bmp: Bitmap? = null
    private var shownIn: WindowManager? = null
    private var shownHost: android.view.ViewGroup? = null
    private var shownAt = 0L

    /** CarLink hadde ikke levd det siste minuttet da prosessen startet (skjermen ble nettopp slått på). Settes i [CarLinkApp]. */
    @Volatile var freshStart = false
        private set

    fun noteProcessStart(ctx: Context) {
        val alive = ctx.prefs().getLong("resumeAliveAt", 0)
        // Skjermen har nettopp startet fra null (17:07-loggen 13. desember: den gamle prosessen levde helt til slutt): også en bilstart
        freshStart = alive == 0L || System.currentTimeMillis() - alive > 60_000 || SystemClock.elapsedRealtime() < 180_000
    }

    /**
     * CarLinks hjemmeskjerm lages i en ny prosess etter at CarLink har vært borte (bilen slått på): bildet legges rett over
     * hjemmeskjermen før den tegnes første gang, så den ikke vises først (18:45-loggen 13. desember: bildet kom 4 s for sent).
     */
    fun atActivityStart(ctx: Context, host: android.view.ViewGroup) {
        if (!freshStart) return
        freshStart = false
        show(ctx, null, "screen started", host)
    }

    /** Skjermen startet (ny prosess etter at CarLink har vært borte): vis bildet én gang. */
    fun atServiceStart(ctx: Context, wm: WindowManager?) {
        if (!freshStart) return
        freshStart = false
        show(ctx, wm, "screen started")
    }

    /** [force] = en ekte bilstart (kommer bare én gang per av og på): da gjelder ikke minuttet siden sist. */
    fun show(ctx: Context, wm: WindowManager?, why: String, host: android.view.ViewGroup? = null, force: Boolean = false) {
        if ((wm == null && host == null) || view != null) return
        val now = SystemClock.elapsedRealtime()
        if (!force && shownAt > 0 && now - shownAt < 60_000) return
        // Skjermen er av (CarLink startet på nytt mens bilen står): ikke vis det i mørket – bilstarten viser det senere
        val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as android.hardware.display.DisplayManager
        if (dm.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.state != android.view.Display.STATE_ON) { AppLog.i("app", "start picture skipped: screen off ($why)"); return }
        val showMs = seconds(ctx) * 1000L
        if (showMs <= 0) return
        if (Reversing.known) { AppLog.i("app", "start picture skipped: reversing"); return }
        val path = CarViews.path(ctx, CarViews.STARTUP) ?: return
        val b = runCatching { BitmapFactory.decodeFile(path) }.getOrNull() ?: return
        val v = ImageView(ctx).apply {
            setImageBitmap(b); scaleType = ImageView.ScaleType.CENTER_CROP; setBackgroundColor(Color.BLACK)
            setOnClickListener { hide(now = true) }
        }
        val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_FULLSCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.OPAQUE)
        val added = if (host != null) runCatching { host.addView(v, android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)) }.isSuccess
            else runCatching { wm!!.addView(v, lp) }.isSuccess
        if (!added) { b.recycle(); return }
        view = v; bmp = b; shownIn = if (host != null) null else wm; shownHost = host; shownAt = now
        AppLog.i("app", "start picture shown ($why)")
        waitUntilLit(ctx, now, showMs)
        // Like etter start kan revers-meldingen ha kommet før CarLink: står bilen i revers, bort med en gang
        Reversing.ifReversing { hide(now = true) }
    }

    /**
     * Bildet legges på idet bilen slås på, men da er skjermen ofte ennå mørk. Tiden telles først når skjermen er på og CarLinks
     * hjemmeskjerm finnes (lyset settes samtidig), og tidligst 1 s etter at bildet kom.
     */
    private fun waitUntilLit(ctx: Context, start: Long, showMs: Long) {
        val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as android.hardware.display.DisplayManager
        val check = object : Runnable {
            override fun run() {
                if (view == null) return
                val t = SystemClock.elapsedRealtime()
                val on = dm.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.state == android.view.Display.STATE_ON
                val ready = on && ReceiverActivity.shown?.get() != null && t - start >= 1000
                if (ready || t - start >= WAIT_MAX_MS) {
                    AppLog.i("app", "start picture: screen ready after ${(t - start) / 100 / 10.0} s – showing it ${showMs / 1000} s more")
                    main.postDelayed({ hide(now = false) }, showMs)
                } else main.postDelayed(this, 200)
            }
        }
        main.post(check)
    }

    private fun hide(now: Boolean) {
        val v = view ?: return
        view = null
        val wm = shownIn; val host = shownHost
        if (wm == null && host == null) return
        val done = {
            runCatching { if (host != null) host.removeView(v) else wm!!.removeViewImmediate(v) }
            shownHost = null
            // Ikke recycle(): vinduet kan tegne én gang til etter at det er fjernet (krasj 13. desember 17:47:18). Minnet ryddes av seg selv.
            bmp = null
        }
        if (now) done() else v.animate().alpha(0f).setDuration(FADE_MS).withEndAction { done() }.start()
    }
}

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
 * på skjermen) vises over hele skjermen i 2 s når bilen slås på, og toner så bort. Alt annet starter som vanlig bak bildet,
 * så oppstarten blir ikke tregere. Et trykk tar det bort med en gang. Aldri mens bilen rygger (ryggekameraet går foran),
 * og ikke når CarLink bare startes på nytt mens du kjører (oppdatering o.l.).
 */
object StartPicture {
    private const val SHOW_MS = 2000L
    private const val FADE_MS = 400L
    private val main = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var bmp: Bitmap? = null
    private var shownIn: WindowManager? = null
    private var shownAt = 0L

    /** CarLink hadde ikke levd det siste minuttet da prosessen startet (skjermen ble nettopp slått på). Settes i [CarLinkApp]. */
    @Volatile var freshStart = false
        private set

    fun noteProcessStart(ctx: Context) {
        val alive = ctx.prefs().getLong("resumeAliveAt", 0)
        freshStart = alive == 0L || System.currentTimeMillis() - alive > 60_000
    }

    /** Skjermen startet (ny prosess etter at CarLink har vært borte): vis bildet én gang. */
    fun atServiceStart(ctx: Context, wm: WindowManager?) {
        if (!freshStart) return
        freshStart = false
        show(ctx, wm, "screen started")
    }

    fun show(ctx: Context, wm: WindowManager?, why: String) {
        if (wm == null || view != null) return
        val now = SystemClock.elapsedRealtime()
        if (shownAt > 0 && now - shownAt < 60_000) return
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
        if (runCatching { wm.addView(v, lp) }.isFailure) { b.recycle(); return }
        view = v; bmp = b; shownIn = wm; shownAt = now
        AppLog.i("app", "start picture shown ($why)")
        main.postDelayed({ hide(now = false) }, SHOW_MS)
        // Like etter start kan revers-meldingen ha kommet før CarLink: står bilen i revers, bort med en gang
        Reversing.ifReversing { hide(now = true) }
    }

    private fun hide(now: Boolean) {
        val v = view ?: return
        view = null
        val wm = shownIn ?: return
        val done = {
            runCatching { wm.removeView(v) }
            bmp?.recycle(); bmp = null
        }
        if (now) done() else v.animate().alpha(0f).setDuration(FADE_MS).withEndAction { done() }.start()
    }
}

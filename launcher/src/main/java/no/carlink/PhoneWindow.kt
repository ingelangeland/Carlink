package no.carlink

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Point
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout

/** Telefonkortet over andre apper (svarknappen på rattet når CarLink ikke er fremme): appen under blir bare mørkere. */
class PhoneWindow(private val service: Context, private val wm: WindowManager) {
    /** Tekststørrelsen leses på nytt hver gang kortet åpnes. */
    private var ctx = UiScale.wrap(service)
    private val main = Handler(Looper.getMainLooper())
    private var view: FrameLayout? = null
    private val timeout = Runnable { close() }
    private companion object { const val FADE = 250L; const val IDLE = 30_000L }

    val isOpen get() = view != null
    private var card: PhoneCard? = null
    /** Det som vises, eller null når det er lukket. */
    val showing: PhoneCard.Mode? get() = if (isOpen) card?.mode else null
    /** Vinduet som toner ut etter [close]. */
    private var leaving: FrameLayout? = null

    /**
     * Vis [m] i vinduet som er åpent (uten blink), ellers åpne det. Et vindu som ennå toner ut, tas bort først, så det aldri er to.
     * Gir true hvis vinduet ble lagt til, som [open].
     */
    fun show(m: PhoneCard.Mode): Boolean {
        if (view != null) { card?.show(m); (view?.getChildAt(0) as? PhoneBehind)?.open(); rest(); return false }
        leaving?.let { v -> v.animate().cancel(); if (v.isAttachedToWindow) runCatching { wm.removeViewImmediate(v) } }
        leaving = null
        return open(m)
    }

    /** Gir true hvis vinduet ble lagt til (da må museprikken legges øverst igjen). */
    fun open(m: PhoneCard.Mode): Boolean {
        if (view != null) return false
        ctx = UiScale.fresh(service, ctx)
        val pt = Point(); @Suppress("DEPRECATION") wm.defaultDisplay.getRealSize(pt)
        val root = object : FrameLayout(ctx) {
            override fun dispatchTouchEvent(e: MotionEvent): Boolean { rest(); return super.dispatchTouchEvent(e) }
        }
        val new = PhoneSkin.on(ctx)
        if (!new) root.setBackgroundColor(SoftPanel.DIM)
        root.setOnClickListener { close() }        // trykk utenfor kortet lukker
        val card = PhoneCard(ctx) { close() }
        card.show(m)
        // Mørkt felt bak kortet, større enn kortet og tonet ut mot skjermen (samme stil som dørvarselet)
        if (new) root.addView(PhoneBehind(ctx, card).apply { open() }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        else if (!card.full) root.addView(SoftPanel.behindPhone(ctx, card),
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        root.addView(card, FrameLayout.LayoutParams(card.fit(pt.x, pt.y),
            card.tall(), Gravity.CENTER))
        val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT)
        root.alpha = 0f
        if (runCatching { wm.addView(root, lp) }.isFailure) return false
        view = root; this.card = card
        root.animate().alpha(1f).setDuration(FADE).start()
        rest()
        return true
    }

    private fun rest() { main.removeCallbacks(timeout); main.postDelayed(timeout, IDLE) }

    fun close(now: Boolean = false) {
        main.removeCallbacks(timeout)
        val v = view ?: return
        view = null; card = null
        PhoneCard.armed = null
        // Med en gang: ellers kan Android tegne vinduet én gang til i full styrke etter uttoningen (et blink, se NotifWindow)
        fun gone() { if (leaving === v) leaving = null; if (v.isAttachedToWindow) runCatching { wm.removeViewImmediate(v) } }
        if (now) { gone(); return }
        leaving = v
        // Mens det toner ut skal trykk gå til appen under
        (v.layoutParams as? WindowManager.LayoutParams)?.let { p ->
            p.flags = p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            runCatching { wm.updateViewLayout(v, p) }
        }
        v.animate().alpha(0f).setDuration(FADE).withEndAction { gone() }.start()
        main.postDelayed({ gone() }, FADE + 600)
    }
}

package no.carlink

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.Choreographer
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout

/**
 * Svart flate fra CarLink ber om skjermen etter rygging til CarLink er tegnet, så toner den bort (eier, 26. desember 2026, PLAN 2.41).
 * Reglene står i [ReverseBlack]. Vinduet har sin egen tråd: [reverse] tar det ned selv om skjermtråden er opptatt. Lages når bilen går i R, uten
 * flate på skjermen før det skal vises. Tar ikke trykk eller fokus. Ingenting lagres.
 */
class BlackCover(private val ctx: Context, private val wm: WindowManager, private val main: Handler) {
    private val rules = ReverseBlack()
    private val thread = HandlerThread("carlink-black", android.os.Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    private val h = Handler(thread.looper)
    // Bare på [thread]
    private var root: Root? = null
    // Til loggen
    @Volatile private var askedAt = 0L
    @Volatile private var upAt = 0L
    @Volatile private var drawnAt = 0L

    /** Handler og [ReverseBlack] har hver sin klokke, og de kan skille 1 ms: er det for tidlig, spørres det igjen, så grensen aldri går tapt. */
    private val limit: Runnable = object : Runnable {
        override fun run() {
            if (rules.expired(SystemClock.elapsedRealtime())) takeDown("the time limit")
            else if (rules.state == ReverseBlack.State.BLACK || rules.state == ReverseBlack.State.FADING) h.postDelayed(this, 5)
        }
    }

    /** Bilen er i R: lag vinduet, usynlig. */
    fun prepare() {
        h.post {
            if (root != null) return@post
            val r = Root(ctx).apply { visibility = View.INVISIBLE }
            val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply { windowAnimations = 0 }
            runCatching { wm.addView(r, lp) }.onSuccess { root = r; rules.ready() }.onFailure { AppLog.w("app", "black cover: could not be made: $it") }
        }
    }

    /** CarLink ber om skjermen nå. Kalles på skjermtråden like før. */
    fun show() {
        val now = SystemClock.elapsedRealtime()
        if (!rules.show(now)) return
        askedAt = now; upAt = 0L; drawnAt = 0L
        h.postDelayed(limit, ReverseBlack.MAX_MS)
        h.post { if (rules.state == ReverseBlack.State.BLACK) root?.visibility = View.VISIBLE }
        waitForCarLink()
    }

    /** Siste ord fra bilen er R. Fra hvilken som helst tråd. */
    fun reverse() { if (rules.reverse()) h.postAtFrontOfQueue { takeDown("in reverse again") } }
    fun out() = rules.out()

    /** Bort nå: et kort eller en samtale skal synes, eller bilen er slått av. */
    fun away(why: String) { if (rules.away()) h.postAtFrontOfQueue { takeDown(why) } }

    /** Ryggingen er over uten at flaten ble brukt. */
    fun drop() { h.post { if (rules.state == ReverseBlack.State.READY) { rules.dropped(); remove() } } }

    fun release() { rules.away(); h.postAtFrontOfQueue { rules.dropped(); remove(); thread.quitSafely() } }

    private fun remove() {
        h.removeCallbacks(limit)
        val r = root ?: return
        root = null
        r.black.animate().cancel()
        runCatching { wm.removeViewImmediate(r) }.onFailure { AppLog.w("app", "black cover: could not be removed: $it") }
    }

    private fun takeDown(why: String) {
        if (root == null) return
        remove()
        val now = SystemClock.elapsedRealtime()
        main.post { stopWaiting() }
        AppLog.i("app", "black cover: on screen ${if (upAt > 0) "${upAt - askedAt} ms" else "never"}, CarLink drawn ${if (drawnAt > 0) "${drawnAt - askedAt} ms" else "not seen"}, " +
            "gone ${now - askedAt} ms after CarLink asked for the screen – removed by $why")
    }

    // ---- Når er CarLink tegnet? Første tegning etter at vinduet er tilbake, og to bilder til, så det også er på skjermen
    private var waiting: Application.ActivityLifecycleCallbacks? = null
    private fun waitForCarLink() {
        stopWaiting()
        val app = ctx.applicationContext as? Application ?: return
        val asked = askedAt
        waiting = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) { if (a is ReceiverActivity) { stopWaiting(); firstDraw(a.window.decorView, asked) } }
            override fun onActivityCreated(a: Activity, b: Bundle?) = Unit
            override fun onActivityStarted(a: Activity) = Unit
            override fun onActivityPaused(a: Activity) = Unit
            override fun onActivityStopped(a: Activity) = Unit
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) = Unit
            override fun onActivityDestroyed(a: Activity) = Unit
        }.also { app.registerActivityLifecycleCallbacks(it) }
    }

    private fun stopWaiting() {
        waiting?.let { (ctx.applicationContext as? Application)?.unregisterActivityLifecycleCallbacks(it) }
        waiting = null
    }

    private fun firstDraw(v: View, asked: Long) {
        v.viewTreeObserver.addOnDrawListener(object : ViewTreeObserver.OnDrawListener {
            private var seen = false
            override fun onDraw() {
                if (seen) return
                seen = true
                main.post { v.viewTreeObserver.removeOnDrawListener(this) }       // ikke lov mens det tegnes
                Choreographer.getInstance().postFrameCallback { Choreographer.getInstance().postFrameCallback { if (asked == askedAt) drawn() } }
            }
        })
        v.invalidate()
    }

    private fun drawn() {
        if (!rules.drawn()) return
        drawnAt = SystemClock.elapsedRealtime()
        h.post {
            val r = root ?: return@post
            r.black.animate().alpha(0f).setDuration(ReverseBlack.FADE_MS).withLayer().withEndAction { if (rules.away()) takeDown("CarLink drawn") }.start()
        }
    }

    /** Melder seg aldri som et nytt vindu, som [NoiseCover]: ellers kunne CarLink trodd at det selv var framme. */
    @SuppressLint("ViewConstructor")
    private inner class Root(ctx: Context) : FrameLayout(ctx) {
        val black = object : View(ctx) {
            override fun onDraw(c: android.graphics.Canvas) { super.onDraw(c); if (upAt == 0L && askedAt > 0L) upAt = SystemClock.elapsedRealtime() }
        }.apply { setBackgroundColor(Color.BLACK) }
        init { contentDescription = JoyMouseService.PASSIVE; addView(black, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)) }
        override fun sendAccessibilityEvent(eventType: Int) = Unit
        override fun sendAccessibilityEventUnchecked(event: AccessibilityEvent) = Unit
        override fun requestSendAccessibilityEvent(child: View, event: AccessibilityEvent) = false
    }
}

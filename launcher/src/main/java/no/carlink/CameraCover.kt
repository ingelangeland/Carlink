package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

/**
 * Svart flate fra bilens reverssignal til ryggekameraet er framme. Reglene står i [CameraBlack]. Egen tråd, som [BlackCover]: bremsen, giret, signalet og
 * tidsgrensen tar den ned selv om skjermtråden er opptatt. Vinduet finnes bare mens det er svart. Tar ikke trykk eller fokus.
 */
class CameraCover(private val ctx: Context, private val wm: WindowManager) {
    private val rules = CameraBlack()
    private val thread = HandlerThread("carlink-camera-black", android.os.Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    private val h = Handler(thread.looper)
    private var root: Root? = null          // bare på [thread]
    // Til loggen
    @Volatile private var askedAt = 0L
    @Volatile private var upAt = 0L
    @Volatile private var cameraAt = 0L
    @Volatile private var by = ""

    // Fjernes aldri fra køen: en gammel gjør ingenting, og en ny flate kan ikke miste sin. Klokkene kan skille 1 ms: da spør den en gang til
    private val limit: Runnable = object : Runnable {
        override fun run() { if (rules.expired(SystemClock.elapsedRealtime())) takeDown("the time limit") else if (rules.black) h.postDelayed(this, 5) }
    }
    private val settled = Runnable { if (rules.away()) takeDown("the camera being in front") }

    /** En melding fra bilen, rett fra lesetråden. */
    fun car(gear: Int, signal: Boolean?, brake: Boolean?, late: Boolean) {
        rules.car(gear, signal, brake, late, SystemClock.elapsedRealtime())?.let { why -> h.postAtFrontOfQueue { takeDown(why) } }
    }

    /** Kameraet er på vei fram. [opening]: CarLink åpner det selv nå, ellers er det bilens reverssignal. */
    fun show(opening: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (rules.black) return
        val brake = rules.brake(now)
        if (!rules.show(opening, now)) { AppLog.i("app", "black before the camera: not shown (brake $brake)"); return }
        askedAt = now; upAt = 0L; cameraAt = 0L
        by = "${if (opening) "CarLink opening the camera" else "the reverse signal"}, brake $brake"
        h.removeCallbacks(settled)
        h.postDelayed(limit, CameraBlack.LIMIT_MS)
        h.post { if (rules.black && root == null) add() }
    }

    /** Bilens vindu er meldt. */
    fun camera() {
        if (!rules.camera() || cameraAt != 0L) return
        cameraAt = SystemClock.elapsedRealtime()
        h.postDelayed(settled, CameraBlack.SETTLE_MS)
    }

    fun away(why: String) { if (rules.away()) h.postAtFrontOfQueue { takeDown(why) } }

    fun release() { rules.away(); h.postAtFrontOfQueue { remove(); thread.quitSafely() } }

    private fun add() {
        val r = Root(ctx)
        val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply { windowAnimations = 0 }
        runCatching { wm.addView(r, lp) }.onSuccess { root = r }.onFailure { rules.away(); AppLog.w("app", "black before the camera: could not be made: $it") }
    }

    private fun remove() {
        val r = root ?: return
        root = null
        runCatching { wm.removeViewImmediate(r) }.onFailure { AppLog.w("app", "black before the camera: could not be removed: $it") }
    }

    private fun takeDown(why: String) {
        remove()
        AppLog.i("app", "black before the camera: asked by $by · on screen ${if (upAt > 0) "${upAt - askedAt} ms" else "never"}, the car's window ${if (cameraAt > 0) "${cameraAt - askedAt} ms" else "not seen"}, " +
            "gone ${SystemClock.elapsedRealtime() - askedAt} ms after it was asked for – removed by $why")
    }

    /** Melder seg aldri som et nytt vindu, som [BlackCover]. */
    @SuppressLint("ViewConstructor")
    private inner class Root(ctx: Context) : View(ctx) {
        init { contentDescription = JoyMouseService.PASSIVE; setBackgroundColor(Color.BLACK) }
        override fun onDraw(c: Canvas) { super.onDraw(c); if (upAt == 0L) upAt = SystemClock.elapsedRealtime() }
        override fun sendAccessibilityEvent(eventType: Int) = Unit
        override fun sendAccessibilityEventUnchecked(event: AccessibilityEvent) = Unit
    }
}

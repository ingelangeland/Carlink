package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

/**
 * De seks øverste skjermpunktene i ryggebildet er støy (målt i bilen 26. desember 2026, PLAN 2.40): et svart, tynt vindu ligger over dem.
 * Tar ikke trykk eller fokus, og rører ikke kameraet. Når det skal stå, avgjøres av [ReverseRules.coverNoise]. Bare på skjermtråden.
 */
class NoiseCover(private val ctx: Context, private val wm: WindowManager) {
    private var view: View? = null

    fun update(reversing: Boolean, cameraInFront: Boolean) {
        if (!reversing || !cameraInFront) { hide(); return }
        if (view != null) return
        val pt = Point(); @Suppress("DEPRECATION") wm.defaultDisplay.getRealSize(pt)
        if (!ReverseRules.coverNoise(reversing, cameraInFront, pt.x, pt.y)) return
        val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, ReverseRules.NOISE_PX, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.OPAQUE).apply {
            gravity = Gravity.TOP or Gravity.START; windowAnimations = 0
        }
        val v = Band(ctx)
        runCatching { wm.addView(v, lp) }
            .onSuccess { view = v; AppLog.i("app", "reversing: the noise at the top of the camera picture is covered") }
            .onFailure { AppLog.w("app", "could not cover the noise at the top of the camera picture: $it") }
    }

    fun hide() {
        val v = view ?: return
        view = null
        runCatching { wm.removeViewImmediate(v) }.onFailure { AppLog.w("app", "could not remove the cover over the camera noise: $it") }
    }

    /** Melder seg aldri som et nytt vindu: ellers kunne CarLink trodd at det selv var framme i stedet for kameraet. */
    @SuppressLint("ViewConstructor")
    private class Band(ctx: Context) : View(ctx) {
        init { setBackgroundColor(Color.BLACK); contentDescription = JoyMouseService.PASSIVE }
        override fun sendAccessibilityEvent(eventType: Int) = Unit
        override fun sendAccessibilityEventUnchecked(event: AccessibilityEvent) = Unit
    }
}

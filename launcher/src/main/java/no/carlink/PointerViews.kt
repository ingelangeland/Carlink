package no.carlink

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.View
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs

// Musepekerens to lag over alle apper, flyttet ut av JoyMouseService i 3.1.3 (oppdeling R2b) – uendret.

/** Lyser opp knappen et trykk vil treffe (Settings → Joystick → Pointer): av, lite, middels eller mye. */
internal class GlowView(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = android.graphics.RectF()
    private var now: Rect? = null
    private var shownLevel = -1

    fun show(target: Rect?) {
        // En knapp i utseendet Showroom vokser i stedet (den tegner det selv). Alt annet lyses opp som før
        val t0 = if (Hover.take(target)) null else target
        val level = context.prefs().getInt(JoyMouseService.GLOW, JoyMouseService.GLOW_DEFAULT)
        // Svært store flater lyses ikke opp
        val t = t0?.takeIf { level > 0 && it.width().toLong() * it.height() < width.toLong() * height / 8 }
        if (t == now && level == shownLevel) return
        shownLevel = level
        val had = now != null
        now = t?.let { Rect(it) }
        animate().cancel()
        if (t == null) { animate().alpha(0f).setDuration(150).start(); return }
        box.set(t); box.inset(-3f.dp2(), -3f.dp2())
        if (!had) animate().alpha(1f).setDuration(90).start() else alpha = 1f
        invalidate()
    }

    private fun Float.dp2() = this * resources.displayMetrics.density

    override fun onDraw(c: Canvas) {
        if (box.isEmpty) return
        val level = context.prefs().getInt(JoyMouseService.GLOW, JoyMouseService.GLOW_DEFAULT)
        if (level <= 0) return
        val color = androidx.core.graphics.ColorUtils.blendARGB(Ambient.theme.value.accent, 0xFFFFFFFF.toInt(), 0.45f) and 0xFFFFFF
        val square = abs(box.width() - box.height()) < box.width() * 0.2f
        val r = if (square) box.width() / 2f else minOf(box.height() / 2f, 16f.dp2())
        p.style = Paint.Style.FILL; p.color = color or (intArrayOf(0, 0x0C, 0x22, 0x3C)[level] shl 24)
        c.drawRoundRect(box, r, r, p)
        p.style = Paint.Style.STROKE
        if (level == 3) { p.strokeWidth = 9f.dp2(); p.color = color or (0x50 shl 24); c.drawRoundRect(box, r, r, p) }
        p.strokeWidth = floatArrayOf(0f, 1.5f, 2.5f, 3.5f)[level].dp2(); p.color = color or (intArrayOf(0, 0x70, 0xC0, 0xFF)[level] shl 24)
        c.drawRoundRect(box, r, r, p)
    }
}

/** Samme prikk som i CarLink: mørk kant, hvit ring og coverfargen. Medium og Large får et hvitt punkt i midten over knapper, Small er lik overalt. Størrelsen er fast ([DotSize]). */
internal class DotView(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var hot = false
    private var down = false
    /** Over et lite ikon i Showroom: en liten hvit prikk, så ikonet synes. [Hover] sier fra. */
    private var slim = false
    private var size = DotSize.NORMAL
    /** Så bred den største kan bli. Flaten er like stor uansett, så midten alltid er på samme sted. */
    private var room = 0
    private var colour: Job? = null

    /** Midten av prikken på skjermen. */
    val midX get() = translationX + width / 2f
    val midY get() = translationY + height / 2f

    init { refresh() }

    fun refresh() {
        size = PointerRoot.size(context); room = (DotSize.DP.dp * DotSize.XLARGE.part).toInt()
        requestLayout(); invalidate()
    }

    fun setHot(h: Boolean) { if (h != hot) { hot = h; if (size.coreOverButtons) invalidate() } }
    fun setSlim(s: Boolean) { if (s != slim) { slim = s; invalidate() } }
    fun setPressed2(d: Boolean) { if (d != down) { down = d; invalidate() } }

    override fun setPressed(pressed: Boolean) { setPressed2(pressed) }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow(); Hover.dot(this, true)
        // Nytt cover: ny farge med en gang, med én tegning, også når prikken står stille
        colour = CoroutineScope(Dispatchers.Main.immediate).launch { Ambient.accentTo.drop(1).collect { invalidate() } }
    }
    override fun onDetachedFromWindow() { colour?.cancel(); colour = null; Hover.dot(this, false); slim = false; super.onDetachedFromWindow() }

    override fun onMeasure(w: Int, h: Int) { setMeasuredDimension(room, room) }

    override fun onDraw(c: Canvas) {
        if (slim && size.slimOverIcons) { drawSlim(c); return }
        var r = width / 2f / DotSize.XLARGE.part * size.part
        if (down) r *= 0.82f
        val cx = width / 2f; val cy = height / 2f
        val accent = Ambient.accentTo.value
        p.color = 0x66000000; c.drawCircle(cx, cy, r, p)
        p.color = 0xFFFFFFFF.toInt(); c.drawCircle(cx, cy, r - 2.dp, p)
        p.color = accent or 0xFF000000.toInt(); c.drawCircle(cx, cy, r - 5.dp, p)
        if (hot && size.coreOverButtons) { p.color = 0xFFFFFFFF.toInt(); c.drawCircle(cx, cy, r * 0.22f, p) }
    }

    /** Ca. 14 punkter i bilen, med mørk kant. Trykkes det, blir den større og får coverets farge inni. */
    private fun drawSlim(c: Canvas) {
        val cx = width / 2f; val cy = height / 2f; val u = Ui.density
        val r = (if (down) 6.5f else 4.3f) * u
        p.color = 0xCC000000.toInt(); c.drawCircle(cx, cy, r + 1.2f * u, p)
        p.color = 0xFFFFFFFF.toInt(); c.drawCircle(cx, cy, r, p)
        if (down) { p.color = Ambient.accentTo.value or 0xFF000000.toInt(); c.drawCircle(cx, cy, r - 2f * u, p) }
    }
}

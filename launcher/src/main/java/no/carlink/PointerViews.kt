package no.carlink

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

// Musepekerens lag over alle apper, flyttet ut av JoyMouseService i 3.1.3 (oppdeling R2b) – uendret.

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
        super.onAttachedToWindow(); Hover.dot(this, true); KeyLight.dot(this, true)
        // Nytt cover: ny farge med en gang, med én tegning, også når prikken står stille
        colour = CoroutineScope(Dispatchers.Main.immediate).launch { Ambient.accentTo.drop(1).collect { invalidate() } }
    }
    override fun onDetachedFromWindow() { colour?.cancel(); colour = null; Hover.dot(this, false); KeyLight.dot(this, false); slim = false; super.onDetachedFromWindow() }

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

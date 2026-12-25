package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.text.StaticLayout
import androidx.core.graphics.ColorUtils
import no.carlink.Showroom.base
import kotlin.math.max
import kotlin.math.min

/**
 * Valgvinduet i Showroom-menyen (forslag C): store linjer med hake, eller én bred slider med verdiene over. Også spørsmålet før noe slettes.
 * Det er en flate i menyen, ikke et eget vindu: rygging, samtale og dørvarsel ligger over det som over menyen, og det forsvinner med menyen.
 * [picked] får muligheten når den er ny; [gone] kalles én gang når vinduet skal bort.
 */
@SuppressLint("ViewConstructor")
class ShowroomPick(ctx: Context, private val title: String, text: String?, private val options: List<String>, private val state: PickState,
                   private val curve: ((Int) -> ((Double) -> Double))?, private val color: Int, private val f: Float,
                   private val picked: (Int) -> Unit, private val gone: () -> Unit) : HotPane(ctx) {
    private companion object {
        const val PAD = 56f; const val TOP = 34f
        /** Så mye av siden bak som er borte. */
        const val DARK = 0.94f
    }

    private val tint = ColorUtils.blendARGB(Showroom.WHITE, color, 0.55f)
    private val slider = state.way.slider
    private val cols = if (!slider && options.size > 5) 2 else 1
    private val wide = if (slider) 1640f else if (cols == 2) 1320f else 900f
    private val left = (Showroom.W - wide) / 2
    private val head: StaticLayout = Showroom.layout(title, Showroom.text(40f * f), wide - 2 * PAD, 1.2f)
    private val help: StaticLayout? = text?.takeIf { it.isNotBlank() }?.let { Showroom.layout(it, Showroom.text(21f * f, Showroom.SUB, Showroom.plain), wide - 2 * PAD, 1.3f) }
    private val headH = TOP + head.height + (help?.let { it.height + 4f } ?: 0f) + 18f
    private val rows = (options.size + cols - 1) / cols
    private val colW = (wide - 2 * PAD - (cols - 1) * 60f) / cols
    private val rowH = min(88f, (664f - headH - 24f) / rows)
    /** Sliderens plasser. */
    private val step = (wide - 2 * PAD) / options.size
    private val lineAt = headH + (f - 1) * 20f + 136f + (f - 1) * 50f
    private val tall = if (slider) headH + (f - 1) * 20f + 200f + (f - 1) * 50f else headH + rows * rowH + 30f
    private val top = (Showroom.H - tall) / 2
    private val icons = curve?.let { c -> options.indices.map { CurveIcon(c(it), Showroom.WHITE, 1.65f) to CurveIcon(c(it), tint, 1.65f) } }
    private val iconW = icons?.let { it[0].first.intrinsicWidth + 18f } ?: 0f
    private val word = Showroom.text(fit(34f * f, colW - iconW - 70f))
    private val value = Showroom.text(fit(32f * f, (step - 10f) / 1.32f))
    private val box = RectF(left, top, left + wide, top + tall)
    private val r = RectF()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val floor = RadialGradient(0f, 0f, 1f, intArrayOf(0xFF1D1F24.toInt(), 0xFF0D0E11.toInt(), 0xFF070708.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        .apply { setLocalMatrix(Matrix().apply { setScale(wide * 0.7f, tall * 0.9f); postTranslate(left + wide / 2, top) }) }
    private val chosenLine = LinearGradient(0f, 0f, colW, 0f, intArrayOf(color, Showroom.alpha(color, 0.24f), Showroom.alpha(color, 0f)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
    private val tick = Path().apply { moveTo(4f, 12.5f); lineTo(9.5f, 18f); lineTo(20f, 6.5f) }
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = tint }
    private var over = false

    /** Lukkes når tiden er ute. Et nytt valg imens flytter tiden. */
    private val closer = Runnable { if (state.due(SystemClock.uptimeMillis())) leave() }

    init {
        swallow = true; atOnce = true
        for (i in options.indices) {
            val name = "$title: ${options[state.at(i)]}"
            if (slider) { val x = left + PAD + i * step; hot(name, x, top + headH - 6f, x + step, top + tall - 10f) { press(i) } }
            else { val x = left + PAD + i / rows * (colW + 60f); val y = top + headH + i % rows * rowH; hot(name, x, y, x + colW, y + rowH) { press(i) } }
        }
    }

    /** Størrelsen på skriften når den bredeste muligheten skal få plass i [room]. */
    private fun fit(size: Float, room: Float): Float { val w = Showroom.text(size).let { p -> options.maxOf { p.measureText(it) } }; return if (w > room) size * room / w else size }

    private fun press(place: Int) {
        if (over) return
        val now = SystemClock.uptimeMillis()
        state.press(place, now)?.let(picked)
        if (over) return                                  // valget bygget CarLink på nytt (tekststørrelsen)
        invalidate()
        removeCallbacks(closer); postDelayed(closer, (state.closesAt ?: now) - now)
    }

    /** Bort nå. Det som alt er valgt, står; ingenting mer endres. */
    fun leave() {
        if (over) return
        over = true
        state.leave(); removeCallbacks(closer); live(false)
        gone()
    }

    override fun onDetachedFromWindow() { over = true; removeCallbacks(closer); super.onDetachedFromWindow() }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        if (over) return false
        if (e.actionMasked == android.view.MotionEvent.ACTION_UP && !box.contains(e.x / k, e.y / k)) leave()
        return true
    }

    override fun paint(c: Canvas) {
        c.drawColor(Showroom.alpha(0, DARK))
        p.color = Showroom.WHITE; p.shader = floor; c.drawRoundRect(box, 38f, 38f, p); p.shader = null
        Showroom.roofLine(c, left, top, left + wide)
        c.save(); c.translate(left + PAD, top + TOP); head.draw(c)
        help?.let { c.translate(0f, head.height + 4f); it.draw(c) }
        c.restore()
        c.save(); c.clipRect(box)
        if (slider) slider(c) else lines(c)
        c.restore()
    }

    private fun lines(c: Canvas) = options.indices.forEach { i ->
        val h = hots[i]; val e = h.eased; val on = i == state.place; val b = h.box; val y = b.centerY()
        icons?.let { val d = if (on) it[i].second else it[i].first; val t = (y - d.intrinsicHeight / 2f).toInt()
            d.setBounds(b.left.toInt(), t, b.left.toInt() + d.intrinsicWidth, t + d.intrinsicHeight); d.draw(c) }
        text(c, options[state.at(i)], b.left + iconW, y, word, if (on) tint else Showroom.WHITE, e, 0.1f, middle = false)
        if (on) {
            c.save(); c.translate(b.right - 52f, y - 20f); c.scale(40f / 24f, 40f / 24f); c.drawPath(tick, pen); c.restore()
            c.save(); c.translate(b.left, b.bottom - 3f); p.shader = chosenLine; r.set(0f, 0f, colW, 3f); c.drawRect(r, p); p.shader = null; c.restore()
        } else Showroom.underLine(c, b.left, b.bottom - 2f, b.right)
    }

    private fun slider(c: Canvas) {
        val y = top + lineAt; val x0 = left + PAD + step / 2; val x1 = left + wide - PAD - step / 2
        val at = state.place; val x = x0 + step * max(at, 0)
        p.color = Showroom.TRACK; r.set(x0, y - 6f, x1, y + 6f); c.drawRoundRect(r, 6f, 6f, p)
        if (at > 0) {
            r.right = x; p.color = Showroom.WHITE
            p.shader = LinearGradient(x0, 0f, x, 0f, Showroom.alpha(color, 0.4f), color, Shader.TileMode.CLAMP); c.drawRoundRect(r, 6f, 6f, p); p.shader = null
        }
        options.indices.forEach { i ->
            val on = i == at; val e = hots[i].eased; val cx = x0 + step * i
            if (on) { Showroom.spot(c, cx, y, 46f, 46f, color, 0.95f); p.color = Showroom.WHITE; c.drawCircle(cx, y, 20f, p) }
            else { p.color = 0xFF8B8F99.toInt(); c.drawCircle(cx, y, 5f + 4f * e, p) }
            // Den valgte er størst; den under musa vokser til nesten like stor
            text(c, options[state.at(i)], cx, y - 68f - (f - 1) * 40f, value, if (on || e > 0.5f) Showroom.WHITE else Showroom.SUB, e, if (on) 0f else 0.15f, true, if (on) 1.31f else 1f)
        }
    }

    /** Ordet vokser fra venstre kant, eller fra midten, og lyser under musa. */
    private fun text(c: Canvas, t: String, x: Float, y: Float, paint: android.text.TextPaint, col: Int, e: Float, grow: Float, middle: Boolean, size: Float = 1f) {
        val w = paint.measureText(t); val l = if (middle) x - w / 2 else x
        c.save(); val s = size * (1 + grow * e); c.scale(s, s, x, y)
        if (e > 0f) Showroom.spot(c, l + w / 2, y, w * 0.75f + 20f, paint.textSize, color, 0.5f * min(e * light, 1f))
        paint.color = col; c.drawText(t, l, y + paint.base(), paint)
        c.restore()
    }
}

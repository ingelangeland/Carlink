package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.ColorUtils
import no.carlink.Showroom.base
import kotlin.math.max
import kotlin.math.min

/**
 * Valgene for én innstilling, som det siste nivået i menyen: én bred slider for det som har en rekkefølge, ellers valgene ved siden av
 * hverandre ([side]: under hverandre). [picked] får det som er valgt; [later] kalles når tiden etter et valg er ute, og menyen skal gå tilbake.
 * [wide] = bredden på innholdet, som begynner i x = [X] på flaten.
 */
@SuppressLint("ViewConstructor")
class ShowroomChoice(ctx: Context, private val card: ShowPage.Card, private val choice: ShowPage.Choice, val state: PickState, private val color: Int,
                     private val f: Float, private val wide: Float, private val side: Boolean, private val picked: (String) -> Unit,
                     /** Et trykk på muligheten som åpner en liste til. */ private val enter: (ShowPage.Inner) -> Unit, private val later: () -> Unit) : HotPane(ctx), Gliding {
    private companion object { const val X = 36f }
    private val top0 = if (side) 120f else 164f
    private val from = if (side) 200f else 250f

    override var off = 0f
    override val glass = Paint()
    private val options = choice.options
    private val slider = state.way.slider
    /** Så mange at de rulles: alle er like store som i en kort liste, uansett hvor mange det er. */
    val long = choice.long
    private val help: StaticLayout? = card.text?.takeIf { it.isNotBlank() }?.let { Showroom.layout(it, Showroom.text(25f * f, Showroom.SUB, Showroom.plain), min(1400f, wide - 60f), 1.35f) }
    private val under = top0 + (help?.let { it.height + 22f } ?: 0f)
    /** Sliderens plasser, eller feltene: høyst fire i bredden, ellers to rader. */
    private val list = side && !slider
    private val per = if (list) 1 else if (long) 3 else if (slider || options.size <= 4) options.size else (options.size + 1) / 2
    private val gap = if (slider || list) 0f else 18f
    private val cell = if (list) 1000f else (wide - (per - 1) * gap) / per
    private val y0 = if (list) under else if (slider) max(under, from) else max(under + 10f, from)
    private val tall = if (long) (if (list) 88f else 96f) else if (list) min(88f, (704f - y0) / options.size) else if (slider || options.size <= 4) 230f else 170f
    /** Alle har samme størrelse, så stor som den bredeste muligheten har plass til. */
    private val word: TextPaint = Showroom.text((if (slider || list) 38f else 44f) * f).also { p ->
        if (list) p.textSize = min(p.textSize, tall * 0.78f)
        val w = options.maxOf { p.measureText(it) }; val room = if (slider) (cell - 14f) / 1.32f else if (list) (cell - 150f) / 1.1f else (cell - 30f) / 1.1f
        if (w > room) p.textSize *= room / w
    }
    /** Det valgte i listen. */
    private val tint = ColorUtils.blendARGB(Showroom.WHITE, color, 0.55f)
    private val tick = Path().apply { moveTo(4f, 12.5f); lineTo(9.5f, 18f); lineTo(20f, 6.5f) }
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; this.color = tint }
    private val icons = choice.curve?.let { c -> options.indices.map { CurveIcon(c(it), if (list) Showroom.WHITE else Showroom.SUB, 3f) to CurveIcon(c(it), if (list) tint else Showroom.WHITE, 3f) } }
    private val r = RectF()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Så langt ned går innholdet, med plass til lyset. Flaten er ikke høyere enn det. */
    fun bottom() = (hots.maxOf { it.box.bottom } + 30f).let { if (long) it else min(Showroom.H, it) }
    /** Så langt må listen rulles for at det valgte skal synes, i punkter på skjermen. */
    fun start() = hots.getOrNull(state.place)?.box?.let { if (it.bottom + 30f > Showroom.H) ((it.centerY() - Showroom.H / 2) * k).toInt() else 0 } ?: 0
    override fun onMeasure(w: Int, h: Int) = if (long) setMeasuredDimension(MeasureSpec.getSize(w), (bottom() * k).toInt()) else super.onMeasure(w, h)

    /** Et nytt valg imens flytter tiden. */
    private val closer = Runnable { if (state.due(SystemClock.uptimeMillis())) later() }

    init {
        atOnce = true
        options.indices.forEach { i ->
            val x = X + (if (list) 32f else 0f) + i % per * (cell + gap); val y = y0 + i / per * (tall + gap)
            val h = hot("${card.title}: ${options[state.at(i)]}", x, y, x + cell, y + tall) { press(i) }
            // Lyset og ordet kan nå et stykke ut over plassen, også til siden
            own(h, max(0f, if (list) 0f else x - cell / 2 - 36f), y - 60f, if (list) X + wide + 36f else min(X + wide + 36f, x + cell * 1.5f + 36f), y + tall + 60f) { c -> if (slider) stop(c, i, h) else if (list) line(c, i, h) else field(c, i, h) }
        }
    }

    private fun press(place: Int) {
        choice.inner?.let { if (state.at(place) == it.at) { state.leave(); removeCallbacks(closer); enter(it); return } }
        val now = SystemClock.uptimeMillis()
        state.press(place, now)?.let(choice.pick)
        options.getOrNull(state.at(state.place))?.let(picked)
        if (!isAttachedToWindow) return                   // valget bygget CarLink på nytt (tekststørrelsen)
        invalidate()
        removeCallbacks(closer); postDelayed(closer, (state.closesAt ?: return) - now)
    }

    override fun onDetachedFromWindow() { removeCallbacks(closer); super.onDetachedFromWindow() }

    override fun paint(c: Canvas) {
        help?.let { c.save(); c.translate(X + 32f, top0); it.draw(c); c.restore() }
        if (slider) slider(c)
    }

    /** Linjer under hverandre. Den valgte har farge og en hake. */
    private fun line(c: Canvas, i: Int, h: Hot) {
        val b = h.box; val on = i == state.place; val y = b.centerY(); var x = b.left
        icons?.let { val d = if (on) it[i].second else it[i].first; d.setBounds(x.toInt(), (y - 15f).toInt(), x.toInt() + 53, (y + 15f).toInt()); d.draw(c); x += 71f }
        val t = options[state.at(i)]
        text(c, t, x + word.measureText(t) / 2, y, if (on) tint else Showroom.WHITE, h.eased, 0.1f, from = x)
        if (on) {
            c.save(); c.translate(b.right - 52f, y - 20f); c.scale(40f / 24f, 40f / 24f); c.drawPath(tick, pen); c.restore()
            p.color = Showroom.WHITE; p.shader = LinearGradient(b.left, 0f, b.right, 0f, intArrayOf(color, Showroom.alpha(color, 0.4f), Showroom.alpha(color, 0f)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(b.left, b.bottom - 3f, b.right, b.bottom, p); p.shader = null
        } else Showroom.underLine(c, b.left, b.bottom - 2f, b.right)
    }

    private fun field(c: Canvas, i: Int, h: Hot) {
        val iconH = icons?.let { 66f + 22f } ?: 0f; val line = word.textSize * 1.172f
        val b = h.box; val on = i == state.place; val e = h.eased; val bright = on || e > 0.5f
        var y = b.centerY() - (iconH + line + 34f) / 2
        icons?.let { val d = if (bright) it[i].second else it[i].first; val x = (b.centerX() - 48f).toInt(); d.setBounds(x, y.toInt(), x + 96, y.toInt() + 66); d.draw(c) }
        y += iconH + line / 2
        text(c, options[state.at(i)], b.centerX(), y, if (bright) Showroom.WHITE else Showroom.SUB, e, 0.1f)
        if (on) { y += line / 2 + 23f; Showroom.spot(c, b.centerX(), y, cell * 0.4f, 9f, color, 0.85f); Showroom.spot(c, b.centerX(), y, cell * 0.272f, 2.2f, Showroom.WHITE, 1f) }
    }

    private fun slider(c: Canvas) {
        val y = y0 + 156f; val x0 = X + cell / 2; val x1 = X + wide - cell / 2
        val at = state.place; val x = x0 + cell * max(at, 0)
        p.color = Showroom.TRACK; r.set(x0, y - 6f, x1, y + 6f); c.drawRoundRect(r, 6f, 6f, p)
        if (at > 0) {
            r.right = x; p.color = Showroom.WHITE
            p.shader = LinearGradient(x0, 0f, x, 0f, Showroom.alpha(color, 0.4f), color, Shader.TileMode.CLAMP); c.drawRoundRect(r, 6f, 6f, p); p.shader = null
        }
    }
    /** Én av plassene på slideren. */
    private fun stop(c: Canvas, i: Int, h: Hot) {
        val y = y0 + 156f; val on = i == state.place; val e = h.eased; val cx = X + cell / 2 + cell * i
        if (on) { Showroom.spot(c, cx, y, 46f, 46f, color, 0.95f); p.color = Showroom.WHITE; c.drawCircle(cx, y, 20f + 4f * e, p) }
        else { p.color = 0xFF8B8F99.toInt(); c.drawCircle(cx, y, 5f + 4f * e, p) }
        // Den valgte er størst; den under musa vokser til nesten like stor
        text(c, options[state.at(i)], cx, y0 + 110f - 27.7f * f, if (on || e > 0.5f) Showroom.WHITE else Showroom.SUB, e, if (on) 0.06f else 0.15f, if (on) 1.31f else 1f)
    }

    /** Ordet vokser fra midten (eller [from]), og lyser under musa. */
    private fun text(c: Canvas, t: String, x: Float, y: Float, col: Int, e: Float, grow: Float, size: Float = 1f, from: Float = x) {
        val w = word.measureText(t)
        c.save(); val s = size * (1 + grow * e); c.scale(s, s, from, y)
        if (e > 0f) Showroom.spot(c, x, y, w * 0.75f + 20f, word.textSize, color, 0.5f * min(e, 1f))
        word.color = col; c.drawText(t, x - w / 2, y + word.base(), word)
        c.restore()
    }
}

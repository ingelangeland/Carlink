package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.text.StaticLayout
import android.text.TextPaint
import no.carlink.Showroom.base
import kotlin.math.max
import kotlin.math.min

/**
 * Valgene for én innstilling, som det siste nivået i menyen: én bred slider for det som har en rekkefølge, ellers valgene ved siden av
 * hverandre. [picked] får muligheten når den er ny; [later] kalles når tiden etter et valg er ute, og menyen skal gå tilbake.
 * [wide] = bredden på innholdet, som begynner i x = [X] på flaten.
 */
@SuppressLint("ViewConstructor")
class ShowroomChoice(ctx: Context, private val card: ShowPage.Card, private val choice: ShowPage.Choice, val state: PickState, private val color: Int,
                     private val f: Float, private val wide: Float, private val later: () -> Unit) : HotPane(ctx), Gliding {
    private companion object { const val X = 36f; const val TOP = 164f; const val FROM = 250f }

    override var off = 0f
    override val glass = Paint()
    private val options = choice.options
    private val slider = state.way.slider
    private val help: StaticLayout? = card.text?.takeIf { it.isNotBlank() }?.let { Showroom.layout(it, Showroom.text(25f * f, Showroom.SUB, Showroom.plain), min(1400f, wide - 60f), 1.35f) }
    private val under = TOP + (help?.let { it.height + 22f } ?: 0f)
    /** Sliderens plasser, eller feltene: høyst fire i bredden, ellers to rader. */
    private val per = if (slider || options.size <= 4) options.size else (options.size + 1) / 2
    private val gap = if (slider) 0f else 18f
    private val cell = (wide - (per - 1) * gap) / per
    private val tall = if (slider || options.size <= 4) 230f else 170f
    private val y0 = if (slider) max(under, FROM) else max(under + 10f, FROM)
    /** Alle har samme størrelse, så stor som den bredeste muligheten har plass til. */
    private val word: TextPaint = Showroom.text((if (slider) 38f else 44f) * f).also { p ->
        val w = options.maxOf { p.measureText(it) }; val room = if (slider) (cell - 14f) / 1.32f else (cell - 30f) / 1.1f
        if (w > room) p.textSize *= room / w
    }
    private val icons = choice.curve?.let { c -> options.indices.map { CurveIcon(c(it), Showroom.SUB, 3f) to CurveIcon(c(it), Showroom.WHITE, 3f) } }
    private val r = RectF()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Et nytt valg imens flytter tiden. */
    private val closer = Runnable { if (state.due(SystemClock.uptimeMillis())) later() }

    init {
        atOnce = true
        options.indices.forEach { i ->
            val x = X + i % per * (cell + gap); val y = y0 + i / per * (tall + gap)
            hot("${card.title}: ${options[state.at(i)]}", x, y, x + cell, y + tall) { press(i) }
        }
    }

    private fun press(place: Int) {
        val now = SystemClock.uptimeMillis()
        state.press(place, now)?.let(choice.pick)
        if (!isAttachedToWindow) return                   // valget bygget CarLink på nytt (tekststørrelsen)
        invalidate()
        removeCallbacks(closer); postDelayed(closer, (state.closesAt ?: return) - now)
    }

    override fun onDetachedFromWindow() { removeCallbacks(closer); super.onDetachedFromWindow() }

    override fun paint(c: Canvas) {
        help?.let { c.save(); c.translate(X + 32f, TOP); it.draw(c); c.restore() }
        if (slider) slider(c) else fields(c)
    }

    private fun fields(c: Canvas) {
        val iconH = icons?.let { 66f + 22f } ?: 0f; val line = word.textSize * 1.172f
        hots.forEachIndexed { i, h ->
            val b = h.box; val on = i == state.place; val e = h.eased; val bright = on || e > 0.5f
            var y = b.centerY() - (iconH + line + 34f) / 2
            icons?.let { val d = if (bright) it[i].second else it[i].first; val x = (b.centerX() - 48f).toInt(); d.setBounds(x, y.toInt(), x + 96, y.toInt() + 66); d.draw(c) }
            y += iconH + line / 2
            text(c, options[state.at(i)], b.centerX(), y, if (bright) Showroom.WHITE else Showroom.SUB, e, 0.1f)
            if (on) { y += line / 2 + 23f; Showroom.spot(c, b.centerX(), y, cell * 0.4f, 9f, color, 0.85f); Showroom.spot(c, b.centerX(), y, cell * 0.272f, 2.2f, Showroom.WHITE, 1f) }
        }
    }

    private fun slider(c: Canvas) {
        val y = y0 + 156f; val x0 = X + cell / 2; val x1 = X + wide - cell / 2
        val at = state.place; val x = x0 + cell * max(at, 0)
        p.color = Showroom.TRACK; r.set(x0, y - 6f, x1, y + 6f); c.drawRoundRect(r, 6f, 6f, p)
        if (at > 0) {
            r.right = x; p.color = Showroom.WHITE
            p.shader = LinearGradient(x0, 0f, x, 0f, Showroom.alpha(color, 0.4f), color, Shader.TileMode.CLAMP); c.drawRoundRect(r, 6f, 6f, p); p.shader = null
        }
        hots.forEachIndexed { i, h ->
            val on = i == at; val e = h.eased; val cx = x0 + cell * i
            if (on) { Showroom.spot(c, cx, y, 46f, 46f, color, 0.95f); p.color = Showroom.WHITE; c.drawCircle(cx, y, 20f, p) }
            else { p.color = 0xFF8B8F99.toInt(); c.drawCircle(cx, y, 5f + 4f * e, p) }
            // Den valgte er størst; den under musa vokser til nesten like stor
            text(c, options[state.at(i)], cx, y0 + 110f - 27.7f * f, if (on || e > 0.5f) Showroom.WHITE else Showroom.SUB, e, if (on) 0f else 0.15f, if (on) 1.31f else 1f)
        }
    }

    /** Ordet vokser fra midten, og lyser under musa. */
    private fun text(c: Canvas, t: String, x: Float, y: Float, col: Int, e: Float, grow: Float, size: Float = 1f) {
        val w = word.measureText(t)
        c.save(); val s = size * (1 + grow * e); c.scale(s, s, x, y)
        if (e > 0f) Showroom.spot(c, x, y, w * 0.75f + 20f, word.textSize, color, 0.5f * min(e * light, 1f))
        word.color = col; c.drawText(t, x - w / 2, y + word.base(), word)
        c.restore()
    }
}

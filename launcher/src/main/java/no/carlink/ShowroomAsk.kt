package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.text.StaticLayout
import no.carlink.Showroom.base
import kotlin.math.min

/**
 * Spørsmålet før noe slettes, over menyen: store linjer å svare med. Det er en flate i menyen, ikke et eget vindu: rygging, samtale og
 * dørvarsel ligger over det som over menyen, og det forsvinner med menyen. [answer] får svaret; [gone] kalles én gang når det skal bort.
 */
@SuppressLint("ViewConstructor")
class ShowroomAsk(ctx: Context, question: String, text: String, private val answers: List<String>, private val color: Int, private val f: Float,
                  private val answer: (Int) -> Unit, private val gone: () -> Unit) : HotPane(ctx) {
    private companion object {
        const val PAD = 56f; const val TOP = 34f; const val WIDE = 900f
        /** Så mye av siden bak som er borte. */
        const val DARK = 0.94f
    }

    private val left = (Showroom.W - WIDE) / 2
    private val head: StaticLayout = Showroom.layout(question, Showroom.text(40f * f), WIDE - 2 * PAD, 1.2f)
    private val help: StaticLayout = Showroom.layout(text, Showroom.text(21f * f, Showroom.SUB, Showroom.plain), WIDE - 2 * PAD, 1.3f)
    private val headH = TOP + head.height + help.height + 4f + 18f
    private val rowH = min(88f, (664f - headH - 24f) / answers.size)
    private val tall = headH + answers.size * rowH + 30f
    private val top = (Showroom.H - tall) / 2
    private val word = Showroom.text(34f * f)
    private val box = RectF(left, top, left + WIDE, top + tall)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val floor = RadialGradient(0f, 0f, 1f, intArrayOf(0xFF1D1F24.toInt(), 0xFF0D0E11.toInt(), 0xFF070708.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        .apply { setLocalMatrix(Matrix().apply { setScale(WIDE * 0.7f, tall * 0.9f); postTranslate(left + WIDE / 2, top) }) }
    private var over = false

    init {
        swallow = true; atOnce = true
        answers.forEachIndexed { i, a -> val y = top + headH + i * rowH; hot("$question: $a", left + PAD, y, left + WIDE - PAD, y + rowH) { if (!over) { leave(); answer(i) } } }
    }

    /** Bort nå, uten svar. */
    fun leave() {
        if (over) return
        over = true
        live(false); gone()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        if (over) return false
        if (e.actionMasked == android.view.MotionEvent.ACTION_UP && !box.contains(e.x / k, e.y / k)) leave()
        return true
    }

    override fun paint(c: Canvas) {
        c.drawColor(Showroom.alpha(0, DARK))
        p.color = Showroom.WHITE; p.shader = floor; c.drawRoundRect(box, 38f, 38f, p); p.shader = null
        Showroom.roofLine(c, left, top, left + WIDE)
        c.save(); c.translate(left + PAD, top + TOP); head.draw(c); c.translate(0f, head.height + 4f); help.draw(c); c.restore()
        hots.forEachIndexed { i, h ->
            val b = h.box; val y = b.centerY(); val s = 1 + 0.1f * h.eased; val w = word.measureText(answers[i])
            c.save(); c.scale(s, s, b.left, y)
            if (h.eased > 0f) Showroom.spot(c, b.left + w / 2, y, w * 0.75f + 20f, word.textSize, color, 0.5f * min(h.eased * light, 1f))
            c.drawText(answers[i], b.left, y + word.base(), word); c.restore()
            Showroom.underLine(c, b.left, b.bottom - 2f, b.right)
        }
    }
}

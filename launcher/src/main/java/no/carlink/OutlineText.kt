package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.widget.TextView

/** Tekst (med symbol foran) som kan få en tynn, mørk kant rundt seg, så den synes på alle bakgrunner. */
@SuppressLint("ViewConstructor", "AppCompatCustomView")
class OutlineText(ctx: Context, color: Int) : TextView(ctx) {
    init { setTextColor(color); setTypeface(typeface, Typeface.BOLD) }

    var outline = false
        set(v) { if (field != v) { field = v; invalidate() } }

    override fun onDraw(c: Canvas) {
        if (outline) drawOutline(c)
        super.onDraw(c)
    }

    private fun drawOutline(c: Canvas) {
        val w = textSize * 0.11f
        // Symbolet (batteriet): mørke kopier rundt
        compoundDrawablesRelative[0]?.constantState?.newDrawable(resources)?.mutate()?.let { d ->
            val b = compoundDrawablesRelative[0].bounds
            d.bounds = b
            d.setColorFilter(DARK, PorterDuff.Mode.SRC_IN)
            val x = paddingStart.toFloat(); val y = (height - b.height()) / 2f; val o = w / 2
            for (dx in -1..1) for (dy in -1..1) if (dx != 0 || dy != 0) {
                c.save(); c.translate(x + dx * o, y + dy * o); d.draw(c); c.restore()
            }
        }
        val l = layout ?: return
        val p = paint
        val style = p.style; val color = p.color; val width = p.strokeWidth; val join = p.strokeJoin
        p.style = Paint.Style.STROKE; p.strokeWidth = w; p.strokeJoin = Paint.Join.ROUND; p.color = DARK
        c.save()
        c.translate(compoundPaddingStart.toFloat(), (baseline - l.getLineBaseline(0)).toFloat())
        l.draw(c)
        c.restore()
        p.style = style; p.strokeWidth = width; p.strokeJoin = join; p.color = color
    }

    private companion object { const val DARK = 0xD9000000.toInt() }
}

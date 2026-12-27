package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import kotlin.math.floor

/**
 * Bildene av knappene i Showroom og de frittstående ikonene øverst ([HomePiece]). En knapp tegner lys og speiling utenfor plassen sin, og ligger
 * derfor i noe som ikke klipper. Da tegner Android hele skjermen på nytt for hvert steg den vokser. Her har hvert bilde en egen flate som er litt
 * større enn knappen og klippes til den, så bare den tegnes. Knappen selv står der den sto og tar imot trykk og mus. Laget er like stort som det
 * det ligger oppå, og rett over det, så rekkefølgen er den samme som før.
 */
@SuppressLint("ViewConstructor")
class FaceLayer(ctx: Context) : ViewGroup(ctx) {
    /** Så langt utenfor knappen tegnes den, også når den er helt voksen. */
    private val room = 32.dp

    inner class Face(val piece: HomePiece) : View(context) {
        override fun onDraw(c: Canvas) { c.translate(room.toFloat(), room.toFloat()); piece.paint(c) }
    }

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS; isChildrenDrawingOrderEnabled = true }

    fun put(p: HomePiece): View = Face(p).also { addView(it) }

    /** Fra venstre mot høyre, som knappene ellers ligger: en som er lagt til sist (All apps ved siden av hurtigknappene), tegnes likevel først. */
    override fun getChildDrawingOrder(n: Int, i: Int): Int { if (order.size != n) sort(); return order[i] }
    private var order = IntArray(0)
    private fun sort() { order = (0 until childCount).sortedWith(compareBy({ getChildAt(it).top }, { getChildAt(it).left })).toIntArray() }

    /** Flytter flatene dit knappene er. Bare regning når alt står. */
    private fun follow() {
        var moved = order.size != childCount
        for (i in 0 until childCount) {
            val f = getChildAt(i) as Face; val p = f.piece
            var x = 0f; var y = 0f; var v: View = p; var on = p.visibility == VISIBLE; val base = parent as? View ?: return
            while (v !== base) { x += v.left + v.translationX; y += v.top + v.translationY; v = v.parent as? View ?: return; if (v !== base && v.visibility != VISIBLE) on = false }
            val see = if (on) VISIBLE else INVISIBLE
            if (f.visibility != see) f.visibility = see
            val l = floor(x).toInt(); val t = floor(y).toInt()
            if (f.left != l - left - room || f.top != t - top - room || f.width != p.width + 2 * room || f.height != p.height + 2 * room) {
                f.layout(l - left - room, t - top - room, l - left + p.width + room, t - top + p.height + room); moved = true
            }
            if (f.translationX != x - l) f.translationX = x - l
            if (f.translationY != y - t) f.translationY = y - t
        }
        if (moved) { sort(); invalidate() }
    }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), MeasureSpec.getSize(h))
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) = follow()
    private val before = ViewTreeObserver.OnPreDrawListener { follow(); true }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); viewTreeObserver.addOnPreDrawListener(before) }
    override fun onDetachedFromWindow() { viewTreeObserver.removeOnPreDrawListener(before); super.onDetachedFromWindow() }
}

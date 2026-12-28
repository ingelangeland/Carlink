package no.carlink

import android.content.Context
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout

/** Flaten til CarLink-tastaturet: et trykk går til nærmeste tast, og tasten som blir trykket, lyser svakt ([KeyGrid]). */
internal class KeyArea(ctx: Context) : FrameLayout(ctx) {
    private class Key(val v: View, val light: (Boolean) -> Unit)
    /** Utseendet fra telefonen, eller null i den originale Classic. */
    var skin: KeySkin? = null
    /** Høyden på tastaturet. Lyset bak er ikke med på å bestemme den: da ble flaten like høy som skjermen. */
    var tall = 0
    override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, if (tall > 0) MeasureSpec.makeMeasureSpec(tall, MeasureSpec.EXACTLY) else h)
    private val keys = ArrayList<Key>(16)
    private var boxes: List<SnapLogic.Box> = emptyList()
    private var grid: KeyGrid? = null
    var words: ViewGroup? = null
    private var on = -1
    private val r = Rect()
    private val place = IntArray(2)
    private val margin = KeyGrid.MARGIN_DP.dp.toFloat()

    fun add(v: View, face: GradientDrawable, plain: Int, lit: Int) { keys += Key(v) { face.setColor(if (it) lit else plain) } }
    fun add(v: KeySkin.Key) { keys += Key(v) { v.under = it } }

    private fun box(v: View): SnapLogic.Box {
        r.set(0, 0, v.width, v.height); offsetDescendantRectToMyCoords(v, r)
        return SnapLogic.Box(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, right: Int, b: Int) {
        super.onLayout(changed, l, t, right, b)
        boxes = keys.map { box(it.v) }
        val row = (words?.parent as? View)?.let { box(it).b } ?: 0f
        grid = KeyGrid(boxes, margin, (row + (boxes.minOfOrNull { it.t } ?: row)) / 2)
        if (boxes.size == 16) skin?.place(boxes, boxes[12], margin * KeyGrid.TOP_DP / KeyGrid.MARGIN_DP, height)
        KeyLight.look()
    }

    private fun wordBoxes(): List<SnapLogic.Box> {
        val w = words ?: return emptyList(); val clip = box(w.parent as View)
        return (0 until w.childCount).map { box(w.getChildAt(it)) }.filter { it.l < clip.r && it.r > clip.l }
            .map { SnapLogic.Box(maxOf(it.l, clip.l), it.t, minOf(it.r, clip.r), it.b) }
    }

    private var dx = 0f
    private var dy = 0f
    /** Hele berøringen flyttes like langt, så et langt trykk og et drag i forslagsraden virker som før. */
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            dx = 0f; dy = 0f
            val g = grid; val some = (words?.childCount ?: 0) > 0
            val b = if (g == null) null else if (g.onWords(e.y, some)) wordBoxes().let { l -> l.getOrNull(KeyGrid.nearest(l, e.x, e.y, margin)) }
                else boxes.getOrNull(g.key(e.x, e.y, some))
            if (b != null) { val (x, y) = KeyGrid.inside(b, e.x, e.y); dx = x - e.x; dy = y - e.y }
        }
        if (dx == 0f && dy == 0f) return super.dispatchTouchEvent(e)
        val moved = MotionEvent.obtain(e); moved.offsetLocation(dx, dy)
        return try { super.dispatchTouchEvent(moved) } finally { moved.recycle() }
    }

    /** Prikken er her på skjermen (null = ikke framme). Bare tasten som slukkes og den som tennes, tegnes. */
    fun point(x: Float, y: Float, shown: Boolean) {
        val g = grid ?: return
        val i = if (!shown) -1 else { getLocationOnScreen(place); if (y < place[1] + KeyGrid.TOP_DP.dp) -1 else g.key(x - place[0], y - place[1], (words?.childCount ?: 0) > 0) }
        if (i == on) return
        keys.getOrNull(on)?.light?.invoke(false)
        keys.getOrNull(i)?.light?.invoke(true)
        on = i
    }
}

/**
 * Følger prikken mens tastaturet er framme, uten å røre musa: prikkens eget vindu sier fra når det skal tegnes. Ligger prikken i ro, tegnes
 * ingenting, og da skjer ingenting her heller. Uten tastaturet lyttes det ikke.
 */
internal object KeyLight {
    private var dot: DotView? = null
    private var area: KeyArea? = null
    private var heard: ViewTreeObserver? = null
    private val listener = ViewTreeObserver.OnPreDrawListener { look(); true }

    fun dot(d: DotView, on: Boolean) { if (on) dot = d else if (dot === d) dot = null; link() }
    fun keyboard(a: KeyArea?) { if (a !== area) area?.point(0f, 0f, false); area = a; link(); look() }

    private fun link() {
        heard?.let { if (it.isAlive) it.removeOnPreDrawListener(listener) }
        heard = if (area == null) null else dot?.viewTreeObserver?.also { it.addOnPreDrawListener(listener) }
    }
    fun look() { val a = area ?: return; val d = dot; a.point(d?.midX ?: 0f, d?.midY ?: 0f, d != null && d.alpha > 0f) }
}

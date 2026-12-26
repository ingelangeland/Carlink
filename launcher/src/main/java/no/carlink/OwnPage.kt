package no.carlink

import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Siden CarLink viser i sitt eget vindu, lest rett fra visningene (se [Places] om hvorfor). De samme reglene og de samme målene som Android bruker når
 * den svarer musa: bare det som synes og kan trykkes, klippet til det det ligger i. Bare på skjermtråden.
 */
object OwnPage {
    private var ref: java.lang.ref.WeakReference<View>? = null
    /** Vinduet til hjemmeskjermen, så lenge den finnes. */
    var root: View?
        get() = ref?.get()
        set(v) { ref = v?.let { java.lang.ref.WeakReference(it) } }
    /** Simuleringen: plassene hentes fra Android, som før. */
    var old = false
    /** Så store flater er ikke knapper for musa (settes av den). */
    var big = Long.MAX_VALUE

    private val r = RectF()
    private val seen = Rect()
    private val out = Rect()
    private val loc = IntArray(2)

    private fun shown(): View? = root?.takeIf { it.isAttachedToWindow && it.windowVisibility == View.VISIBLE }
    /** Androids nummer på vinduet. Det er nytt når musetjenesten starter på nytt, og spørres derfor hver gang. */
    fun window(): Int? {
        val v = shown() ?: return null
        val n = AccessibilityNodeInfo.obtain(v)
        return n.windowId.also { @Suppress("DEPRECATION") n.recycle() }.takeIf { it >= 0 }
    }

    /** Knappene på siden nå. Null når den ikke vises, eller har noe bare Android kan svare for. */
    fun read(window: Int?): PagePlaces? {
        val v = shown() ?: return null
        v.getLocationOnScreen(loc)
        val list = ArrayList<SnapLogic.Box>(64)
        return if (collect(v, list)) PagePlaces(window ?: return null, list) else null
    }

    /** Gir false når noe her svarer for seg selv (en nettside o.l.). */
    private fun collect(v: View, list: ArrayList<SnapLogic.Box>): Boolean {
        if (gone(v)) return true
        val button = v.isClickable || v.isLongClickable
        if (button || v is ViewGroup && v.isImportantForAccessibility) {
            if (v.accessibilityNodeProvider != null) return false
            if (!v.getGlobalVisibleRect(seen)) return true
            bounds(v)
            if (out.isEmpty) return true
            if (button && v.isImportantForAccessibility && small()) list += SnapLogic.Box(out.left.toFloat(), out.top.toFloat(), out.right.toFloat(), out.bottom.toFloat())
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) if (!collect(v.getChildAt(i), list)) return false
        return true
    }
    private fun gone(v: View) = v.visibility != View.VISIBLE || v.alpha <= 0f || v.importantForAccessibility == View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    private fun small() = out.width().toLong() * out.height() < big

    /** Plassen til [v] på skjermen, i [out], slik Android regner den ut (View.getBoundsOnScreen). */
    private fun bounds(v: View) {
        val top = root
        r.set(0f, 0f, v.width.toFloat(), v.height.toFloat())
        var c = v
        while (c !== top) {
            val m = c.matrix
            if (!m.isIdentity) m.mapRect(r)
            r.offset(c.left.toFloat(), c.top.toFloat())
            val p = c.parent as? View ?: break
            r.offset(-p.scrollX.toFloat(), -p.scrollY.toFloat())
            r.set(maxOf(r.left, 0f), maxOf(r.top, 0f), minOf(r.right, p.width.toFloat()), minOf(r.bottom, p.height.toFloat()))
            c = p
        }
        r.offset(loc[0].toFloat(), loc[1].toFloat())
        out.set(Math.round(r.left), Math.round(r.top), Math.round(r.right), Math.round(r.bottom))
    }

    /** Knappen et trykk på (x, y) treffer på siden: den øverste der. De store flatene er ikke knapper for musa, og teller ikke her heller. */
    fun hit(x: Float, y: Float): View? {
        val v = shown() ?: return null
        v.getLocationOnScreen(loc)
        val h = under(v, (x - loc[0]).toInt(), (y - loc[1]).toInt()) ?: return null
        bounds(h)
        return h.takeIf { small() }
    }
    private fun under(v: View, x: Int, y: Int): View? {
        if (gone(v)) return null
        if (v is ViewGroup) for (i in v.childCount - 1 downTo 0) under(v.getChildAt(i), x, y)?.let { return it }
        return v.takeIf { (it.isClickable || it.isLongClickable) && it.isImportantForAccessibility && it.getGlobalVisibleRect(seen) && seen.contains(x, y) }
    }
}

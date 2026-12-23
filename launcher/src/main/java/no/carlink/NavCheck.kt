package no.carlink

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.view.Gravity
import android.view.View
import android.view.View.MeasureSpec
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Bare til måling: legger ut boksen med ekte Android-tekst i mange tilfeller og ser etter kuttede linjer. */
object NavCheck {
    private fun log(s: String) = android.util.Log.i("NAVCHECK", s).let {}
    private val titles = listOf("", "0 m", "300 m", "1.2 km", "1,204 km", "Continue to the route", "Searching for GPS signal, please wait a moment")
    private val roads = listOf("", "Head east", "Turn right onto Ålgårdsveien", "Head east\ntoward Kongsveien", "At the roundabout, take the 2nd exit onto Ring 3",
        "At the roundabout, take the 2nd exit onto Ring 3 toward E18/Drammen/Kristiansand and keep right at the fork",
        "Nordlandsvegen/Trondheimsvegen/Kristiansandsvegenytterstesideveg")
    private val trips = listOf("", "1 min · 40 m · 2:46 PM ETA", "5 hr 34 min · 354 km · 7:33 PM ETA", "12 hr 45 min · 1,204 km · 11:45 PM ETA")

    class Old(ctx: Context) : LinearLayout(ctx) {
        private fun l(sp: Float, c: Int, b: Boolean) = context.label("", sp, c, b)
        val icon = ImageView(ctx); val title = l(30f, -1, true).apply { setShadowLayer(10f, 0f, 2f, 0x99000000.toInt()) }
        val text = l(17f, -1, false).apply { maxLines = 3; gravity = Gravity.CENTER; maxWidth = 380.dp }; val sub = l(14f, C.OK, true)
        init {
            orientation = VERTICAL; gravity = Gravity.CENTER; setPadding(28.dp, 22.dp, 28.dp, 22.dp); visibility = GONE
            fun lp(m: Int) = LayoutParams(-2, -2).apply { topMargin = m.dp }
            addView(icon, LayoutParams(84.dp, 84.dp)); addView(title, lp(6)); addView(text, lp(4)); addView(sub, lp(6))
        }
        fun show(n: Hub.NavInfo) { visibility = VISIBLE; icon.setImageBitmap(n.icon); icon.setColorFilter(-1); title.text = n.title; text.text = n.text; sub.text = n.sub }
    }

    /** Sier hva som er galt med en tekst, eller null. */
    private fun cut(v: TextView, parentH: Int): String? {
        if (v.text.isEmpty() || v.visibility != View.VISIBLE) return null
        val lay = v.layout ?: return "no layout"
        val lines = minOf(lay.lineCount, v.maxLines)
        val need = lay.getLineBottom(lines - 1) + v.totalPaddingTop - v.scrollY
        return if (v.height < lay.getLineBottom(lines - 1)) "height ${v.height} of ${lay.getLineBottom(lines - 1)}" else if (v.top < 0 || v.top + v.height > parentH) "outside ${v.top}+${v.height} of $parentH" else null.also { need.hashCode() }
    }

    fun run(base: Context) {
        val icon = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val was = Ui.density
        var n = 0; val bad = mutableListOf<String>(); var oldBad = 0; var oldN = 0; var ell = 0
        for (sys in listOf(240, 160)) for (f in UiScale.factors) {
            val dpi = ((if (720 * 160 / sys > 600) 230 else sys) * f).toInt()
            val ctx = base.createConfigurationContext(Configuration(base.resources.configuration).apply { densityDpi = dpi })
            Ui.density = dpi / 160f
            val room = 720 - 16.dp - 18.dp - 56.dp - (120.dp - 2 * 16.dp) - 10.dp - 14.dp
            val col = Math.round((1920 - 3 * 28.dp) * 0.375f)
            for (sign in listOf(0, 87, 142)) for (t in titles) for (r in roads) for (s in trips) for (a in listOf(icon, null)) {
                if (t.isEmpty() && r.isEmpty()) continue
                val info = Hub.NavInfo(t, r, s, a, 1); val name = "$dpi dpi sign $sign «$t» «${r.take(20)}» «${s.take(12)}» ${a != null}"
                val box = NavBoxView(ctx); box.keepRight = sign.dp; box.show(info)
                val host = FrameLayout(ctx).apply { addView(box, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START)) }
                host.measure(MeasureSpec.makeMeasureSpec(col, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(room, MeasureSpec.EXACTLY)); host.layout(0, 0, col, room); n++
                if (box.translationY < 0 || box.translationY + box.height > room) bad += "$name: box ${box.translationY}+${box.height} of $room"
                if (box.translationX < 0 || box.translationX + box.width > col - sign.dp) bad += "$name: wide"
                val tv = (0 until box.childCount).map { box.getChildAt(it) }.filterIsInstance<TextView>()
                for ((i, v) in tv.withIndex()) {
                    cut(v, box.height)?.let { bad += "$name: text $i $it" }
                    val e = v.text.isNotEmpty() && v.layout.let { l -> (0 until l.lineCount).any { l.getEllipsisCount(it) > 0 } }
                    if (e && i == 1) ell++
                    if (e && i == 2) bad += "$name: trip ends with dots"
                    if (e && i == 0 && t.length < 12) bad += "$name: distance ends with dots"
                }
                if (tv[1].text.isNotEmpty() && tv[1].top < tv[0].bottom || tv[2].text.isNotEmpty() && tv[2].top < maxOf(tv[1].bottom, tv[0].bottom)) bad += "$name: overlap"
                if (sign == 0 && a != null && t in listOf("0 m", "1.2 km") && r.isNotEmpty() && s.isNotEmpty()) {
                    val o = Old(ctx); o.show(info)
                    val h2 = FrameLayout(ctx).apply { addView(o, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)) }
                    h2.measure(MeasureSpec.makeMeasureSpec(col, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(room, MeasureSpec.EXACTLY)); h2.layout(0, 0, col, room); oldN++
                    if (listOf(o.title, o.text, o.sub).any { cut(it, o.height) != null }) oldBad++
                    if (dpi == 276 && t == "0 m" && r == "Head east" && s.startsWith("5 hr")) log("old box, the case from the car: ${o.width}x${o.height}, last line ${o.sub.height} of ${o.sub.layout.height}")
                }
                if (dpi == 276 && sign == 0 && t == "0 m" && r == "Head east" && s.startsWith("5 hr") && a != null) log("new box, the case from the car: ${box.width}x${box.height} at ${box.translationX},${box.translationY} arrow ${box.getChildAt(0).height} distance ${tv[0].textSize} lines ${tv.map { it.lineCount }}")
            }
        }
        Ui.density = was
        log("new box: $n cases, ${bad.size} faults, road text ended with dots in $ell"); bad.take(12).forEach { log("FAULT $it") }
        log("old box: $oldN cases, $oldBad with a cut line")
        // Kostnad: å lage boksen ved oppstart, første visning, og én oppdatering
        fun med(k: Int, f: () -> Unit) = LongArray(k) { val t = System.nanoTime(); f(); System.nanoTime() - t }.sorted()[k / 2] / 1000
        val a = Hub.NavInfo("300 m", roads[4], trips[2], icon, 1); val b = a.copy(title = "290 m")
        val w = MeasureSpec.makeMeasureSpec(666, MeasureSpec.AT_MOST); val h = MeasureSpec.makeMeasureSpec(372, MeasureSpec.AT_MOST)
        repeat(3) {
            val mo = med(200) { Old(base) }; val mn = med(200) { NavBoxView(base) }
            val o = Old(base); val x = NavBoxView(base); var i = 0
            val uo = med(300) { o.show(if (i++ % 2 == 0) a else b); o.measure(w, h); o.layout(0, 0, o.measuredWidth, o.measuredHeight) }
            val un = med(300) { x.show(if (i++ % 2 == 0) a else b); x.measure(w, h); x.layout(0, 0, x.measuredWidth, x.measuredHeight) }
            log("cost in µs: made at start-up old $mo new $mn · one update old $uo new $un")
        }
        log("done")
    }
}

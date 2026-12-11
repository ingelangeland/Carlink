package no.carlink.diagnose

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Bilens 12 V-batteri: en enkel vurdering, tall og grafer av spenningen CarLink har lagret. */
class Battery(ctx: Context, private val demo: Boolean = false) : Section(ctx, "Battery") {
    private enum class Period(val label: String, val days: Int) { DRIVE("Last drive", 0), WEEK("7 days", 7), MONTH("30 days", 30), YEAR("1 year", 365) }
    private var period = Period.DRIVE

    override fun collect(): Any {
        val now = System.currentTimeMillis() / 1000
        return BatteryLogic.analyse(if (demo) demoData(now) else BatteryLogic.parse(CarLinkData.battery()), now)
    }

    private fun v(tenths: Int?) = tenths?.let { BatteryLogic.volts(it.toDouble()) } ?: "–"
    private fun v(tenths: Double?) = tenths?.let { BatteryLogic.volts(it) } ?: "–"
    private fun color(l: BatteryLogic.Level) = when (l) { BatteryLogic.Level.GOOD -> C.OK; BatteryLogic.Level.WATCH -> C.WARN; BatteryLogic.Level.WEAK -> C.BAD; else -> C.DIM }
    private fun time(t: Long, f: String) = SimpleDateFormat(f, Locale.US).format(Date(t * 1000))
    private fun ago(min: Long?) = when { min == null -> "–"; min < 60 -> "$min min"; min < 48 * 60 -> "${min / 60} h"; else -> "${min / 1440} days" }

    override fun render(d: Any) {
        d as BatteryLogic.Result
        if (demo) body.add(ctx.label("DEMO – invented numbers", 14f, C.WARN, true), top = 6.dp)
        if (d.readings.isEmpty()) {
            cardOf("No measurements yet", "CarLink starts saving the battery voltage from version 1.0.195. Drive a little and look here again." to C.DIM)
            help(); return
        }
        // Vurderingen
        val card = ctx.card()
        val r = ctx.hrow()
        r.add(View(ctx).apply { background = rounded(color(d.verdict.level), 12) }, 24.dp, 24.dp, right = 16.dp)
        r.add(ctx.label(d.verdict.title, 26f, C.TEXT, true), LinearLayout.LayoutParams.WRAP_CONTENT)
        card.add(r)
        card.add(ctx.label(d.verdict.why, 16f, C.DIM).apply { setLineSpacing(0f, 1.15f) }, top = 8.dp)
        body.add(card, top = 14.dp)

        // Tre store tall
        val last = d.readings.last()
        val fresh = System.currentTimeMillis() / 1000 - last.t < 120
        val tiles = ctx.hrow().apply { gravity = Gravity.TOP }
        tiles.add(tile(if (fresh) "Now" else "Last measured", v(last.v), (if (last.v >= BatteryLogic.CHARGING) "charging" else "on battery") + if (fresh) "" else " · " + time(last.t, "d MMM HH:mm"), C.TEXT),
            0, LinearLayout.LayoutParams.MATCH_PARENT, 1f, right = 14.dp)
        tiles.add(tile("After parking", v(d.restMedian), if (d.restMedian == null) "no measurement yet" else "typical, last 30 days", color(d.verdict.level)),
            0, LinearLayout.LayoutParams.MATCH_PARENT, 1f, right = 14.dp)
        tiles.add(tile("While charging", v(d.chargeMedian), d.charging.title.lowercase(Locale.US) + " · last 14 days", color(d.charging.level)), 0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        body.add(tiles, top = 14.dp)

        // Graf 1: etter parkering
        val g1 = ctx.card()
        g1.add(ctx.label("After parking – is the battery holding its charge?", 18f, C.TEXT, true))
        g1.add(ctx.label("One dot each time the car has been parked 3 hours or more. Dots that slowly sink over weeks mean the battery is getting weaker.", 14f, C.DIM), top = 4.dp)
        if (d.rests.isEmpty()) g1.add(ctx.label("No dots yet. Tip: now and then, switch the car on without READY (don't press the brake) and wait 30 seconds.", 15f, C.WARN), top = 12.dp)
        else g1.add(RestGraph(ctx, d.rests.map { it.t to it.first }), h = 230.dp, top = 12.dp)
        body.add(g1, top = 14.dp)

        // Graf 2: spenningen over tid
        val g2 = ctx.card()
        val head = ctx.hrow()
        head.add(ctx.label("Voltage", 18f, C.TEXT, true), 0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        Period.entries.forEach { p ->
            head.add(ctx.button(p.label, if (p == period) 0x664FC3F7 else 0x2EFFFFFF) { period = p; redraw() }, LinearLayout.LayoutParams.WRAP_CONTENT, right = 8.dp)
        }
        g2.add(head)
        val now = System.currentTimeMillis() / 1000
        if (period == Period.DRIVE) {
            val s = d.starts.last()
            g2.add(ctx.label("${time(s.t, "d MMM HH:mm")}–${time(s.end, "HH:mm")} · parked ${ago(s.parkedMin)} before · ${v(s.low)} to ${v(s.high)}", 14f, C.DIM), top = 4.dp)
            g2.add(VoltGraph(ctx, s.readings.map { it.t to it.v }, emptyList()), h = 240.dp, top = 12.dp)
        } else {
            val off = TimeZone.getDefault().getOffset(now * 1000) / 1000L
            val days = BatteryLogic.perDay(d.readings.filter { now - it.t < period.days * 86_400L }, off)
            g2.add(ctx.label("One bar per day: lowest to highest, the dot is the average.", 14f, C.DIM), top = 4.dp)
            g2.add(VoltGraph(ctx, emptyList(), days), h = 240.dp, top = 12.dp)
        }
        body.add(g2, top = 14.dp)

        // De siste startene
        val t = ctx.card()
        t.add(ctx.label("Last starts", 18f, C.TEXT, true))
        row(t, "When", "Parked", "First", "Lowest", "Highest", C.DIM)
        d.starts.takeLast(8).reversed().forEach { s ->
            row(t, time(s.t, "d MMM HH:mm"), ago(s.parkedMin), v(s.first) + if (s.first >= BatteryLogic.CHARGING) " (charging)" else "", v(s.low), v(s.high),
                if (!s.resting) C.TEXT else color(BatteryLogic.verdict(BatteryLogic.NEEDED, s.first.toDouble(), null).level))
        }
        d.lowest30?.let { t.add(ctx.label("Lowest the last 30 days: ${v(it.v)}, ${time(it.t, "d MMM HH:mm")}", 14f, C.DIM), top = 12.dp) }
        body.add(t, top = 14.dp)
        help()
    }

    private fun help() {
        val c = cardOf("How to read this",
            "12.5 V or more after parking: well charged" to C.OK, "12.2–12.4 V: keep an eye on it" to C.WARN, "Below 12.2 V: weak – charge or test it" to C.BAD,
            "13.2 V or more means the hybrid system is charging it; that says little about the battery itself." to C.DIM,
            "This is the small 12 V battery, not the hybrid battery. The numbers show how charged it is and which way it is going. Only a battery tester shows its real health." to C.DIM)
        (c.layoutParams as LinearLayout.LayoutParams).bottomMargin = 10.dp
    }

    private fun tile(title: String, value: String, sub: String, col: Int): LinearLayout = ctx.card().apply {
        add(ctx.label(title, 15f, C.DIM)); add(ctx.label(value, 34f, col, true), top = 2.dp); add(ctx.label(sub, 14f, C.DIM), top = 2.dp)
    }

    private fun row(t: LinearLayout, a: String, b: String, c: String, d: String, e: String, col: Int) {
        val r = ctx.hrow()
        listOf(a to 1.3f, b to 0.8f, c to 1.3f, d to 0.8f, e to 0.8f).forEachIndexed { i, (x, w) ->
            r.add(ctx.label(x, 15f, if (i == 2 || col == C.DIM) col else C.TEXT, i == 2 && col != C.DIM), 0, LinearLayout.LayoutParams.WRAP_CONTENT, w)
        }
        t.add(r, top = 8.dp)
    }

    private fun redraw() { val d = data as? BatteryLogic.Result ?: return; body.removeAllViews(); header(); render(d) }

    override fun report(d: Any): String {
        d as BatteryLogic.Result
        if (d.readings.isEmpty()) return "No battery measurements yet"
        return "${d.verdict.title}: ${d.verdict.why}\nAfter parking ${v(d.restMedian)} (${d.rests.size} measurements) · charging ${v(d.chargeMedian)} (${d.charging.title}) · trend ${d.trend?.let { "%.1f V".format(Locale.US, it / 10) } ?: "–"} · ${d.readings.size} readings\n" +
            d.starts.takeLast(12).reversed().joinToString("\n") { s -> "  ${time(s.t, "yyyy-MM-dd HH:mm")} parked ${ago(s.parkedMin)}: first readings ${s.readings.take(6).joinToString(" ") { "%.1f".format(Locale.US, it.v / 10.0) }} (${s.readings.take(6).map { it.t - s.t }.joinToString("/")} s) · low ${v(s.low)} high ${v(s.high)}" }
    }

    /** Oppdiktede tall til simuleringen. */
    private fun demoData(now: Long): List<BatteryLogic.Reading> {
        val rnd = java.util.Random(7); val out = ArrayList<BatteryLogic.Reading>()
        for (d in 75 downTo 0) for (h in intArrayOf(7, 16)) {
            if (rnd.nextInt(5) == 0) continue
            val start = now - d * 86_400L - (now % 86_400L) + h * 3600L + rnd.nextInt(1800)
            if (start > now - 1500) continue
            val rest = 128 - (75 - d) / 25 - rnd.nextInt(2) - (if (h == 7) 1 else 0)
            var t = start
            if (rnd.nextInt(3) > 0) repeat(3) { out += BatteryLogic.Reading(t, rest - it / 2); t += 20 }
            repeat(70) { out += BatteryLogic.Reading(t, 141 - minOf(3, it / 12) + rnd.nextInt(2)); t += 20 }
        }
        return out
    }
}

/** Felles for grafene: rutenett, volt på venstre side og tid nederst. */
@SuppressLint("ViewConstructor")
private abstract class Graph(ctx: Context) : View(ctx) {
    protected val p = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.DIM; textSize = 13f * resources.displayMetrics.scaledDensity }
    protected var lo = 115f; protected var hi = 150f
    protected var t0 = 0L; protected var t1 = 1L
    private val l get() = 56.dp.toFloat(); private val r get() = width - 10.dp.toFloat()
    private val top get() = 8.dp.toFloat(); private val bot get() = height - 26.dp.toFloat()
    protected fun x(t: Long) = l + (r - l) * ((t - t0).toFloat() / (t1 - t0).coerceAtLeast(1))
    protected fun y(v: Float) = bot - (bot - top) * ((v - lo) / (hi - lo))

    protected fun band(c: Canvas, from: Float, to: Float, col: Int) {
        p.style = Paint.Style.FILL; p.color = col
        c.drawRect(l, y(to.coerceIn(lo, hi)), r, y(from.coerceIn(lo, hi)), p)
    }

    protected fun grid(c: Canvas, step: Int, fmt: String) {
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.dp.toFloat(); p.color = 0x22FFFFFF; p.pathEffect = null
        var v = (Math.ceil(lo / step.toDouble()) * step).toInt()
        while (v <= hi) {
            c.drawLine(l, y(v.toFloat()), r, y(v.toFloat()), p)
            c.drawText(String.format(Locale.US, "%.1f V", v / 10f), 0f, y(v.toFloat()) + txt.textSize / 3, txt)
            v += step
        }
        val f = SimpleDateFormat(fmt, Locale.US); val n = 5
        for (i in 0..n) {
            val t = t0 + (t1 - t0) * i / n
            val s = f.format(Date(t * 1000)); val w = txt.measureText(s)
            c.drawText(s, (x(t) - w / 2).coerceIn(l, r - w), height - 6.dp.toFloat(), txt)
        }
    }

    protected fun chargingLine(c: Canvas) {
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f.let { it * resources.displayMetrics.density }; p.color = 0x884FC3F7.toInt()
        p.pathEffect = DashPathEffect(floatArrayOf(8.dp.toFloat(), 6.dp.toFloat()), 0f)
        val yy = y(BatteryLogic.CHARGING.toFloat()); c.drawLine(l, yy, r, yy, p); p.pathEffect = null
        val s = "charging above this"; val old = txt.color; txt.color = 0xCC4FC3F7.toInt(); c.drawText(s, r - txt.measureText(s), yy - 4.dp, txt); txt.color = old
    }
}

/** Hvilespenningen etter parkering: én prikk per gang, på grønt/gult/rødt felt, med en jevn linje gjennom. */
private class RestGraph(ctx: Context, private val pts: List<Pair<Long, Int>>) : Graph(ctx) {
    init {
        t0 = pts.first().first; t1 = pts.last().first
        if (t1 - t0 < 7 * 86_400L) t0 = t1 - 7 * 86_400L
        lo = minOf(118f, pts.minOf { it.second } - 2f); hi = maxOf(131f, pts.maxOf { it.second } + 2f)
    }

    override fun onDraw(c: Canvas) {
        band(c, BatteryLogic.GOOD_FROM.toFloat(), hi, 0x264CD964); band(c, BatteryLogic.WATCH_FROM.toFloat(), BatteryLogic.GOOD_FROM.toFloat(), 0x26FFC83D); band(c, lo, BatteryLogic.WATCH_FROM.toFloat(), 0x26FF5A52)
        grid(c, 2, "d MMM")
        // Glattet linje (snittet av fem og fem)
        if (pts.size >= 3) {
            val path = Path()
            pts.indices.forEach { i ->
                val w = pts.subList(maxOf(0, i - 2), minOf(pts.size, i + 3))
                val yy = y(w.map { it.second }.average().toFloat()); if (i == 0) path.moveTo(x(pts[i].first), yy) else path.lineTo(x(pts[i].first), yy)
            }
            p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f * resources.displayMetrics.density; p.color = 0xCCFFFFFF.toInt(); c.drawPath(path, p)
        }
        p.style = Paint.Style.FILL
        for ((t, v) in pts) {
            p.color = when { v >= BatteryLogic.GOOD_FROM -> C.OK; v >= BatteryLogic.WATCH_FROM -> C.WARN; else -> C.BAD }
            c.drawCircle(x(t), y(v.toFloat()), 5.dp.toFloat(), p)
        }
    }
}

/** Spenningen: en linje gjennom én kjøretur ([line]), eller en stolpe per døgn ([days]). */
private class VoltGraph(ctx: Context, private val line: List<Pair<Long, Int>>, private val days: List<Pair<Long, Triple<Int, Double, Int>>>) : Graph(ctx) {
    private val day = 86_400L
    init {
        if (line.isNotEmpty()) { t0 = line.first().first; t1 = maxOf(line.last().first, t0 + 60) }
        else if (days.isNotEmpty()) { t0 = days.first().first; t1 = maxOf(days.last().first + day, t0 + 7 * day) }
        val low = (line.map { it.second } + days.map { it.second.first }).minOrNull() ?: 120
        val high = (line.map { it.second } + days.map { it.second.third }).maxOrNull() ?: 145
        lo = minOf(118f, low - 3f); hi = maxOf(146f, high + 3f)
    }

    override fun onDraw(c: Canvas) {
        grid(c, 5, if (line.isNotEmpty()) "HH:mm" else "d MMM")
        chargingLine(c)
        if (line.isEmpty() && days.isEmpty()) { c.drawText("No measurements in this period", width / 2f - 100.dp, height / 2f, txt); return }
        if (line.isNotEmpty()) {
            val path = Path()
            line.forEachIndexed { i, (t, v) -> if (i == 0) path.moveTo(x(t), y(v.toFloat())) else path.lineTo(x(t), y(v.toFloat())) }
            p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.ROUND; p.strokeWidth = 3f * resources.displayMetrics.density; p.color = C.ACCENT; c.drawPath(path, p)
            if (line.size == 1) { p.style = Paint.Style.FILL; c.drawCircle(x(line[0].first), y(line[0].second.toFloat()), 5.dp.toFloat(), p) }
            return
        }
        val w = ((x(t0 + day) - x(t0)) * 0.55f).coerceIn(2f, 22.dp.toFloat())
        for ((t, v) in days) {
            val cx = x(t + day / 2)
            p.style = Paint.Style.FILL; p.color = 0x884FC3F7.toInt()
            c.drawRoundRect(cx - w / 2, y(v.third.toFloat() + .3f), cx + w / 2, y(v.first - .3f), w / 3, w / 3, p)
            p.color = Color.WHITE; c.drawCircle(cx, y(v.second.toFloat()), (w / 4).coerceIn(2f, 4.dp.toFloat()), p)
        }
    }
}

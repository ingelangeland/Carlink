package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.ColorDrawable
import android.text.Layout
import android.text.StaticLayout
import android.view.View
import android.widget.SeekBar
import androidx.core.graphics.ColorUtils
import no.carlink.Showroom.widest
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Innstillingene på en side i Showroom-menyen: to kolonner uten rammer, med en tynn lysstrek under hver. Høyden følger teksten, så ingenting
 * kuttes når skriften er stor. Et flervalg er en rolig rad med det valgte til høyre; [choose] åpner valgene. [f] = tekststørrelsen (1 = som tegnet).
 * [wide] = bredden på innholdet, som begynner i x = 36 på flaten; [one] = bare én kolonne.
 * Listen begynner [top] nede på skjermen og dekker hele høyden. Hver rad er tegnet for seg ([Face]), så en rad på vei ut av skjermen kan tones
 * uten at noe tegnes på nytt mens listen rulles.
 */
@SuppressLint("ViewConstructor")
class ShowroomCards(ctx: Context, private val color: Int, private val f: Float, private val top: Float, private val wide: Float, private val one: Boolean, private val choose: (ShowPage.Card, ShowPage.Choice) -> Unit) : HotPane(ctx) {
    companion object {
        private const val GAP_X = 18f
        /** Så mye plass har raden rundt seg til lyset og det som vokser. */
        private const val ROUND = 36f
        private const val L = 32f; private const val R = 28f; private const val PAD = 10f; private const val MARK = 34f; private const val MID = 22f
        private const val SW = 92f; private const val SH = 50f
    }

    private val col = if (one) wide else (wide - GAP_X) / 2

    private inner class Card(val c: ShowPage.Card, val x: Float, val w: Float) {
        var y = 0f
        var face: Face? = null
        val dim = if (c.off) 0.5f else 1f
        val title: StaticLayout
        val text: StaticLayout?
        var h = 0f
        /** Der lysstreken under går. */
        var line = 0f
        var textY = 0f
        var hot: Hot? = null
        /** Det som er valgt, til høyre i raden. */
        var value: StaticLayout? = null
        var less: Hot? = null; var more: Hot? = null
        val minus = RectF(); val plus = RectF(); val track = RectF()
        var bar: SeekBar? = null
        /** Den samme raden før siden ble hentet på nytt. */
        var old: Card? = null
        val hots get() = listOfNotNull(hot, less, more)
        private val titlePaint = Showroom.text(30f * f, Showroom.alpha(Showroom.WHITE, dim))
        private val textPaint = Showroom.text(19.5f * f, Showroom.alpha(Showroom.SUB, dim), Showroom.plain)

        init {
            val k = c.kind
            if (k is ShowPage.Choice) k.shown?.let { v ->
                val p = Showroom.text(30f * f, Showroom.alpha(ColorUtils.blendARGB(Showroom.WHITE, color, 0.55f), dim))
                value = Showroom.layout(v, p, min(ceil(p.measureText(v)) + 1f, (w - L - R) * 0.46f), align = Layout.Alignment.ALIGN_OPPOSITE)
            }
            val inner = w - L - R - when (k) { is ShowPage.Choice -> (value?.let { it.width + 20f } ?: 0f) + MARK * f + 30f; is ShowPage.Switch -> SW + MID; is ShowPage.Go -> 20f * f + MID; else -> 0f }
            if (k is ShowPage.Note) { titlePaint.typeface = Showroom.plain; titlePaint.textSize = 21f * f; titlePaint.color = k.color }
            title = Showroom.layout(c.title, titlePaint, inner, if (k is ShowPage.Note) 1.3f else 0f)
            text = c.text?.takeIf { it.isNotBlank() }?.let { Showroom.layout(it, textPaint, inner, 1.25f) }
        }
        val textH get() = title.height + (text?.let { it.height + 2f } ?: 0f)
    }

    /** Det som synes av én rad. */
    private inner class Face(d: Card) : View(context) {
        var d = d
            set(v) { field = v; around(); invalidate() }
        val box = RectF()
        private fun around() = box.set(d.x - ROUND, d.y - ROUND, d.x + d.w + ROUND, d.y + d.h + ROUND)
        init { around() }
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        /** Bryteren og glideren har noe oppå noe annet, og må tones som ett bilde. Tekst kan tones som den er. */
        override fun hasOverlappingRendering() = d.c.kind is ShowPage.Switch || d.c.kind is ShowPage.Slide
        override fun onDraw(c: Canvas) { turn(this, d.hot, d.less, d.more); c.scale(k, k); c.translate(-box.left, -box.top); paint(c, d) }
    }

    private var cards: List<Card> = emptyList()
    private var tall = 0f
    private val stepText = Showroom.text(42f * f)
    private val percent = Showroom.text(38f * f)
    private val arrow = Showroom.text(46f * f, color)
    private val chipH = 78f * max(1f, f)

    /**
     * Er [b] den samme raden som [a]? Samme plass i listen og samme slag, og enten samme navn, eller den eneste som har fått et nytt
     * («Update to version …» blir til «Installing …»).
     */
    private fun same(a: Card, b: Card, renamed: Boolean) =
        a.x == b.x && a.w == b.w && a.c.off == b.c.off && a.c.kind.javaClass == b.c.kind.javaClass && (a.c.title == b.c.title || renamed)

    /** Rader som er de samme som før, blir stående og får bare nytt innhold: ellers blinket lyset og størrelsen på den musa står på. */
    fun set(list: List<ShowPage.Card>) {
        val before = cards
        val rows = ArrayList<List<Card>>(); var i = 0
        while (i < list.size) {
            if (list[i].kind is ShowPage.Note) { rows += listOf(Card(list[i], 36f, wide)); i++; continue }
            val b = list.getOrNull(i + 1)?.takeIf { !one && it.kind !is ShowPage.Note && !it.first }
            rows += listOfNotNull(Card(list[i], 36f, col), b?.let { Card(it, 36f + col + GAP_X, col) })
            i += if (b == null) 1 else 2
        }
        val now = rows.flatten()
        val renamed = before.size == now.size && now.indices.count { before[it].c.title != now[it].c.title } == 1
        now.forEachIndexed { n, c -> c.old = before.getOrNull(n)?.takeIf { same(it, c, renamed) } }
        val stay = now.mapNotNull { it.old }
        clearHots(stay.flatMap { it.hots })
        for (c in before) if (c !in stay) { c.bar?.let { removeView(it) }; removeView(c.face) }
        val plan = MenuList.place(rows.map { r -> r.map { item(it) } }, top, Showroom.H)
        rows.forEachIndexed { n, r -> r.forEachIndexed { m, c -> put(c, plan.y[n], plan.tall[n][m]); c.line = c.y + c.h + MenuList.line((plan.y.getOrNull(n + 1) ?: Float.MAX_VALUE) - c.y - c.h); c.face = c.old?.face?.also { it.d = c } ?: Face(c).also { addView(it) }; c.old = null } }
        // Samme rekkefølge på flaten som når alt er nytt
        if (stay.isNotEmpty() && (stay.size < now.size || stay.size < before.size)) for (c in now) { c.hots.forEach { it.bringToFront() }; c.bar?.bringToFront(); c.face?.bringToFront() }
        cards = now; tall = plan.end
        clear()
        requestLayout(); invalidate()
    }

    /** Hvor langt listen er rullet. Radene som er delvis utenfor skjermen, tones. */
    var scrolled = 0f
        set(v) { if (field != v) { field = v; clear() } }
    private fun clear() = cards.forEach { c -> c.face?.alpha = MenuList.clear(c.y, c.y + c.h, scrolled, Showroom.H) }

    // Flaten selv tegner ingenting: da ville hele siden, og fargen bak den, blitt laget på nytt hver gang musa går over en rad
    init { setWillNotDraw(true) }
    override fun woken(h: Hot) { cards.firstOrNull { it.hot === h || it.less === h || it.more === h }?.face?.invalidate() }

    /** ⇄ i raden: to piler, hver sin vei. */
    private val both = Path().apply {
        moveTo(3f, 8f); lineTo(20f, 8f); moveTo(15.5f, 3.5f); lineTo(20f, 8f); lineTo(15.5f, 12.5f)
        moveTo(21f, 16f); lineTo(4f, 16f); moveTo(8.5f, 11.5f); lineTo(4f, 16f); lineTo(8.5f, 20.5f)
    }
    private val swap = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.2f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private fun swaps(k: ShowPage.Choice) = k.swaps

    /** Høyden raden vil ha. */
    private fun item(d: Card): MenuList.Item = d.run {
        val name = title.height.toFloat()
        when (c.kind) {
            is ShowPage.Note -> MenuList.Item(textH + 2 * PAD, textH + 2 * PAD, textH, name, PAD)
            is ShowPage.Slide -> { val need = PAD + textH + MID + chipH + PAD; val h = max(206f, need); MenuList.Item(h, h, textH, name, PAD + (h - need) / 4) }
            else -> { val inside = max(textH, value?.height?.toFloat() ?: 0f); MenuList.Item(max(118f, inside + 2 * PAD + 8f), inside, textH, name) }
        }
    }

    private fun button(old: Hot?, name: String, l: Float, t: Float, r: Float, b: Float, click: () -> Unit) =
        if (old != null) keep(old, name, l, t, r, b, click) else hot(name, l, t, r, b, click = click)

    private fun put(d: Card, y: Float, h: Float) = d.run {
        this.y = y; this.h = h; textY = item(d).textAt(h)
        when (val k = c.kind) {
            is ShowPage.Note -> Unit
            is ShowPage.Switch, is ShowPage.Go, is ShowPage.Choice -> {
                if (!c.off) hot = button(old?.hot, c.title, x, y, x + w, y + h) {
                    when {
                        k is ShowPage.Switch -> k.flip()
                        k is ShowPage.Go -> k.run()
                        k is ShowPage.Choice && swaps(k) -> k.pick(PickState.other(k.selected))
                        k is ShowPage.Choice -> choose(c, k)
                    }
                }
            }
            is ShowPage.Slide -> {
                val t = y + h - textY - chipH
                // Minst like stor trykkflate som − og + har i Classic
                val pm = max(100f, 64f * dpPoint)
                minus.set(x + L, t, x + L + pm, t + chipH)
                val end = x + w - R - percent.measureText("100 %") - 26f
                plus.set(end - pm, t, end, t + chipH)
                track.set(minus.right + 26f, t, plus.left - 26f, t + chipH)
                if (!c.off) {
                    val grow = max(0f, 48f * dpPoint - chipH) / 2
                    less = button(old?.less, "${c.title}: less", minus.left, t - grow, minus.right, t + chipH + grow) { step(this, -k.step) }
                    more = button(old?.more, "${c.title}: more", plus.left, t - grow, plus.right, t + chipH + grow) { step(this, k.step) }
                    bar = (old?.bar ?: SeekBar(context).apply {
                        // Bare fingeren: selve glideren tegnes av flaten
                        progressDrawable = ColorDrawable(0); thumb = null; background = null; setPadding(0, 0, 0, 0)
                        this@ShowroomCards.addView(this)
                    }).apply {
                        setOnSeekBarChangeListener(null)          // den gamle skal ikke få de nye verdiene
                        max = k.max / k.step; progress = k.value / k.step; contentDescription = c.title
                        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                            override fun onStartTrackingTouch(s: SeekBar) {}
                            override fun onStopTrackingTouch(s: SeekBar) {}
                            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                                if (p * k.step == k.value) return
                                k.value = p * k.step; k.set(k.value); face?.invalidate()
                            }
                        })
                    }
                }
            }
        }
    }

    /** 1 dp i punkter på tegningen (bilskjermen: 230 dpi × tekststørrelsen). */
    private val dpPoint get() = Ui.density / Showroom.scale(resources.displayMetrics.widthPixels, max(resources.displayMetrics.heightPixels, 1))

    private fun step(c: Card, by: Int) { val s = c.c.kind as ShowPage.Slide; c.bar?.progress = (s.value + by).coerceIn(0, s.max) / s.step }

    override fun placeOthers() = cards.forEach { c -> c.bar?.let { place(it, c.track) }; c.face?.let { place(it, it.box) } }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), ceil(tall * k).toInt())

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    /** Radene tegner seg selv ([Face]). */
    override fun paint(c: Canvas) = Unit
    private fun paint(c: Canvas, d: Card) {
        val kind = d.c.kind
        val h = d.hot?.eased ?: 0f
        // Navnet vokser litt og lyser; forklaringen står stille
        c.save()
        c.translate(d.x + L, d.y + d.textY)
        val wide = d.title.widest(); val grow = 1 + min(0.08f, 20f / max(wide, 1f)) * h
        c.save(); c.scale(grow, grow, 0f, d.title.height / 2f)
        Showroom.halo(c, d.title, 0f, 0f, color, 0.85f * min(h, 1f))
        d.title.draw(c); c.restore()
        d.text?.let { c.translate(0f, d.title.height + 2f); it.draw(c) }
        c.restore()
        when (kind) {
            is ShowPage.Switch -> switch(c, d.x + d.w - R - SW, d.y + d.h / 2, kind.on, d.dim)
            is ShowPage.Go -> c.drawText("›", d.x + d.w - R - arrow.measureText("›"), d.y + d.h / 2 + 46f * f * 0.24f, arrow)
            is ShowPage.Choice -> {
                val x = d.x + d.w - R; val y = d.y + d.h / 2
                d.value?.let { v -> c.save(); c.translate(x - MARK * f - 20f - v.width, y - v.height / 2f); v.draw(c); c.restore() }
                arrow.alpha = (255 * d.dim).toInt()
                if (swaps(kind)) { swap.color = arrow.color; c.save(); c.translate(x - MARK * f, y - MARK * f / 2); c.scale(MARK * f / 24f, MARK * f / 24f); c.drawPath(both, swap); c.restore() }
                else c.drawText("›", x - arrow.measureText("›"), y + 46f * f * 0.24f, arrow)
                arrow.alpha = 255
            }
            is ShowPage.Slide -> {
                if (d.dim < 1f) c.saveLayerAlpha(d.x, d.y - 10f, d.x + d.w, d.y + d.h + 10f, 128)
                Showroom.button(c, d.minus, "−", stepText, false, color, d.less?.eased ?: 0f)
                Showroom.button(c, d.plus, "+", stepText, false, color, d.more?.eased ?: 0f)
                slider(c, d.track, kind.value / kind.max.toFloat())
                val t = "${kind.value} %"
                c.drawText(t, d.x + d.w - R - percent.measureText(t), d.track.centerY() - (percent.ascent() + percent.descent()) / 2, percent)
                if (d.dim < 1f) c.restore()
            }
            is ShowPage.Note -> Unit
        }
        if (kind !is ShowPage.Note) Showroom.underLine(c, d.x, d.line, d.x + d.w)
    }

    private fun switch(c: Canvas, x: Float, cy: Float, on: Boolean, dim: Float) {
        box.set(x, cy - SH / 2, x + SW, cy + SH / 2)
        if (on) Showroom.halo(c, box, SH / 2, 20f, color, 0.45f * dim)
        p.shader = null
        p.color = Showroom.alpha(if (on) Showroom.mix(color, 0.72f) else Showroom.TRACK, dim); c.drawRoundRect(box, SH / 2, SH / 2, p)
        p.color = Showroom.alpha(if (on) Showroom.WHITE else 0xFFA7AFBF.toInt(), dim)
        c.drawCircle(if (on) x + SW - 25f else x + 25f, cy, 20f, p)
    }

    private fun slider(c: Canvas, t: RectF, share: Float) {
        val y = t.centerY(); val x = t.left + t.width() * share
        p.shader = null; p.color = Showroom.TRACK
        box.set(t.left, y - 6, t.right, y + 6); c.drawRoundRect(box, 6f, 6f, p)
        if (share > 0f) {
            box.right = max(x, t.left + 12f)
            p.color = Showroom.WHITE
            p.shader = LinearGradient(t.left, 0f, box.right, 0f, Showroom.alpha(color, 0.4f), color, Shader.TileMode.CLAMP)
            c.drawRoundRect(box, 6f, 6f, p); p.shader = null
        }
        Showroom.spot(c, x, y, 46f, 46f, color, 0.95f)
        p.color = Showroom.WHITE; c.drawCircle(x, y, 20f, p)
    }
}

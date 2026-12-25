package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.view.View
import androidx.core.content.res.ResourcesCompat
import no.carlink.Showroom.base

/**
 * «What is wrong?» i Showroom: det samme innholdet på de samme plassene som i Classic, med svevende ikoner. Hva trykkene gjør, og når vinduet
 * lukkes, bestemmer [MarkWindow]. Som der er alle mål punkter på 1920 × 720 ganget med [px], uten tekststørrelsen fra Settings.
 */
@SuppressLint("ViewConstructor")
class ShowroomMark(ctx: Context, px: Float, private val s: MarkSession, drawable: (MarkIcon) -> Int, pick: (MarkFunction) -> Unit,
                   choose: (MarkOption) -> Unit, back: () -> Unit, close: () -> Unit) : HotPane(ctx) {
    companion object {
        fun color(f: MarkFunction) = when (f.icon) {
            MarkIcon.MUSIC -> Showroom.PINK; MarkIcon.MOUSE -> Showroom.BLUE; MarkIcon.LINK -> Showroom.TEAL; MarkIcon.PHONE -> Showroom.LIME
            MarkIcon.NAV -> Showroom.ORANGE; MarkIcon.SCREEN -> Showroom.VIOLET; MarkIcon.OTHER -> Showroom.SILVER; else -> Showroom.WHITE
        }
    }

    private inner class Tile(val name: String, val pic: Showroom.Pic?, val limit: Boolean, val color: Int, val hot: Hot, val box: RectF) { val line = Showroom.line(name, label) }

    private val f = s.function
    private val tint = f?.let { color(it) } ?: Showroom.WHITE
    private val tiles = ArrayList<Tile>()
    private val icon = f?.let { fn -> make(drawable(fn.icon), 100f, if (fn.icon == MarkIcon.SPEED) null else tint, false) }
    private val check = make(drawable(MarkIcon.CHECK), 36f, Showroom.GREEN, false)
    private val closeBox = RectF(1664f, 12f, 1884f, 144f); private val backBox = RectF(36f, 12f, 256f, 144f)
    private val closeHot = hot("Close", closeBox) { close() }
    private val backHot = f?.let { hot("Back", backBox) { back() } }
    private val title = Showroom.text(60f); private val saved = Showroom.text(37f, Showroom.GREEN); private val key = Showroom.text(42f)
    private val label = Showroom.text(48f); private val note = Showroom.text(26f, 0xFFFFD27A.toInt())

    init {
        k = px
        if (f == null) MarkRules.functions.forEachIndexed { i, fn ->
            val b = at(36f + i % 4 * 467f, if (i < 4) 172f else 444f, 447f, 252f)
            // Fartsskiltet har sine egne farger
            tiles += Tile(fn.name, if (fn.icon == MarkIcon.SPEED) make(drawable(fn.icon), 126f, null) else make(drawable(fn.icon), 140f, color(fn)), false, color(fn), hot(fn.name, b) { pick(fn) }, b)
        } else f.options.forEachIndexed { i, o ->
            val b = at(floatArrayOf(36f, 410f, 783f, 1157f, 1530f)[i % 5], if (i < 5) 172f else 444f, 354f, if (f.options.size > 5) 252f else 468f)
            val limit = o.icon == null
            tiles += Tile(o.text, o.icon?.let { make(drawable(it), 140f, tint) }, limit, tint, hot(o.text, b) { choose(o) }, b)
        }
        // Skiltene er de samme som i Classic
        tiles.filter { it.limit }.forEach { t -> addView(MarkWindow.LimitSign(ctx, t.name, px).apply { tag = t }, 0) }
    }

    private fun at(l: Float, t: Float, w: Float, h: Float) = RectF(l, t, l + w, t + h)
    private fun hot(name: String, b: RectF, click: () -> Unit) = hot(name, b.left, b.top, b.right, b.bottom, click = click)
    private fun make(res: Int, size: Float, color: Int?, mirror: Boolean = true) = Showroom.pic(ResourcesCompat.getDrawable(resources, res, null)!!.mutate(), size, color,
        if (color != null) Showroom.Gloss.ROOM else null, k, gap = 10f, tail = if (mirror) size * 0.28f else 1f, strength = if (mirror) 0.24f else 0f)

    override fun placeOthers() {
        for (i in 0 until childCount) { val v = getChildAt(i); val t = v.tag as? Tile ?: continue; val x = t.box.centerX(); val y = t.box.centerY(); place(v, RectF(x - 82f, y - 82f, x + 82f, y + 82f)) }
    }
    private fun sign(t: Tile): View? = (0 until childCount).map { getChildAt(it) }.firstOrNull { it.tag === t }

    override fun paint(c: Canvas) {
        // Overskriften
        var x = 36f
        if (f != null) {
            Showroom.button(c, backBox, "Back", key, false, Showroom.WHITE, backHot?.eased ?: 0f, light, 26f)
            icon?.draw(c, 284f, 28f); x = 412f
        }
        val head = f?.title ?: "What is wrong?"
        c.drawText(head, x, 80f + title.base(), title); x += title.measureText(head) + 30f
        check.draw(c, x, 61f); x += 42f
        c.drawText("${s.facts.time} saved", x, 80f + saved.base(), saved)
        Showroom.button(c, closeBox, "Close", key, false, Showroom.WHITE, closeHot.eased, light, 26f)

        for (t in tiles) {
            val h = t.hot.eased; val cx = t.box.centerX(); val glow = h * light
            if (t.limit) {
                // Skiltet vokser, flisen står stille
                sign(t)?.apply { scaleX = 1 + 0.1f * h; scaleY = scaleX }
                Showroom.spot(c, cx, t.box.centerY(), 150f, 120f, Showroom.WHITE, 0.35f * glow)
                if (t.name == s.facts.limit?.toString()) c.drawText("shown now", cx - note.measureText("shown now") / 2, t.box.bottom - 20f + note.base(), note)
                continue
            }
            // Høye fliser (fem valg): det samme, midt i flisen
            val top = t.box.top + (t.box.height() - 252f) / 2
            Showroom.floorLight(c, cx, top + 154f, minOf(t.box.width() / 2, 223f), t.color, h, light, core = 2.8f, tall = 17.6f)
            c.save(); val g = 1 + 0.07f * h
            c.scale(g, g, cx, top + 150f)
            t.pic?.let { it.draw(c, cx - it.size / 2, top + 80f - it.size / 2) }
            c.restore()
            Showroom.name(c, t.line, cx, top + 210f, t.color, h, glow)
        }
    }
}

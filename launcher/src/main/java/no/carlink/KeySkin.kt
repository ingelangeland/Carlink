package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import kotlin.math.min

/**
 * CarLink-tastaturet tegnet som telefonen og Messages (eier, 28. desember: «tastaturet skal ha samme stil som de andre vinduene»), med delene fra
 * [PhoneSkin]. Mål på tegningen (1920 × 720). Tastene og platen står der [KeyGrid] har dem; her er bare utseendet.
 */
internal class KeySkin(private val ctx: Context) {
    private val u = PhoneSkin.scale(ctx)
    /** Tekststørrelsen eieren har valgt. Radene er like høye uansett, så de største passer bare så vidt. */
    private val f = min(UiScale.factor(ctx), 1.12f)
    /** Fargen fra coveret, som tastaturet hadde før. */
    var color = Ambient.theme.value.accent; private set
    private val all = ArrayList<Key>(24)
    private val shade = PhoneShade(ctx, u)
    private var plate: View? = null

    /** Tastaturet kommer fram. */
    fun shown() { val c = Ambient.theme.value.accent; if (c != color) { color = c; all.forEach { it.invalidate() } }; shade.color = color }

    /** En tast. Bare den prikken er på, tegnes mens den vokser. Den er ikke med i [Hover]: [KeyArea] velger tasten, også mellom tastene. */
    @SuppressLint("ViewConstructor")
    class Key(ctx: Context, u: Float, private val ink: Key.(Canvas) -> Unit) : PhoneSkin.Still(ctx, u, 0f, { }) {
        var hot = 0f; private set
        private val growth = Growth(this) { hot = it; invalidate() }
        var under by growth::under
        override fun onDraw(c: Canvas) { c.save(); c.scale(u, u); ink(c); c.restore() }
        override fun setPressed(p: Boolean) { val was = isPressed; super.setPressed(p); if (was != p) growth.wake() }
        override fun onDetachedFromWindow() { under = false; growth.grow(0f); super.onDetachedFromWindow() }
    }

    /** Teksten på en tast som kan bytte den. */
    inner class Text(text: String) {
        var now = text
            set(v) { if (field != v) { field = v; made = null; made2 = null; key?.invalidate() } }
        var key: Key? = null
        private var made: PhoneSkin.Line? = null
        private var made2: PhoneSkin.Word? = null
        fun line(w: Float) = made ?: PhoneSkin.Line(now, 27 * f, LETTERS, w, bold = false).also { made = it }
        fun word(px: Float, color: Int, w: Float, lit: Boolean) = made2 ?: PhoneSkin.Word(now, px, color, w, lit).also { made2 = it }
    }

    /** Tallet stort og bokstavene ved siden av: radene er for lave til å ha dem under. */
    fun number(d: Char, sub: Text): Key {
        var big: PhoneSkin.Line? = null
        return key { g ->
            val n = big ?: PhoneSkin.Line(d.toString(), 50 * f, -1, w, font = Showroom.narrowPlain).also { big = it }
            val x = w * 0.27f; val m = h / 2 - 3
            if (hot > 0f) PhoneSkin.floor(g, w / 2, h - 5, w * 0.86f, color, hot)
            n.draw(g, x, m - 50 * f * 0.6f, 0.5f, hot, color, 0.15f)
            sub.line(w * 0.56f).draw(g, w * 0.42f, m - 27 * f * 0.6f, hot = hot, glow = color, grow = 0.1f)
        }.also { sub.key = it }
    }

    /** Tekstknapp med strek under. [lit] = den grønne. */
    fun word(t: Text, green: Boolean, icon: String? = null) = key { g ->
        val px = (if (green) 36 else 30) * f; val shift = if (icon != null) 26f else 0f; val y = h / 2 - 5
        t.word(px, if (green) PhoneLook.PHONE else PhoneSkin.SILVER, w * 0.82f - 2 * shift, green).draw(g, w / 2 + shift, y, hot)
        if (icon != null) PhoneSkin.icon(g, icon, w / 2 - 58 * f, y, 36 * f * (1 + 0.12f * hot), PhoneSkin.white(PhoneSkin.SILVER, 0.45f))
    }.also { t.key = it }

    /** Et ordforslag. Det valgte står i lys; bredden følger teksten. */
    fun suggestion(text: String, chosen: Boolean, press: () -> Unit): View {
        val px = 32 * f; val wide = PhoneSkin.Line(text, px, -1, 900f).wide
        val grey = PhoneSkin.Line(text, px, 0xFFB4B7BC.toInt(), 900f)
        val lit = if (chosen) PhoneSkin.Word(text, px, color, wide + 40, lit = true) else null
        return Key(ctx, u) { g ->
            if (lit != null) lit.draw(g, w / 2, h / 2 - 6, hot)
            else { PhoneSkin.short(g, w / 2, h / 2 - 6 + px * 0.86f, w * 0.5f, PhoneSkin.SILVER, 0.4f); grey.draw(g, w / 2, h / 2 - 6 - px * 0.6f, 0.5f, hot, color) }
        }.apply { layoutParams = ViewGroup.LayoutParams(px(wide + 48), ViewGroup.LayoutParams.MATCH_PARENT); setOnClickListener { press() } }
    }

    private fun key(ink: Key.(Canvas) -> Unit) = Key(ctx, u, ink).also { all += it }
    private fun px(v: Float) = (v * u + 0.5f).toInt()

    /** Platen, lyset rundt og de tynne linjene, bak tastene. [keys] = kolonnene med tall. Lyset regnes ut én gang i en egen tråd. */
    fun behind(root: FrameLayout) {
        root.addView(shade, 0, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        plate = PhoneSkin.Still(ctx, u) { g ->
            val s = spots; if (s.isEmpty()) return@Still
            for (i in 1 until s.size - 1) PhoneSkin.short(g, (left + split) / 2 - x0, s[i] - y0, (split - left) * 0.96f, -1, 0.22f)
            PhoneSkin.upright(g, split - x0, s[0] - y0, s.last() - s[0])
        }.also { root.addView(it, 1, FrameLayout.LayoutParams(0, 0)) }
    }
    /** Grensene mellom radene, og streken mot sideknappene. */
    private var spots = FloatArray(0)
    private var left = 0f; private var split = 0f; private var x0 = 0f; private var y0 = 0f

    /** Tastene har fått plass. [k] = tallene i rekkefølge, [side] = sideknappene. Alt i skjermpunkter på flaten. */
    fun place(k: List<SnapLogic.Box>, side: SnapLogic.Box, top: Float, tall: Int) {
        val p = plate ?: return
        val was = spots; x0 = k[0].l / u - 26; y0 = top / u; left = k[0].l / u; split = (k[2].r + side.l) / 2 / u
        val r = side.r / u + 26; val b = tall / u - 4
        val gap = (k[3].t - k[0].b) / 2 / u
        spots = FloatArray(5) { i -> if (i < 4) k[i * 3].t / u - gap else k[9].b / u + gap }
        // Raden med forslag endres for hver bokstav: flaten lages bare på nytt når plassene er nye
        if (!was.contentEquals(spots)) p.background = PhoneSkin.Glass(u, x0, y0, 44f, false)
        p.measure(View.MeasureSpec.makeMeasureSpec(px(r - x0), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(px(b - y0), View.MeasureSpec.EXACTLY))
        p.layout(px(x0), px(y0), px(x0) + p.measuredWidth, px(y0) + p.measuredHeight)
        shade.set(SnapLogic.Box(x0, y0, r, b), false, emptyList(), false)
    }

    private companion object { const val LETTERS = 0xFFC9CCD2.toInt() }
}

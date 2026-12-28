package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import no.carlink.PhoneSkin.Face
import no.carlink.PhoneSkin.Line
import no.carlink.PhoneSkin.Press
import no.carlink.PhoneSkin.Still
import no.carlink.PhoneSkin.Word
import kotlin.math.min

/**
 * Kortet øverst på midten i Showroom og «Classic, new menu» (kombo 3 B, PLAN 2.62): et lite varsel, «det ringer» og «i samtale». [NotifWindow] og
 * [CallWindow] eier vinduene og trykkene; her er flaten, innholdet og plassen. Mål på tegningen, regnet fra hjørnet av kortet.
 */
@SuppressLint("ViewConstructor")
class PhoneTop(ctx: Context, private val kind0: PhoneLook.Card) : FrameLayout(ctx) {
    val u = PhoneSkin.scale(ctx)
    private val text = UiScale.factor(ctx)
    private val big = PhoneLook.big(text)
    /** Baklyset, og dempingen mens det ringer: eget vindu under, som trykk går rett igjennom. */
    val shade = PhoneShade(ctx, u).apply { contentDescription = JoyMouseService.PASSIVE }
    private var kind = kind0
    private var box = SnapLogic.Box(0f, 0f, 1f, 1f)
    private var fill: (() -> Unit)? = null
    private val left get() = (maxOf(0f, PhoneSkin.screen(context).x - 1920 * u) / 2)
    private val w get() = box.r - box.l
    private val h get() = box.b - box.t
    /** Sier fra når kortet må få en ny plass (pilboksen eller skiltet er flyttet). */
    var moved: (() -> Unit)? = null
    private val watch: () -> Unit = { if (place()) moved?.invoke() }

    init { clipChildren = false }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); HomeSpots.watch(watch, true) }
    override fun onDetachedFromWindow() { HomeSpots.watch(watch, false); super.onDetachedFromWindow() }
    private fun px(v: Float) = (v * u + 0.5f).toInt()

    /** Regn ut plassen. Gir true når den er en annen enn før. */
    private fun place(): Boolean {
        val arrow = HomeSpots.arrow(this, u); val b = PhoneLook.place(kind, text, arrow, HomeSpots.sign(this, u))
        // Pilboksen, skiltet og svingen på kartet dempes ikke, og får ikke farge av lyset
        shade.set(b, false, listOfNotNull(arrow, HomeSpots.sign(this, u, 10f), HomeSpots.turn()), kind == PhoneLook.Card.RING || shade.dim > 0f)
        if (b.l == box.l && b.t == box.t && b.r == box.r && b.b == box.b) return false
        box = b
        background = PhoneSkin.Glass(u, b.l, b.t, 44f, true).apply { cover = HomeSpots.cover() }
        fill?.let { removeAllViews(); it() }
        return true
    }
    /** Vinduet på plassen kortet har nå. */
    fun put(p: WindowManager.LayoutParams) { p.gravity = Gravity.TOP or Gravity.LEFT; p.x = (left + box.l * u + 0.5f).toInt(); p.y = px(box.t); p.width = px(w); p.height = px(h) }
    fun window() = WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT).also { put(it) }

    private fun show(k: PhoneLook.Card, color: Int, f: () -> Unit) {
        kind = k; shade.color = color; fill = f
        (background as? PhoneSkin.Glass)?.cover = HomeSpots.cover()
        if (!place()) { removeAllViews(); f() }
    }
    private fun <T : View> add(v: T, x: Float, y: Float, w: Float, h: Float): T { addView(v, LayoutParams(px(w), px(h)).apply { leftMargin = px(x); topMargin = px(y) }); return v }

    /** Et lite varsel. En melding har ansiktet til avsenderen, andre appens eget ikon. */
    fun notif(n: CarNotifs.Notif, open: () -> Unit, dismiss: () -> Unit) {
        val message = n.conv.isNotBlank(); val c = PhoneLook.color(n.pkg, message)
        show(PhoneLook.Card.NOTIF, c) {
            val bw = if (big) 140f else 126f; val x = 138f; val tw = w - 134 - 2 * bw - 44
            val name = n.title.ifBlank { n.app }; val icon = if (message) null else AppIcons.get(context, n.pkg)
            val face = Face(if (message) name else n.app, 88f, if (icon != null) c else PhoneSkin.tint(if (message) name else n.app), icon)
            val said = n.text.replace('\n', ' ').trim(); val over = MsgCard.line(n); val soft = PhoneSkin.white(c, 0.4f)
            // To linjer tekst når det trengs, ved største tekst alltid én. Teksten holdes unna kanten av kortet
            val f = min(text, (h - 10) / 117.6f); val long = !big && Line(said, 24 * text, -1, 9999f, bold = false).wide > tw && PhoneSkin.lines(said, 23 * f, -1, tw, 2, 1.2f).lineCount > 1
            val z = if (big) floatArrayOf(16 * text, 35 * text, 21 * text) else if (long) floatArrayOf(19 * f, 33 * f, 23 * f, 23 * f) else floatArrayOf(20 * text, 37 * text, 24 * text)
            val at = if (big) floatArrayOf(4f, 25f, 82f) else PhoneSkin.middle(-3f, h, *(if (said.isEmpty()) z.copyOf(2) else z))
            val a = Line(over, z[0], soft, tw); val b = Line(name, z[1], -1, tw)
            val one = if (long) null else Line(said, z[2], -1, tw, bold = false, least = 1f); val two = if (long) PhoneSkin.lines(said, z[2], -1, tw, 2, 1.2f) else null
            add(Still(context, u) { g ->
                face.draw(g, 70f, this.h / 2, 0f, 0f); a.draw(g, x, at[0]); b.draw(g, x, at[1])
                if (said.isNotEmpty()) { one?.draw(g, x, at[2]); two?.let { g.save(); g.translate(x, at[2]); it.draw(g); g.restore() } }
                PhoneSkin.upright(g, this.w - 2 * bw - 22, 24f, this.h - 48)
            }, 0f, 0f, w, h)
            button("Open", c, w - 2 * bw - 16, bw - 6, open); button("Dismiss", PhoneSkin.SILVER, w - bw - 12, bw - 6, dismiss)
        }
    }
    private fun button(s: String, c: Int, x: Float, bw: Float, press: () -> Unit) {
        val t = Word(s, 32 * min(text, 1.15f), c, bw)
        add(Press(context, u) { g -> t.draw(g, this.w / 2, this.h / 2 - 2, hot) }.apply { setOnClickListener { press() } }, x, 8f, bw, h - 20)
    }
}

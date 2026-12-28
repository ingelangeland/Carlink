package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.TypefaceSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.core.view.ViewCompat
import kotlin.math.min

// Byggeklossene i telefonappen. Trykkflatene er minst 48 dp, og ingenting tegnes på nytt når ingenting endrer seg.

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/** Noe med skinn rundt seg. Skinnet tegnes av [Lane] rundt, så ingen lister trenger «clipChildren = false» (det tegner hele lista på nytt). */
interface Lit { fun halo(c: Canvas, x: Float, y: Float) }

/** En loddrett side eller boks, som tegner skinnet til alt som ligger i den. */
open class Lane(ctx: Context) : LinearLayout(ctx) {
    init { orientation = VERTICAL; setWillNotDraw(false) }
    override fun onDraw(c: Canvas) { super.onDraw(c); shine(c, this, 0f, 0f) }
    private fun shine(c: Canvas, g: ViewGroup, x: Float, y: Float) {
        for (i in 0 until g.childCount) {
            val v = g.getChildAt(i)
            if (v.visibility != VISIBLE) continue
            val l = x + v.left; val t = y + v.top
            if (v is Lit) v.halo(c, l, t)
            if (v is ViewGroup && v !is Lane) shine(c, v, l, t)
        }
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) { super.onLayout(changed, l, t, r, b); invalidate() }
}

/** Skinnet til [this] er endret: tegn siden rundt på nytt. */
private fun View.haloChanged() { var p = parent; while (p != null && p !is Lane) p = p.parent; (p as? Lane)?.invalidate() }

/** Svakt lys der fingeren er. */
fun View.press(radius: Float) {
    isClickable = true; isFocusable = true
    foreground = RippleDrawable(ColorStateList.valueOf(0x26FFFFFF), null, GradientDrawable().apply { setColor(-1); cornerRadius = radius })
}

fun Context.say(text: CharSequence, sp: Float, color: Int, font: android.graphics.Typeface, line: Float): TextView = TextView(this).apply {
    this.text = text; typeface = font; setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); includeFontPadding = false
    setLineSpacing(0f, line)
    isFallbackLineSpacing = false          // «→» kommer fra en annen skrift, og skal ikke skyve linjene fra hverandre
}
/** Sidens navn, avsnittets navn, navnet på en rad og forklaringen under. */
fun Context.h1(text: CharSequence) = say(text, 30f, Ink.WHITE, Ink.narrow, 1f).apply { ViewCompat.setAccessibilityHeading(this, true) }
fun Context.h2(text: CharSequence) = say(text, 20f, Ink.WHITE, Ink.narrow, 1f).apply { ViewCompat.setAccessibilityHeading(this, true) }
fun Context.name(text: CharSequence) = say(text, 19f, Ink.WHITE, Ink.narrow, 1f)
fun Context.sub(text: CharSequence, color: Int = Ink.SUB) = say(text, 14f, color, Ink.plain, 1.13f)

/** Bare når den er ny: samme tekst om igjen ville målt hele siden på nytt. */
fun TextView.put(t: CharSequence) { if (text.toString() != t.toString()) text = t }
fun View.shown(on: Boolean) { val v = if (on) View.VISIBLE else View.GONE; if (visibility != v) visibility = v }

/** Teksten med ordene i [strong] hvite og litt kraftigere. */
fun strong(text: String, vararg strong: String): CharSequence = SpannableString(text).apply {
    for (w in strong) { val i = text.indexOf(w); if (i >= 0) {
        setSpan(ForegroundColorSpan(Ink.WHITE), i, i + w.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(TypefaceSpan("sans-serif-medium"), i, i + w.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    } }
}

fun lp(w: Int = MATCH, h: Int = WRAP, top: Int = 0, bottom: Int = 0, weight: Float = 0f) =
    LinearLayout.LayoutParams(w, h, weight).apply { topMargin = top.dp; bottomMargin = bottom.dp }

/** Hovedknappen: mørk, avrundet flate med farget skinn. */
@SuppressLint("ViewConstructor", "AppCompatCustomView")
class LitButton(ctx: Context, text: String, color: Int, click: () -> Unit) : TextView(ctx), Lit {
    private var color = 0
    private val plate = Paint(Paint.ANTI_ALIAS_FLAG)
    init {
        this.text = text; typeface = Ink.narrow; setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f); includeFontPadding = false; gravity = Gravity.CENTER
        minHeight = 54.dp; setPadding(18.dp, 8.dp, 18.dp, 8.dp); press(27.dp.toFloat()); setOnClickListener { click() }
        tint(color)
    }
    fun tint(k: Int) { if (k == color) return; color = k; setTextColor(Ink.mix(k, 0.38f, Ink.WHITE)); shade(); invalidate(); haloChanged() }
    private fun shade() {
        plate.shader = LinearGradient(0f, 0f, 0f, height.coerceAtLeast(1).toFloat(), Ink.mix(color, 0.17f, 0xFF14181D.toInt()), Ink.mix(color, 0.07f, 0xFF0A0C0F.toInt()), Shader.TileMode.CLAMP)
    }
    private fun radius() = min(27.dp.toFloat(), height / 2f)
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); shade() }
    override fun onDraw(c: Canvas) { c.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius(), radius(), plate); super.onDraw(c) }
    override fun halo(c: Canvas, x: Float, y: Float) = Ink.halo(c, x, y, x + width, y + height, radius(), 22.dp.toFloat(), color, 0.52f)
    override fun getAccessibilityClassName(): CharSequence = Button::class.java.name
}

/** Et ord med lysstrek under, som knapp. */
@SuppressLint("ViewConstructor", "AppCompatCustomView")
class WordButton(ctx: Context, text: String, private val color: Int, click: () -> Unit) : TextView(ctx) {
    private val line = Paint()
    init {
        this.text = text; typeface = Ink.narrow; setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f); includeFontPadding = false; gravity = Gravity.CENTER
        minHeight = 50.dp; minWidth = 64.dp; setPadding(10.dp, 6.dp, 10.dp, 8.dp); setTextColor(Ink.mix(color, 0.55f, Ink.WHITE))
        press(14.dp.toFloat()); setOnClickListener { click() }
    }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        line.shader = LinearGradient(w * 0.08f, 0f, w * 0.92f, 0f, intArrayOf(Ink.alpha(color, 0f), color, Ink.WHITE, color, Ink.alpha(color, 0f)), null, Shader.TileMode.CLAMP)
    }
    override fun onDraw(c: Canvas) { super.onDraw(c); c.drawRect(width * 0.08f, height - 7f * Ui.density, width * 0.92f, height - 5f * Ui.density, line) }
    override fun getAccessibilityClassName(): CharSequence = Button::class.java.name
}

/** Rundt ikon i farge, med skinn. */
@SuppressLint("ViewConstructor")
class Ball(ctx: Context, private val glyph: Glyph, color: Int) : View(ctx), Lit {
    private var color = color
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG); private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Ink.WHITE }
    fun tint(k: Int) { if (k == color) return; color = k; shade(); invalidate(); haloChanged() }
    private fun shade() {
        fill.shader = Ink.oval(width / 2f, height * 0.1f, width * 1.03f, width * 1.03f, intArrayOf(Ink.mix(color, 0.88f, Ink.BLACK), Ink.mix(color, 0.48f, Ink.BLACK), Ink.mix(color, 0.48f, Ink.BLACK)), floatArrayOf(0f, 0.65f, 1f))
    }
    override fun onMeasure(ws: Int, hs: Int) = setMeasuredDimension(42.dp, 42.dp)
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = shade()
    override fun onDraw(c: Canvas) {
        c.drawCircle(width / 2f, height / 2f, width / 2f, fill)
        val s = 22f * Ui.density; glyph.draw(c, (width - s) / 2, (height - s) / 2, s, ink)
    }
    override fun halo(c: Canvas, x: Float, y: Float) = Ink.halo(c, x, y, x + width, y + height, width / 2f, 16.dp.toFloat(), color, 0.38f)
}

/** Bryteren slik den er tegnet. Selve trykket tas av raden. */
@SuppressLint("ViewConstructor")
class Knob(ctx: Context) : View(ctx), Lit {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var color = Accent.TURQUOISE
    private var at = 0f
    private var run: android.animation.ValueAnimator? = null
    var on = false; private set

    fun tint(k: Int) { if (k == color) return; color = k; invalidate(); haloChanged() }
    fun set(v: Boolean, glide: Boolean) {
        if (v == on) return
        on = v; run?.cancel(); run = null
        val to = if (v) 1f else 0f
        if (glide && isShown) run = android.animation.ValueAnimator.ofFloat(at, to).apply { duration = 120; addUpdateListener { at = it.animatedValue as Float; invalidate() }; start() }
        else { at = to; invalidate() }
        haloChanged()
    }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); run?.end(); run = null }
    override fun onMeasure(ws: Int, hs: Int) = setMeasuredDimension(56.dp, 32.dp)
    override fun onDraw(c: Canvas) {
        val h = height.toFloat(); val u = Ui.density
        p.color = Ink.mix(Ink.mix(color, 0.62f, Ink.BLACK), at, 0xFF2A2E35.toInt()); c.drawRoundRect(0f, 0f, width.toFloat(), h, h / 2, h / 2, p)
        p.color = Ink.mix(Ink.WHITE, at, 0xFFB9BEC7.toInt()); c.drawCircle((16 + 24 * at) * u, h / 2, 12 * u, p)
    }
    override fun halo(c: Canvas, x: Float, y: Float) { if (on) Ink.halo(c, x, y, x + width, y + height, height / 2f, 14.dp.toFloat(), color, 0.55f) }
}

/** Avkryssing slik den er tegnet. Trykket tas av raden. */
@SuppressLint("ViewConstructor")
class Tick(ctx: Context) : View(ctx), Lit {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var color = Accent.TURQUOISE
    var on = false; private set
    fun set(v: Boolean) { if (v == on) return; on = v; invalidate(); haloChanged() }
    fun tint(k: Int) { if (k == color) return; color = k; invalidate(); haloChanged() }
    override fun onMeasure(ws: Int, hs: Int) = setMeasuredDimension(26.dp, 26.dp)
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val u = Ui.density
        if (on) {
            p.style = Paint.Style.FILL; p.color = color; c.drawRoundRect(0f, 0f, w, w, 8 * u, 8 * u, p)
            p.color = 0xFF04110E.toInt(); Glyph.CHECK.draw(c, 3 * u, 3 * u, 20 * u, p)
        } else { p.style = Paint.Style.STROKE; p.strokeWidth = 2 * u; p.color = 0xFF7D8591.toInt(); c.drawRoundRect(u, u, w - u, w - u, 7 * u, 7 * u, p) }
    }
    override fun halo(c: Canvas, x: Float, y: Float) { if (on) Ink.halo(c, x, y, x + width, y + height, 8 * Ui.density, 12.dp.toFloat(), color, 0.6f) }
}

/** En rad: noe til venstre, navn og forklaring, noe til høyre, og streken under. */
@SuppressLint("ViewConstructor")
open class Row(ctx: Context, title: CharSequence, sub: CharSequence? = null, lead: View? = null, private val inset: Int = 0, least: Int = 64, tail: View? = null) : LinearLayout(ctx) {
    private val line = Paint()
    val title: TextView = ctx.name(title)
    val sub: TextView = ctx.sub(sub ?: "").apply { shown(sub != null) }
    val words = LinearLayout(ctx).apply { orientation = VERTICAL }
    init {
        orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = least.dp; setPadding(0, 9.dp, 0, 9.dp); setWillNotDraw(false)
        lead?.let { addView(it, LayoutParams(WRAP, WRAP).apply { marginEnd = 14.dp }) }
        words.addView(this.title); words.addView(this.sub, lp(top = 2))
        addView(words, LayoutParams(0, WRAP, 1f))
        tail?.let { addView(it, LayoutParams(WRAP, WRAP).apply { marginStart = 14.dp }) }
    }
    fun say(t: CharSequence, color: Int = Ink.SUB) { sub.put(t); if (sub.currentTextColor != color) sub.setTextColor(color); sub.shown(t.isNotEmpty()) }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); line.shader = Ink.fade(inset * Ui.density, w.toFloat()) }
    override fun onDraw(c: Canvas) { super.onDraw(c); c.drawRect(inset * Ui.density, height - Ui.density, width.toFloat(), height.toFloat(), line) }
}

/** Raden med bryter. [change] kalles bare når eieren trykker, aldri når [set] viser det som er lagret. */
@SuppressLint("ViewConstructor")
class SwitchRow(ctx: Context, title: String, sub: String?, on: Boolean, private val knob: Knob = Knob(ctx), private val change: (Boolean) -> Unit) : Row(ctx, title, sub, tail = knob) {
    init { knob.set(on, false); press(10.dp.toFloat()); setOnClickListener { knob.set(!knob.on, true); change(knob.on) } }
    val on get() = knob.on
    fun set(v: Boolean) { if (v != knob.on) { knob.set(v, true); told() } }
    fun tint(k: Int) = knob.tint(k)
    private fun told() = sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
    override fun getAccessibilityClassName(): CharSequence = Switch::class.java.name
    override fun onInitializeAccessibilityNodeInfo(i: AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(i); i.isCheckable = true; @Suppress("DEPRECATION") i.setChecked(knob.on) }
}

/** Raden med avkryssing. */
@SuppressLint("ViewConstructor")
class TickRow(ctx: Context, title: String, on: Boolean, private val tick: Tick = Tick(ctx), change: (Boolean) -> Unit) : Row(ctx, title, lead = tick, least = 56) {
    init { tick.set(on); press(10.dp.toFloat()); setOnClickListener { tick.set(!tick.on); change(tick.on) } }
    val on get() = tick.on
    fun tint(k: Int) = tick.tint(k)
    override fun getAccessibilityClassName(): CharSequence = CheckBox::class.java.name
    override fun onInitializeAccessibilityNodeInfo(i: AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(i); i.isCheckable = true; @Suppress("DEPRECATION") i.setChecked(tick.on) }
}

/** Boksen med lys rundt (ny versjon, noe som mangler, spørsmål). */
@SuppressLint("ViewConstructor")
class GlowBox(ctx: Context, private val color: Int, private val bottom: Boolean = false) : Lane(ctx), Lit {
    private val r = 26.dp.toFloat()
    init {
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF0D1013.toInt(), 0xFF07080A.toInt())).apply {
            cornerRadii = if (bottom) floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) else FloatArray(8) { r } }
        setPadding(18.dp, 18.dp, 18.dp, 14.dp)
    }
    override fun halo(c: Canvas, x: Float, y: Float) = Ink.halo(c, x - 2 * Ui.density, y - 2 * Ui.density, x + width + 2 * Ui.density, y + height + (if (bottom) 40 else 2) * Ui.density, r, 38.dp.toFloat(), color, 0.6f)
}

/** Ikonknapp uten flate (forrige, neste, tilbake). */
fun Context.iconButton(g: Glyph, size: Int, box: Int, label: String, color: Int = Ink.WHITE, click: () -> Unit) = ImageView(this).apply {
    setImageDrawable(GlyphIcon(g, size, color)); scaleType = ImageView.ScaleType.CENTER; contentDescription = label
    press(box.dp / 2f); layoutParams = LinearLayout.LayoutParams(box.dp, box.dp); setOnClickListener { click() }
}

/** To ting ved siden av hverandre når det er plass, ellers under hverandre (stor skrift). */
@SuppressLint("ViewConstructor")
class Beside(ctx: Context, private val a: View, private val b: View) : ViewGroup(ctx) {
    init { addView(a); addView(b) }
    private var stacked = false
    override fun onMeasure(ws: Int, hs: Int) {
        val w = MeasureSpec.getSize(ws); val any = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        fun most(x: Int) = MeasureSpec.makeMeasureSpec(x, MeasureSpec.AT_MOST)
        if (b.visibility == GONE) { stacked = false; a.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), any); setMeasuredDimension(w, a.measuredHeight); return }
        b.measure(most(w), any)
        val room = w - b.measuredWidth - 10.dp
        stacked = need() > room
        a.measure(MeasureSpec.makeMeasureSpec(if (stacked) w else room, MeasureSpec.EXACTLY), any)
        setMeasuredDimension(w, if (stacked) a.measuredHeight + b.measuredHeight else maxOf(a.measuredHeight, b.measuredHeight))
    }
    /** Så bredt må navnet ha det for å stå på én linje. Med stor skrift gjelder det også linja under, ellers blir den en smal spalte. */
    private fun need(): Int = (0 until (a as ViewGroup).childCount).map { a.getChildAt(it) }.filterIsInstance<TextView>()
        .take(if (resources.configuration.fontScale > 1.2f) 2 else 1).maxOf { it.paint.measureText(it.text.toString()).toInt() + 2 }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, bt: Int) {
        a.layout(0, 0, a.measuredWidth, a.measuredHeight)
        if (b.visibility == GONE) return
        val x = if (stacked) 0 else width - b.measuredWidth; val y = if (stacked) a.measuredHeight else (height - b.measuredHeight) / 2
        b.layout(x, y, x + b.measuredWidth, y + b.measuredHeight)
    }
    override fun shouldDelayChildPressedState() = false
}

/** Mellomrom som tar resten av høyden. */
fun Context.spring() = FrameLayout(this)

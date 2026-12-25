package no.carlink

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min

/**
 * Byggeklossene til hjemmeskjermen og vinduene i Showroom. Vinduene bygges som i Classic, med de samme flatene på de samme plassene; her er
 * bare klærne: knappene, radene, kulene og strekene, og veksten under musa.
 */

/**
 * Veksten til én knapp. Flaten som trykkes står helt stille – bare det som tegnes i den vokser: hele innholdet ([whole]) eller delene i [parts].
 * Ingenting kjører når musa er i ro.
 */
class Growth(private val v: View, private val whole: Float = 0f, private val fromLeft: Boolean = false) {
    private class Part(val v: View, val by: Float, val fromLeft: Boolean)
    private val parts = ArrayList<Part>(2)
    var plate: Plate? = null
        set(p) { field = p; v.invalidate() }

    var under = false
        set(on) { if (field != on) { field = on; wake() } }
    private var grown = 0f
    private var at = 0L
    /** Hvor langt den har vokst (0–1), og hvor sterkt det skal lyse. */
    val hot get() = 1 - (1 - grown) * (1 - grown)
    var light = 1f; private set

    fun part(p: View, by: Float, fromLeft: Boolean = false) { parts += Part(p, by, fromLeft) }

    private val tick = object : Runnable {
        override fun run() {
            val now = android.view.animation.AnimationUtils.currentAnimationTimeMillis()
            val by = if (Showroom.moves(v.context)) (now - at).coerceIn(8, 32) / 140f else 1f
            at = now
            val to = if (under || v.isPressed) 1f else 0f
            grow(if (to > grown) min(to, grown + by) else max(to, grown - by))
            if (grown != to) v.postOnAnimation(this)
        }
    }
    fun wake() { v.removeCallbacks(tick); v.postOnAnimation(tick) }

    /** Sett veksten rett til [g]. (Het «to»: inni [tick] ble det Kotlins eget «to», som bare lager et par, og ingenting vokste.) */
    fun grow(g: Float) {
        grown = g; light = Showroom.light(v.context)
        for (p in parts) {
            val s = 1 + p.by * hot
            p.v.pivotX = if (p.fromLeft) 0f else p.v.width / 2f; p.v.pivotY = p.v.height / 2f
            p.v.scaleX = s; p.v.scaleY = s
            if (p.fromLeft) (p.v as? TextView)?.let { t ->
                if (hot > 0f && light > 0f) t.setShadowLayer(12.dp.toFloat(), 0f, 0f, Showroom.alpha(Ambient.theme.value.accent, min(1f, 0.8f * hot * light))) else t.setShadowLayer(0f, 0f, 0f, 0)
            }
        }
        v.invalidate()
    }

    /** Tegner knappen: flaten under og [body] oppå, forstørret sammen. */
    inline fun draw(c: Canvas, body: () -> Unit) { val n = begin(c); body(); c.restoreToCount(n) }
    fun begin(c: Canvas): Int {
        val n = c.save()
        val s = 1 + whole * hot
        if (s != 1f) c.scale(s, s, if (fromLeft) 0f else v.width / 2f, v.height / 2f)
        plate?.draw(c, v.width.toFloat(), v.height.toFloat(), hot, light)
        return n
    }

    fun attached() { Hover.singles += v }
    fun detached() { Hover.singles -= v; Hover.gone(v as Hover.Target); v.removeCallbacks(tick); under = false; v.removeCallbacks(tick); if (grown != 0f) grow(0f) }
    fun hovered(on: Boolean) { if (!Hover.mouse(v.context)) Hover.point(if (on) v as Hover.Target else null, v as Hover.Target) }
}

/** Fargene på en knapp. [accent] = i fargen fra coveret (det som er valgt). */
class Plate(private val radius: Float, private val top: Int = Showroom.GREY_TOP, private val low: Int = Showroom.GREY_LOW, private val halo: Int = 0, val accent: Boolean = false, private val shine: Float = 1f) {
    companion object {
        fun grey(r: Float) = Plate(r)
        /** [shine] = hvor sterkt skinnet rundt er (0 der det ikke er plass til det). */
        fun chosen(r: Float, shine: Float = 1f) = Plate(r, accent = true, shine = shine)
        fun green(r: Float) = Plate(r, 0xFF1B8549.toInt(), 0xFF0C4D29.toInt(), 0xFF32D26E.toInt())
        fun red(r: Float) = Plate(r, 0xFFBD2D29.toInt(), 0xFF6F1312.toInt(), 0xFFFF5046.toInt())
        private val box = RectF()
    }
    fun draw(c: Canvas, w: Float, h: Float, hot: Float, light: Float) {
        box.set(0f, 0f, w, h)
        val r = min(radius * Ui.density, h / 2); val blur = min(14 * Ui.density, h * 0.4f)
        if (accent) {
            val a = Ambient.theme.value.accent; val s = Showroom.shareFor(a, 0.56f)
            Showroom.plate(c, box, r, Showroom.mix(a, s), Showroom.mix(a, s * 0.57f), halo = a, haloA = shine * (0.5f + 0.3f * hot * light), blur = blur)
        } else if (halo != 0) Showroom.plate(c, box, r, top, low, halo = halo, haloA = 0.5f + 0.3f * hot * light, blur = blur)
        else Showroom.plate(c, box, r, top, low, Showroom.GREY_MID, warm = hot * light)
    }
}

/** Tekst som er en knapp, eller bare vokser. */
@android.annotation.SuppressLint("ViewConstructor", "AppCompatCustomView")
class GrowText(ctx: Context, whole: Float = 0.08f, fromLeft: Boolean = false) : TextView(ctx), Hover.Target {
    val growth = Growth(this, whole, fromLeft)
    override var under by growth::under
    override fun draw(c: Canvas) = growth.draw(c) { super.draw(c) }
    override fun setPressed(p: Boolean) { val was = isPressed; super.setPressed(p); if (was != p) growth.wake() }
    override fun onHoverChanged(h: Boolean) { super.onHoverChanged(h); growth.hovered(h) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); growth.attached() }
    override fun onDetachedFromWindow() { growth.detached(); super.onDetachedFromWindow() }
}

/** En rad, en flis eller en tast. */
@android.annotation.SuppressLint("ViewConstructor")
class GrowRow(ctx: Context, whole: Float = 0f, fromLeft: Boolean = false) : LinearLayout(ctx), Hover.Target {
    val growth = Growth(this, whole, fromLeft)
    init { clipChildren = false; clipToPadding = false; setWillNotDraw(false) }
    override var under by growth::under
    override fun draw(c: Canvas) = growth.draw(c) { super.draw(c) }
    override fun setPressed(p: Boolean) { val was = isPressed; super.setPressed(p); if (was != p) growth.wake() }
    override fun onHoverChanged(h: Boolean) { super.onHoverChanged(h); growth.hovered(h) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); growth.attached() }
    override fun onDetachedFromWindow() { growth.detached(); super.onDetachedFromWindow() }
}

/** Det samme rundt ett eller flere felt oppå hverandre. */
@android.annotation.SuppressLint("ViewConstructor")
class GrowBox(ctx: Context, whole: Float = 0f) : FrameLayout(ctx), Hover.Target {
    val growth = Growth(this, whole)
    init { clipChildren = false; clipToPadding = false; setWillNotDraw(false) }
    override var under by growth::under
    override fun draw(c: Canvas) = growth.draw(c) { super.draw(c) }
    override fun setPressed(p: Boolean) { val was = isPressed; super.setPressed(p); if (was != p) growth.wake() }
    override fun onHoverChanged(h: Boolean) { super.onHoverChanged(h); growth.hovered(h) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); growth.attached() }
    override fun onDetachedFromWindow() { growth.detached(); super.onDetachedFromWindow() }
}

/** Kule i en farge, lysest øverst, med et svakt skinn under (forbokstavene og de runde ringeknappene). */
class Ball(private val color: Int, /** Lite plass rundt: skinnet holder seg tett på kula. */ private val tight: Boolean = false) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onBoundsChange(b: android.graphics.Rect) {
        p.shader = RadialGradient(b.exactCenterX(), b.top + b.height() * 0.12f, max(1f, b.height() * 0.88f),
            intArrayOf(Showroom.mix(color, 0.9f, 0xFF000000.toInt()), Showroom.mix(color, 0.62f, 0xFF000000.toInt()), Showroom.mix(color, 0.62f, 0xFF000000.toInt())), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
    }
    override fun draw(c: Canvas) {
        val b = bounds; val r = min(b.width(), b.height()) / 2f
        if (tight) Showroom.spot(c, b.exactCenterX(), b.exactCenterY() + r * 0.04f, r * 1.12f, r * 1.12f, color, 1f)
        else Showroom.spot(c, b.exactCenterX(), b.exactCenterY() + r * 0.4f, r * 1.3f, r * 1.2f, color, 0.8f)
        c.drawCircle(b.exactCenterX(), b.exactCenterY(), r, p)
    }
    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(f: ColorFilter?) { p.colorFilter = f }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Skinn i en farge bak et ikon. */
class Shine(private val color: Int, private val a: Float = 0.4f) : Drawable() {
    override fun draw(c: Canvas) = Showroom.spot(c, bounds.exactCenterX(), bounds.exactCenterY(), bounds.width() * 0.72f, bounds.height() * 0.72f, color, a)
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * Raden som er valgt: lys nedenfra i fargen fra coveret, og en lys strek under. Tegnes som én avrundet flate med fargeovergang, ikke som et
 * strukket bilde klippet til formen: det siste fikk grafikken i Android 14-emulatoren til å krasje på 160 dpi (labkjøring 51808687173).
 */
class Chosen(private val radius: Float) : Drawable() {
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint()
    private val box = RectF()
    private var made = 0
    override fun onBoundsChange(b: android.graphics.Rect) { box.set(b); glow.shader = null }
    /** Overgangene lages på nytt bare når raden får ny størrelse eller sangen ny farge. */
    private fun make(a: Int) {
        made = a
        val w = box.width(); val white = Showroom.WHITE
        glow.shader = RadialGradient(0f, 0f, 1f, Showroom.alpha(a, 0.6f), a and 0xFFFFFF, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(android.graphics.Matrix().apply { setScale(max(1f, w * 0.74f), max(1f, box.height() * 1.1f)); postTranslate(box.left + w * 0.3f, box.bottom) })
        }
        line.shader = LinearGradient(box.left, 0f, box.right, 0f, intArrayOf(0x00FFFFFF, white, Showroom.mix(a, 0.7f, white), a and 0xFFFFFF),
            floatArrayOf(0f, 0.26f, 0.45f, 0.92f), Shader.TileMode.CLAMP)
    }
    override fun draw(c: Canvas) {
        val a = Ambient.theme.value.accent
        if (glow.shader == null || made != a) make(a)
        c.drawRoundRect(box, radius, radius, glow)
        c.drawRect(box.left, box.bottom - 2 * Ui.density, box.right, box.bottom, line)
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Lyset på gulvet under en app i oversikten over åpne apper (ikonet er 64 dp, øverst i flisen). */
class FloorLight : Drawable() {
    override fun draw(c: Canvas) {
        val u = Ui.density
        Showroom.floorLight(c, bounds.exactCenterX(), bounds.exactCenterY() + 14 * u, bounds.width() / 2f, Ambient.theme.value.accent, 0f, 0f, core = 1.6f * u, tall = 9 * u)
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Klærne til vinduene i Showroom. */
object ShowroomWindow {
    const val RED = 0xFFFF8F84.toInt(); const val BLUE = 0xFF7DB5FF.toInt()

    /** Teksten: navn og knapper smale og fete, forklaringer vanlige. Samme høyde som i Classic, så radene ikke flytter seg. */
    fun label(ctx: Context, text: CharSequence, sp: Float, color: Int, bold: Boolean): TextView = dress(TextView(ctx), text, sp, color, bold)
    fun <T : TextView> dress(tv: T, text: CharSequence, sp: Float, color: Int, bold: Boolean): T = tv.apply {
        this.text = text; setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (bold) sp * 1.15f else sp)
        typeface = if (bold) Showroom.narrow else Showroom.plain
        if (bold) includeFontPadding = false
        if (android.os.Build.VERSION.SDK_INT >= 28) isFallbackLineSpacing = false      // et tegn fra en annen skrift (★) skal ikke skyve teksten
    }
    /** Gjør teksten litt mindre når den ellers ikke får plass på linjen. */
    fun fit(tv: TextView, room: Float) {
        var px = tv.textSize; val least = px * 0.75f
        while (px > least && tv.paint.measureText(tv.text.toString()) > room) { px -= 0.5f; tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, px) }
    }

    fun button(ctx: Context, text: CharSequence, sp: Float, plate: Plate, grow: Float = 0.08f) =
        dress(GrowText(ctx, grow), text, sp, Showroom.WHITE, true).apply { gravity = Gravity.CENTER; growth.plate = plate }

    private fun fade(o: GradientDrawable.Orientation, vararg c: Int) = GradientDrawable(o, c)
    /** Streken under toppen og radene, og den loddrette mellom delene. */
    fun across(): Drawable = fade(GradientDrawable.Orientation.LEFT_RIGHT, 0x52FFFFFF, 0x2AFFFFFF, 0x00FFFFFF)
    fun upright(): Drawable = fade(GradientDrawable.Orientation.TOP_BOTTOM, 0x00FFFFFF, 0x42FFFFFF, 0x42FFFFFF, 0x42FFFFFF, 0x42FFFFFF, 0x00FFFFFF)
    fun under(line: Drawable = across()): Drawable = LayerDrawable(arrayOf(line)).apply { setLayerGravity(0, Gravity.BOTTOM or Gravity.FILL_HORIZONTAL); setLayerHeight(0, 1) }
    /** Fylt flate, lysest øverst (snakkebobler). */
    fun fill(top: Int, low: Int, radiusDp: Int): Drawable = fade(GradientDrawable.Orientation.TOP_BOTTOM, top, low).apply { cornerRadius = radiusDp.dp.toFloat() }

    /** Det som ligger mellom en knapp og vinduet, må la den vokse litt utenfor plassen sin. */
    fun open(vararg v: android.view.ViewGroup) = v.forEach { it.clipChildren = false; it.clipToPadding = false }
}

/**
 * Fartsskiltet og farten skal ikke dempes når et vindu kommer fram (Showroom). Skiltet på hjemmeskjermen ligger under dempingen, så det tegnes én
 * gang til oppå, på samme sted, og følger med når farten endrer seg. Bare når hjemmeskjermen faktisk er det som ligger bak.
 */
object SignOver {
    private var sign: SpeedSignView? = null
    private val hosts = LinkedHashSet<View>()
    private val a = IntArray(2); private val b = IntArray(2)

    fun use(s: SpeedSignView) { sign = s }
    fun leave(s: SpeedSignView) { if (sign === s) sign = null }
    fun host(v: View, on: Boolean) { if (on) hosts += v else hosts -= v }
    fun changed(s: SpeedSignView) { if (s === sign) for (h in hosts) h.invalidate() }

    /** Kalles rett etter dempingen, før selve vinduet, så vinduet alltid ligger øverst. */
    fun draw(c: Canvas, on: View) {
        val s = sign ?: return
        if (!s.isShown || s.windowVisibility != View.VISIBLE || GlassOverlay.covering()) return
        s.getLocationOnScreen(a); on.getLocationOnScreen(b)
        c.save(); c.translate((a[0] - b[0]).toFloat(), (a[1] - b[1]).toFloat()); s.draw(c); c.restore()
    }
}

/** Dempingen bak dørvarselet i Showroom: jevn over hele skjermen, uten å dempe skiltet. */
class SignShade(ctx: Context) : View(ctx) {
    override fun onAttachedToWindow() { super.onAttachedToWindow(); SignOver.host(this, true) }
    override fun onDetachedFromWindow() { SignOver.host(this, false); super.onDetachedFromWindow() }
    override fun onDraw(c: Canvas) { c.drawColor(SoftPanel.DIM); SignOver.draw(c, this) }
}

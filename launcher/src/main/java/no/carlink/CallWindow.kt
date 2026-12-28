package no.carlink

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.Base64
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory

/**
 * Samtalevindu øverst på skjermen, over alle apper: hvem det er, og Svar / Avvis / Legg på. Bak det et mørkt felt uten ramme som
 * toner ut mot skjermen (samme stil som dørvarselet). Mens det ringer blir resten av skjermen mørkere. Ikke demping under rygging.
 */
@Suppress("UNUSED_PARAMETER")
class CallWindow(private val service: Context, private val wm: WindowManager, layer: () -> FrameLayout? = { null }) {
    /** Tekststørrelsen leses på nytt hver gang vinduet bygges. */
    private var ctx = UiScale.wrap(service)
    private val main = Handler(Looper.getMainLooper())
    private var view: ViewGroup? = null
    val showing get() = view != null
    private var lp: WindowManager.LayoutParams? = null
    /** Det mørke feltet og dempingen: eget lag under vinduet, som trykk går rett igjennom. */
    private var back: View? = null
    private var shown: CarPhone.Call? = null
    private var hiddenFor: String? = null
    private companion object { const val FADE = 400L; const val PAD = 92; const val EDGE = 88; const val GREEN = 0xFF5ADC8C.toInt() }

    /** Under rygging skal ryggekameraet være fritt: ingen demping. */
    var reversing = false
        set(v) { if (field != v) { field = v; updateShade() } }

    /** Vis (eller skjul med null). Gir true hvis vinduet ble lagt til på nytt (da må museprikken legges øverst igjen). */
    fun show(call: CarPhone.Call?): Boolean {
        if (call == shown) return false
        shown = call
        if (call == null) { hiddenFor = null; remove(); return false }
        if (hiddenFor == call.state) return false
        // Alt framme: bytt bare innholdet, så vinduet ikke blinker når mer info kommer eller du svarer
        view?.let { box -> if (box is PhoneTop) fill(box, call) else fill(box as LinearLayout, call); resize(box); updateShade(); return false }
        ctx = UiScale.fresh(service, ctx)
        // Utseendet leses når vinduet bygges, og står så lenge det samme vinduet står. (Denne klassen lages bare når musetjenesten starter.)
        if (PhoneSkin.on(ctx)) return showTop(call)
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(8.dp, 6.dp, 4.dp, 6.dp)
        }
        fill(box, call)
        val p = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = 80.dp
        }
        p.width = measure(box)
        val b = Back(box)
        if (!add(b, box, p)) return false
        b.dimTarget = wantDim(); b.dim = if (b.dimTarget) 1f else 0f
        box.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> back?.let { s -> s.post { s.invalidate() } } }
        return true
    }

    /** Showroom og «Classic, new menu»: samme innhold og trykk, i kortet på tegningen (kombo 3 B). */
    private fun showTop(call: CarPhone.Call): Boolean {
        val box = PhoneTop(ctx, PhoneLook.Card.RING)
        fill(box, call)
        box.moved = { if (view === box) resize(box) }
        if (!add(box.shade, box, box.window())) return false
        box.shade.dim = if (wantDim()) 1f else 0f
        return true
    }
    private fun fill(box: PhoneTop, call: CarPhone.Call) = box.call(call, photo(call), { CarPhone.send("answer") }, { CarPhone.send("end") })

    /** Begge vinduene fram: det som ligger rundt ([b]) først, så det ligger under selve vinduet. */
    private fun add(b: View, box: ViewGroup, p: WindowManager.LayoutParams): Boolean {
        b.alpha = 0f
        val full = WindowManager.LayoutParams.MATCH_PARENT
        val bp = WindowManager.LayoutParams(full, full, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT)
        if (runCatching { wm.addView(b, bp) }.isFailure) return false
        box.alpha = 0f
        if (runCatching { wm.addView(box, p) }.isFailure) { detach(b); return false }
        view = box; lp = p; back = b
        if (DemoFeeder.active) AppLog.i("ui", "call window shown")      // simuleringen ser at vinduet virkelig kom
        for (v in listOf(b, box)) v.animate().alpha(1f).setDuration(FADE).start()
        return true
    }

    private fun wantDim() = view != null && shown?.state == "ring" && !reversing

    /** Dempingen av resten av skjermen kommer og går mykt (bare mens det ringer). */
    fun updateShade() {
        when (val b = back) {
            is Back -> { b.dimTarget = wantDim(); b.invalidate() }
            is PhoneShade -> {
                val to = if (wantDim()) 1f else 0f
                if (dimTo === b && b.tag == to) return
                dimTo = b; b.tag = to; dimming?.cancel()
                dimming = if (b.dim == to) null else android.animation.ValueAnimator.ofFloat(b.dim, to).setDuration(FADE).apply { addUpdateListener { b.dim = it.animatedValue as Float }; start() }
            }
        }
    }
    private var dimming: android.animation.ValueAnimator? = null
    private var dimTo: PhoneShade? = null

    /** Mørkt felt bak samtalevinduet (større enn vinduet, tonet ut), og demping over resten av skjermen mens det ringer. */
    private inner class Back(private val card: View) : View(ctx) {   // eget kort: [view] er alt null mens feltet toner ut
        init { contentDescription = JoyMouseService.PASSIVE }
        private val panel = SoftPanel(EDGE.dp.toFloat(), peak = 240, glowX = 0.3f, glow = 55).also { it.callback = this }
        private val at = IntArray(2)
        private val me = IntArray(2)
        var dim = 0f
        var dimTarget = false
        override fun verifyDrawable(who: android.graphics.drawable.Drawable) = who === panel || super.verifyDrawable(who)
        override fun onDraw(c: Canvas) {
            val goal = if (dimTarget) 1f else 0f
            if (dim != goal) { dim = if (goal > dim) minOf(goal, dim + 16f / FADE) else maxOf(goal, dim - 16f / FADE); postInvalidateOnAnimation() }
            if (dim > 0f) c.drawColor(((SoftPanel.DIM ushr 24) * dim).toInt() shl 24)
            if (card.width == 0) return
            card.getLocationOnScreen(at); getLocationOnScreen(me)
            val l = at[0] - me[0]; val t = at[1] - me[1]; val pad = PAD.dp
            panel.setBounds(l - pad, t - pad, l + card.width + pad, t + card.height + pad)
            panel.draw(c)
        }
    }

    /** Med en gang: med vanlig removeView kan Android tegne vinduet én gang til i full styrke etter uttoningen (et blink, se NotifWindow). */
    private fun detach(v: View) {
        val host = v.parent as? ViewGroup
        runCatching { if (host != null) host.removeView(v) else wm.removeViewImmediate(v) }
    }

    private fun fadeOut(v: View) {
        v.animate().cancel()
        v.animate().alpha(0f).setDuration(FADE).withEndAction { detach(v) }.start()
        // I tilfelle animasjonen ikke får gå (f.eks. skjermen slås av): fjern det uansett
        main.postDelayed({ if (v.isAttachedToWindow) detach(v) }, FADE + 600)
    }

    private fun remove() {
        val v = view; val b = back
        view = null; lp = null; back = null
        b?.let { fadeOut(it) }
        if (v == null) return
        if (DemoFeeder.active) AppLog.i("ui", "call window gone")
        disable(v)
        fadeOut(v)
    }

    /** Knappene skal ikke virke mens vinduet toner ut. */
    private fun disable(v: View) {
        v.setOnClickListener(null); v.isClickable = false
        if (v is ViewGroup) for (i in 0 until v.childCount) disable(v.getChildAt(i))
    }

    /** Android gir slike vinduer en fast bredde hvis den ikke er oppgitt, og da ble lukkekrysset klemt bort. */
    private fun measure(box: View): Int {
        box.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        return box.measuredWidth
    }

    private fun resize(box: View) {
        val p = lp ?: return
        if (box is PhoneTop) box.put(p) else p.width = measure(box)
        runCatching { wm.updateViewLayout(box, p) }
    }

    private fun fill(box: LinearLayout, call: CarPhone.Call) {
        box.removeAllViews()
        val ring = call.state == "ring"
        box.addView(avatar(call), LinearLayout.LayoutParams(76.dp, 76.dp).apply { rightMargin = 22.dp })

        // All tekst i full styrke (eier, 12. desember)
        val txt = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val head = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(View(ctx).apply { background = rounded(GREEN, 4) }, LinearLayout.LayoutParams(8.dp, 8.dp).apply { rightMargin = 8.dp })
        head.addView(
            if (!ring && call.startedAt > 0) Chronometer(ctx).apply {
                base = call.startedAt; format = "IN CALL  ·  %s"; start()
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); setTextColor(GREEN); typeface = android.graphics.Typeface.DEFAULT_BOLD
                minWidth = 150.dp     // klokka blir lengre etter en time; vinduets bredde står fast
            } else ctx.label(if (ring) "INCOMING CALL" else "IN CALL", 13f, GREEN, true))
        txt.addView(head)
        txt.addView(line(call.name.ifBlank { "Phone" }, 29f, Color.WHITE, true))
        val detail = listOf(call.kind, call.number).filter { it.isNotBlank() }.joinToString(" · ")
        if (detail.isNotEmpty()) txt.addView(line(detail, 16f, Color.WHITE))
        if (ring && call.last.isNotBlank()) txt.addView(line(call.last, 14f, Color.WHITE))
        box.addView(txt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = 36.dp })

        if (ring) box.addView(button("Answer", 0xFF28AA50.toInt()) { CarPhone.send("answer") })
        box.addView(button(if (ring) "Decline" else "Hang up", 0xFFD73C37.toInt()) { CarPhone.send("end") }, 
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = 12.dp })
        // Ingen kryss (eier, 20. desember 2026): Hjem skjuler vinduet under en samtale, telefonknappen eller svarknappen henter det
    }

    /** Hjem under en samtale (ikke mens det ringer): vinduet bort, samtalen fortsetter. Gir true når det ble skjult. */
    fun hideDuringCall(): Boolean {
        val c = shown ?: return false
        if (c.state != "active" || view == null) return false
        hiddenFor = c.state; remove()
        return true
    }

    /** Er vinduet skjult under en pågående samtale? */
    fun hiddenInCall() = shown?.state == "active" && hiddenFor == "active" && view == null

    /** Telefonknappen eller svarknappen under en samtale: vinduet fram igjen. Gir true hvis det ble lagt til (da må museprikken legges øverst). */
    fun showAgain(): Boolean {
        val c = shown ?: return false
        hiddenFor = null; shown = null
        return show(c)
    }

    private fun line(text: String, sp: Float, color: Int, bold: Boolean = false) =
        ctx.label(text, sp, color, bold).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; maxWidth = 408.dp }

    private fun photo(call: CarPhone.Call) = call.photo.takeIf { it.isNotBlank() }?.let { p ->
        runCatching { Base64.decode(p, Base64.NO_WRAP).let { BitmapFactory.decodeByteArray(it, 0, it.size) } }.getOrNull()
    }

    /** Kontaktbildet, eller forbokstaven (en telefon når det bare er et nummer). */
    private fun avatar(call: CarPhone.Call): View {
        val bmp = photo(call)
        if (bmp != null) return ImageView(ctx).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageDrawable(RoundedBitmapDrawableFactory.create(resources, bmp).apply { isCircular = true })
        }
        val letter = call.name.trim().firstOrNull()?.takeIf { it.isLetter() }?.uppercase() ?: "☎"
        return ctx.label(letter, 32f, Color.WHITE, true).apply { gravity = Gravity.CENTER; background = rounded(0x46FFFFFF, 38) }
    }

    private fun button(text: String, color: Int, click: () -> Unit): TextView = ctx.label(text, 20f, Color.WHITE, true).apply {
        gravity = Gravity.CENTER
        minWidth = 128.dp
        setPadding(30.dp, 17.dp, 30.dp, 17.dp)
        background = rounded(color, 28)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = 12.dp }
        setOnClickListener { click() }
    }
}

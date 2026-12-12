package no.carlink

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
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
 * Samtalevindu øverst på skjermen, over alle apper: hvem det er, og Svar / Avvis / Legg på.
 * Mens det ringer blir resten av skjermen mørkere, slik som ved åpen dør. Ikke under rygging.
 */
class CallWindow(service: Context, private val wm: WindowManager, private val layer: () -> FrameLayout? = { null }) {
    private val ctx = UiScale.wrap(service)
    private val main = Handler(Looper.getMainLooper())
    private var view: LinearLayout? = null
    private var lp: WindowManager.LayoutParams? = null
    private var shade: View? = null
    private var shown: CarPhone.Call? = null
    private var hiddenFor: String? = null
    private companion object { const val FADE = 400L; const val RADIUS = 32 }

    /** Under rygging skal ryggekameraet være fritt: ingen demping. */
    var reversing = false
        set(v) { if (field != v) { field = v; updateShade(now = v) } }

    /** Vis (eller skjul med null). Gir true hvis vinduet ble lagt til på nytt (da må museprikken legges øverst igjen). */
    fun show(call: CarPhone.Call?): Boolean {
        if (call == shown) return false
        shown = call
        if (call == null) { hiddenFor = null; remove(); return false }
        if (hiddenFor == call.state) return false
        // Alt framme: bytt bare innholdet, så vinduet ikke blinker når mer info kommer eller du svarer
        view?.let { box -> fill(box, call); resize(box); updateShade(); return false }
        val t = Ambient.theme.value
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(24.dp, 17.dp, 17.dp, 17.dp)
            // Samme utseende som dørvarselet: mørk, med lysstripe i coverfargen, uten ramme
            background = CarBackdrop(t.accent, RADIUS.dp.toFloat(), 0, soft = 22.dp.toFloat())
        }
        fill(box, call)
        val p = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = 78.dp
        }
        p.width = measure(box)
        box.alpha = 0f
        if (runCatching { wm.addView(box, p) }.isFailure) return false
        view = box; lp = p
        box.animate().alpha(1f).setDuration(FADE).start()
        box.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> shade?.let { s -> s.post { s.invalidate() } } }
        return true
    }

    /** Kalles når museprikkens lag er på plass: dempingen ligger der, så den kommer og går uten at skjermen blinker. */
    fun updateShade(now: Boolean = false) {
        val want = view != null && shown?.state == "ring" && !reversing
        val old = shade
        if (!want) {
            shade = null
            if (old != null) { if (now) detach(old) else fadeOut(old) }
            return
        }
        if (old != null && old.isAttachedToWindow) { old.invalidate(); return }
        old?.let { detach(it) }
        val s = Shade().apply { alpha = 0f }
        val full = FrameLayout.LayoutParams.MATCH_PARENT
        val host = layer()
        if (host != null) host.addView(s, 0, FrameLayout.LayoutParams(full, full))
        else {
            val p = WindowManager.LayoutParams(full, full, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT)
            if (runCatching { wm.addView(s, p) }.isFailure) return
        }
        shade = s
        s.animate().alpha(1f).setDuration(FADE).start()
    }

    /** Mørkt over hele skjermen, unntatt der samtalevinduet står (laget ligger over vinduet). */
    private inner class Shade : View(ctx) {
        private val hole = Path()
        private val at = IntArray(2)
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0x61000000 }
        override fun onDraw(c: Canvas) {
            hole.reset()
            hole.fillType = Path.FillType.EVEN_ODD
            hole.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
            val card = view
            if (card != null && card.width > 0) {
                card.getLocationOnScreen(at)
                val x = at[0]; val y = at[1]
                getLocationOnScreen(at)
                val l = (x - at[0]).toFloat(); val t = (y - at[1]).toFloat(); val r = RADIUS.dp.toFloat()
                hole.addRoundRect(l, t, l + card.width, t + card.height, r, r, Path.Direction.CW)
            }
            c.drawPath(hole, paint)
        }
    }

    private fun detach(v: View) {
        val host = v.parent as? ViewGroup
        runCatching { if (host != null) host.removeView(v) else wm.removeView(v) }
    }

    private fun fadeOut(v: View) {
        v.animate().cancel()
        v.animate().alpha(0f).setDuration(FADE).withEndAction { detach(v) }.start()
        // I tilfelle animasjonen ikke får gå (f.eks. skjermen slås av): fjern det uansett
        main.postDelayed({ if (v.isAttachedToWindow) detach(v) }, FADE + 600)
    }

    private fun remove() {
        val v = view
        view = null; lp = null
        updateShade()
        if (v == null) return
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
        p.width = measure(box)
        runCatching { wm.updateViewLayout(box, p) }
    }

    private fun fill(box: LinearLayout, call: CarPhone.Call) {
        box.removeAllViews()
        val ring = call.state == "ring"
        box.addView(avatar(call), LinearLayout.LayoutParams(72.dp, 72.dp).apply { rightMargin = 20.dp })

        val txt = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        txt.addView(
            if (!ring && call.startedAt > 0) Chronometer(ctx).apply {
                base = call.startedAt; format = "In a call · %s"; start()
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f); setTextColor(0xB3FFFFFF.toInt())
                minWidth = 170.dp     // klokka blir lengre etter en time; vinduets bredde står fast
            } else ctx.label(if (ring) "Incoming call" else "In a call", 16f, 0xB3FFFFFF.toInt()))
        txt.addView(line(call.name.ifBlank { "Phone" }, 24f, Color.WHITE, true))
        val detail = listOf(call.kind, call.number).filter { it.isNotBlank() }.joinToString(" · ")
        if (detail.isNotEmpty()) txt.addView(line(detail, 17f, 0xE6FFFFFF.toInt()))
        if (ring && call.last.isNotBlank()) txt.addView(line(call.last, 15f, 0x99FFFFFF.toInt()))
        box.addView(txt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = 32.dp })

        if (ring) box.addView(button("Answer", 0xFF2E9E4F.toInt()) { CarPhone.send("answer") })
        box.addView(button(if (ring) "Decline" else "Hang up", 0xFFD23B34.toInt()) { CarPhone.send("end") })
        // Liten lukkeknapp: vinduet bort, samtalen fortsetter
        box.addView(ctx.label("✕", 19f, 0xB3FFFFFF.toInt(), true).apply {
            gravity = Gravity.CENTER; setPadding(19.dp, 15.dp, 17.dp, 15.dp)
            setOnClickListener { hiddenFor = call.state; remove() }
        })
    }

    private fun line(text: String, sp: Float, color: Int, bold: Boolean = false) =
        ctx.label(text, sp, color, bold).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; maxWidth = 408.dp }

    /** Kontaktbildet, eller forbokstaven (en telefon når det bare er et nummer). */
    private fun avatar(call: CarPhone.Call): View {
        val bmp = call.photo.takeIf { it.isNotBlank() }?.let { p ->
            runCatching { Base64.decode(p, Base64.NO_WRAP).let { BitmapFactory.decodeByteArray(it, 0, it.size) } }.getOrNull()
        }
        if (bmp != null) return ImageView(ctx).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageDrawable(RoundedBitmapDrawableFactory.create(resources, bmp).apply { isCircular = true })
        }
        val letter = call.name.trim().firstOrNull()?.takeIf { it.isLetter() }?.uppercase() ?: "☎"
        return ctx.label(letter, 30f, Color.WHITE, true).apply { gravity = Gravity.CENTER; background = rounded(0x33FFFFFF, 36) }
    }

    private fun button(text: String, color: Int, click: () -> Unit): TextView = ctx.label(text, 20f, Color.WHITE, true).apply {
        gravity = Gravity.CENTER
        setPadding(31.dp, 18.dp, 31.dp, 18.dp)
        background = rounded(color, 29)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = 12.dp }
        setOnClickListener { click() }
    }
}

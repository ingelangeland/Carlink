package no.carlink

import android.content.Context
import android.graphics.PixelFormat
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/** Lite samtalevindu øverst på skjermen, over alle apper: hvem det er, og Svar / Avvis / Legg på. */
class CallWindow(service: Context, private val wm: WindowManager) {
    private val ctx = UiScale.wrap(service)
    private var view: View? = null
    private var shown: CarPhone.Call? = null
    private var hiddenFor: String? = null

    /** Vis (eller skjul med null). Gir true hvis vinduet ble lagt til på nytt (da må museprikken legges øverst igjen). */
    fun show(call: CarPhone.Call?): Boolean {
        if (call == shown) return false
        shown = call
        remove()
        if (call == null) { hiddenFor = null; return false }
        if (hiddenFor == call.state) return false
        val t = Ambient.theme.value
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(24.dp, 14.dp, 14.dp, 14.dp)
            background = rounded(Ambient.alpha(Ambient.deep(t.dark), 0xF5), 28, 0x40FFFFFF)
        }
        val txt = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        txt.addView(ctx.label(if (call.state == "ring") "Incoming call" else "In a call", 13f, 0xB3FFFFFF.toInt()))
        txt.addView(ctx.label(call.name.ifBlank { "Phone" }, 20f, 0xFFFFFFFF.toInt(), true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; maxWidth = 340.dp })
        box.addView(txt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = 28.dp })
        if (call.state == "ring") box.addView(button("Answer", 0xFF2E9E4F.toInt()) { CarPhone.send("answer") })
        box.addView(button(if (call.state == "ring") "Decline" else "Hang up", 0xFFD23B34.toInt()) { CarPhone.send("end") })
        // Liten lukkeknapp: vinduet bort, samtalen fortsetter
        box.addView(ctx.label("✕", 16f, 0xB3FFFFFF.toInt(), true).apply {
            gravity = Gravity.CENTER; setPadding(16.dp, 12.dp, 14.dp, 12.dp)
            setOnClickListener { hiddenFor = call.state; remove() }
        })
        val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = 78.dp
        }
        // Android gir slike vinduer en fast bredde hvis den ikke er oppgitt, og da ble lukkekrysset klemt bort
        box.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        lp.width = box.measuredWidth
        return runCatching { wm.addView(box, lp); view = box; true }.getOrDefault(false)
    }

    private fun remove() { view?.let { v -> runCatching { wm.removeView(v) } }; view = null }

    private fun button(text: String, color: Int, click: () -> Unit): TextView = ctx.label(text, 17f, 0xFFFFFFFF.toInt(), true).apply {
        gravity = Gravity.CENTER
        setPadding(26.dp, 15.dp, 26.dp, 15.dp)
        background = rounded(color, 24)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = 10.dp }
        setOnClickListener { click() }
    }
}

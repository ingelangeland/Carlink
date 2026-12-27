package no.carlink

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import no.carlink.label as plainLabel

/**
 * En ny notifikasjon fra telefonen (eier, 13. desember): samme oppsett og sted som samtalevinduet, men en fjerdedel mindre og uten
 * at resten av skjermen dempes – den er ikke like viktig som en samtale. Bort av seg selv etter noen sekunder.
 * «Open» åpner lista over notifikasjoner (en melding: selve samtalen), «Dismiss» fjerner den. Innholdet skrives aldri i loggen.
 */
class NotifWindow(private val service: Context, private val wm: WindowManager) {
    /** Tekststørrelsen leses på nytt hver gang vinduet bygges. */
    private var ctx = UiScale.wrap(service)
    /** Utseendet leses når vinduet bygges, og står så lenge det samme vinduet står. (Denne klassen lages bare når musetjenesten starter.) */
    private var sr = CarLook.showroom(ctx)
    private fun Context.label(text: CharSequence, sp: Float, color: Int, bold: Boolean = false): TextView =
        if (sr) ShowroomWindow.label(this, text, sp, color, bold) else plainLabel(text, sp, color, bold)
    private val main = Handler(Looper.getMainLooper())
    private var view: LinearLayout? = null
    private var back: Back? = null
    private var lp: WindowManager.LayoutParams? = null
    private var shown: CarNotifs.Notif? = null
    private companion object { const val FADE = 350L; const val STAY = 7000L; const val PAD = 70; const val EDGE = 66; const val S = 0.75f }
    private val hideLater = Runnable { remove() }

    val showing get() = view != null

    /** Vis [new] (bytter innholdet om et kort alt er framme). Gir true hvis vinduet ble lagt til på nytt. */
    fun show(new: CarNotifs.Notif): Boolean {
        val n = MsgCard.join(shown, new)
        shown = n
        main.removeCallbacks(hideLater); main.postDelayed(hideLater, STAY)
        view?.let { box -> fill(box, n); lp?.let { p -> p.width = measure(box); runCatching { wm.updateViewLayout(box, p) } }; return false }
        ctx = UiScale.fresh(service, ctx)
        sr = CarLook.showroom(ctx)
        val box = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(6.dp, 4.dp, 3.dp, 4.dp); if (sr) ShowroomWindow.open(this) }
        fill(box, n)
        val p = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = 86.dp
        }
        p.width = measure(box)
        val b = Back(box).apply { alpha = 0f }
        val full = WindowManager.LayoutParams.MATCH_PARENT
        val bp = WindowManager.LayoutParams(full, full, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT)
        if (runCatching { wm.addView(b, bp) }.isFailure) { shown = null; return false }
        box.alpha = 0f
        if (runCatching { wm.addView(box, p) }.isFailure) { detach(b); shown = null; return false }
        view = box; back = b; lp = p
        for (v in listOf(b, box)) v.animate().alpha(1f).setDuration(FADE).start()
        box.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> back?.let { s -> s.post { s.invalidate() } } }
        return true
    }

    /** Bort (f.eks. når en samtale kommer, eller bilen rygger). */
    fun hide() = remove()

    /**
     * Bare det mørke feltet rundt kortet – ingen demping av skjermen. Feltet kjenner sitt eget [card]: det tegnes på nytt omtrent hvert
     * sekund (SoftPanel), også mens det toner ut, og da er [view] alt null – før ble feltet tomt midt i uttoningen (et blink).
     */
    private inner class Back(private val card: View) : View(ctx) {
        init { contentDescription = JoyMouseService.PASSIVE }
        private val panel = (if (sr) SoftPanel.showroom(EDGE.dp.toFloat()) else SoftPanel(EDGE.dp.toFloat(), peak = 235, glowX = 0.3f, glow = 45)).also { it.callback = this }
        private val at = IntArray(2); private val me = IntArray(2)
        override fun verifyDrawable(who: android.graphics.drawable.Drawable) = who === panel || super.verifyDrawable(who)
        override fun onDraw(c: Canvas) {
            if (card.width == 0) return
            card.getLocationOnScreen(at); getLocationOnScreen(me)
            val l = at[0] - me[0]; val t = at[1] - me[1]; val pad = PAD.dp
            panel.setBounds(l - pad, t - pad, l + card.width + pad, t + card.height + pad)
            panel.draw(c)
        }
    }

    /**
     * Fjernes med en gang (removeViewImmediate): med vanlig removeView rekker Android å tegne vinduet én gang til etter at grafikklaget er
     * borte, og da uten gjennomsiktigheten – kortet lyste opp i full styrke i ett bilde etter at det var tonet ut.
     */
    private fun detach(v: View) {
        val host = v.parent as? ViewGroup
        runCatching { if (host != null) host.removeView(v) else wm.removeViewImmediate(v) }
    }

    private fun remove() {
        main.removeCallbacks(hideLater)
        val v = view; val b = back
        view = null; back = null; lp = null; shown = null
        for (x in listOfNotNull(b, v)) {
            x.animate().cancel()
            x.animate().alpha(0f).setDuration(FADE).withEndAction { detach(x) }.start()
            main.postDelayed({ if (x.isAttachedToWindow) detach(x) }, FADE + 600)
        }
    }

    private fun measure(box: View): Int { box.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED); return box.measuredWidth }

    private val tints = intArrayOf(0xFF4F7CC4.toInt(), 0xFF3E9B7E.toInt(), 0xFFB0699B.toInt(), 0xFFC0803F.toInt(), 0xFF7E6BC4.toInt(), 0xFF4796AC.toInt())
    private fun tint(app: String) = tints[Math.floorMod(app.hashCode(), tints.size)]

    private fun fill(box: LinearLayout, n: CarNotifs.Notif) {
        box.removeAllViews()
        val color = tint(n.app)
        val size = (76 * S).toInt()
        // Appens eget ikon fra telefonen (3.2.0), ellers bokstaven som før
        val icon = AppIcons.get(ctx, n.pkg)
        val badge: View = if (icon != null) android.widget.ImageView(ctx).apply {
            setImageBitmap(icon); scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            background = rounded(0x33FFFFFF, size / 4); clipToOutline = true; setPadding((6 * S).toInt().dp, (6 * S).toInt().dp, (6 * S).toInt().dp, (6 * S).toInt().dp)
        } else ctx.label(n.app.trim().firstOrNull()?.uppercase() ?: "•", 32f * S, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; background = if (sr) Ball(color, tight = true) else rounded(color, size / 2)
        }
        box.addView(badge, LinearLayout.LayoutParams(size.dp, size.dp).apply { rightMargin = (22 * S).toInt().dp })
        val txt = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val head = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(View(ctx).apply { background = rounded(color, 3) }, LinearLayout.LayoutParams(6.dp, 6.dp).apply { rightMargin = 6.dp })
        head.addView(ctx.label(MsgCard.head(n), 13f * S, Color.WHITE, true))
        txt.addView(head)
        txt.addView(line(n.title.ifBlank { n.app }, 29f * S, true))
        if (n.text.isNotBlank()) txt.addView(line(n.text.replace('\n', ' '), 16f * S))
        box.addView(txt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = (36 * S).toInt().dp })
        box.addView(button("Open", 0x46FFFFFF) {
            remove()
            runCatching {
                ctx.startActivity(android.content.Intent(ctx, ReceiverActivity::class.java).putExtra("show", if (n.conv.isBlank()) "notifs" else "messages").putExtra("conv", n.conv)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
            }
        })
        box.addView(button("Dismiss", 0x28FFFFFF) { CarNotifs.dismiss(n.id); remove() })   // en melding blir liggende i Messages
        // Ingen kryss (eier, 20. desember 2026): varselet går av seg selv, eller med Hjem / Meny
    }

    private fun line(text: String, sp: Float, bold: Boolean = false) =
        ctx.label(text, sp, Color.WHITE, bold).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; maxWidth = (408 * S).toInt().dp }

    private fun button(text: String, color: Int, click: () -> Unit): TextView = (if (sr) ShowroomWindow.button(ctx, text, 20f * S, Plate.grey(15f)) else ctx.label(text, 20f * S, Color.WHITE, true)).apply {
        gravity = Gravity.CENTER
        minWidth = (128 * S).toInt().dp
        setPadding((30 * S).toInt().dp, (17 * S).toInt().dp, (30 * S).toInt().dp, (17 * S).toInt().dp)
        if (!sr) background = rounded(color, (28 * S).toInt())
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = (12 * S).toInt().dp }
        setOnClickListener { click() }
    }
}

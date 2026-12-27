package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import no.carlink.launcher.R
import no.carlink.label as plainLabel

/** Dørene slik bilen melder dem: «rxData:a 4 80 XX …», der hver dør har sin bit i XX (bekreftet i loggen 10. desember). */
object Doors {
    const val FL = 0x80; const val FR = 0x40; const val RL = 0x20; const val RR = 0x10; const val BOOT = 0x08
    const val ALL = FL or FR or RL or RR or BOOT
    private const val ORIGINAL = "com.spd.aircondition"

    fun on(ctx: Context) = ctx.prefs().getBoolean("doorCard", true)

    fun names(mask: Int) = listOf(FL to "Driver's door", FR to "Passenger door", RL to "Rear left door", RR to "Rear right door", BOOT to "Boot")
        .filter { mask and it.first != 0 }.map { it.second }

    /**
     * Bilskjermens eget varsel (samme program som klimapanelet) av eller på. Det slås først av når CarLinks varsel
     * har vist seg å virke, og på igjen når valget slås av. Kan alltid angres: programmet slettes ikke.
     */
    fun original(ctx: Context, show: Boolean) {
        val app = ctx.applicationContext
        Thread {
            val out = if (show) Root.run("pm enable $ORIGINAL")
                else Root.run("pm disable-user --user 0 $ORIGINAL; am force-stop $ORIGINAL")
            val ok = out != null && (if (show) "enabled" in out else "disabled" in out)
            AppLog.i("app", "the car screen's own door warning ${if (show) "on" else "off"}: ${if (ok) "done" else "failed (${out?.trim()?.take(120)})"}")
            if (ok) app.prefs().edit().putBoolean("doorOriginalOff", !show).apply()
        }.start()
    }

    /** CarLinks varsel er vist: nå kan originalen bort. */
    fun cardShown(ctx: Context) {
        val p = ctx.prefs()
        if (DemoFeeder.active || p.getBoolean("doorOriginalOff", false)) return
        original(ctx, false)
    }
}

/** Varsel midt på skjermen når en dør eller bagasjeluken er åpen: bilen til venstre, teksten til høyre. */
class DoorWindow(service: Context, private val wm: WindowManager, private val layer: () -> FrameLayout? = { null }) {
    private val base = service
    /** Tekststørrelsen leses på nytt hver gang varselet bygges. */
    private var ctx = UiScale.wrap(service)
    private val main = Handler(Looper.getMainLooper())
    private var view: View? = null
    /** Er dørmeldingen (kortet eller stripen) på skjermen nå? */
    val showing get() = view != null
    /** Det mørke laget bak kortet. */
    private var dim: View? = null
    private companion object { const val FADE = 400L }
    private var cardW = 0
    private var cardH = 0
    private var panel: SoftPanel? = null
    private var wanted = 0
    private var side = Doors.FL
    private val timeout = Runnable { hide() }

    /** [opened] = det som nettopp ble åpnet (bestemmer hvilken side av bilen som vises). [added] kalles når vinduet er nytt. */
    fun show(mask: Int, opened: Int, reversing: Boolean = false, added: () -> Unit) {
        wanted = mask
        if (reversing) { showStrip(added); return }
        if (strip) hideView()
        // Laget det lå i (musepekerens) er borte: begynn på nytt
        if (view?.isAttachedToWindow == false) hideView(now = true)
        val last = listOf(Doors.BOOT, Doors.FL, Doors.FR, Doors.RL, Doors.RR)
        val pick = if (opened != 0) opened else if (mask and side != 0) side else mask
        side = last.first { pick and it != 0 }
        main.removeCallbacks(timeout)
        // Står til alt er lukket (eier, 12. desember). Bare i tilfelle meldingen om at det er lukket aldri kommer: borte etter 15 min.
        main.postDelayed(timeout, 15 * 60_000L)
        view?.let { v -> fill((v as FrameLayout).getChildAt(v.childCount - 1) as LinearLayout); return }
        val pt = Point(); @Suppress("DEPRECATION") wm.defaultDisplay.getRealSize(pt)
        // Det mørke feltet dekker nesten hele høyden og toner ut mot kantene; innholdet står midt i (eier, 12. desember)
        val w = (pt.x * 0.79f).toInt(); val h = pt.y
        cardW = pt.x; cardH = pt.y
        add(w, h, added)
    }

    /** Vises den lille stripen (under rygging)? */
    var strip = false; private set

    /** Under rygging: en smal stripe øverst, uten å gjøre skjermen mørkere, så ryggekameraet er fritt. Står til du er ferdig. */
    private fun showStrip(added: () -> Unit) {
        hideView(now = true)
        ctx = UiScale.fresh(base, ctx)
        val sr = CarLook.showroom(ctx)
        val bar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(22.dp, 10.dp, 26.dp, 10.dp)
            background = rounded(if (sr) 0xF20A0A0C.toInt() else Ambient.alpha(Ambient.deep(Ambient.theme.value.dark), 0xF2), 24, 0x8CFFFFFF.toInt())
            addView(View(ctx).apply { background = rounded(DoorCarView.ACCENT, 6) }, LinearLayout.LayoutParams(12.dp, 12.dp).apply { rightMargin = 14.dp })
            val open = Doors.names(wanted).joinToString(" · ") + " open"
            addView((if (sr) ShowroomWindow.label(ctx, open, 19f, Color.WHITE, true) else ctx.plainLabel(open, 19f, Color.WHITE, true)).apply { maxLines = 1 })
            setOnClickListener { hide() }
        }
        bar.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val lp = WindowManager.LayoutParams(bar.measuredWidth, bar.measuredHeight, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = 12.dp
        }
        if (runCatching { wm.addView(bar, lp) }.isFailure) return
        view = bar; strip = true
        main.postDelayed(timeout, 180_000)     // i tilfelle meldingen om at du er ute av revers uteblir
        added()
    }

    fun hide(now: Boolean = false) { wanted = 0; hideView(now) }

    /** Med en gang: med vanlig removeView kan Android tegne vinduet én gang til i full styrke etter uttoningen (et blink, se NotifWindow). */
    private fun detach(v: View) {
        val host = v.parent as? android.view.ViewGroup
        runCatching { if (host != null) host.removeView(v) else wm.removeViewImmediate(v) }
    }

    /** [now] = med en gang (ryggekameraet skal fram), ellers toner det mykt ut. */
    private fun hideView(now: Boolean = false) {
        main.removeCallbacks(timeout)
        for (v in listOfNotNull(view, dim)) {
            if (now || strip) detach(v)
            else {
                v.setOnClickListener(null); v.isClickable = false
                v.animate().cancel()
                v.animate().alpha(0f).setDuration(FADE).withEndAction { detach(v) }.start()
                // I tilfelle animasjonen ikke får gå (f.eks. skjermen slås av): fjern laget uansett
                main.postDelayed({ if (v.isAttachedToWindow) detach(v) }, FADE + 600)
            }
        }
        view = null; dim = null; strip = false
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun add(w: Int, h: Int, added: () -> Unit) {
        ctx = UiScale.fresh(base, ctx)
        val card = FrameLayout(ctx).apply { setOnClickListener { hide() } }
        val fill = FrameLayout.LayoutParams.MATCH_PARENT
        // Mørkt felt uten ramme, like mørkt bak teksten som bak bilen, som toner ut i dempingen rundt
        val soft = SoftPanel(h * 0.22f, peak = 255, color = 0xFF000000.toInt(), glow = 0)
        panel = soft
        card.background = soft
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        card.addView(row, FrameLayout.LayoutParams(fill, fill))
        fill(row)
        // Trykk går rett igjennom (feltet er stort nå: 79 % av bredden og hele høyden – kodegjennomgang 13. desember)
        val lp = WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.CENTER }
        // Resten av skjermen blir mørkere, men kartet og musikken går som vanlig, og trykk går rett igjennom.
        // Eget lag (ikke Androids egen demping, som kommer og går brått), så alt kan tone mykt inn og ut sammen.
        val shade = (if (CarLook.showroom(ctx)) SignShade(ctx) else View(ctx).apply { setBackgroundColor(SoftPanel.DIM) }).apply { contentDescription = JoyMouseService.PASSIVE }
        // Musepekerens lag ligger alltid over hele skjermen: legg varselet der (under prikken). Da slipper Android å opprette og
        // fjerne lag – skjermen kunne blinke når de ble borte (eier, 11. desember). Trykk går da rett igjennom varselet.
        layer()?.let { host ->
            shade.alpha = 0f; card.alpha = 0f
            host.addView(shade, 0, FrameLayout.LayoutParams(fill, fill))
            host.addView(card, 1, FrameLayout.LayoutParams(w, h, Gravity.CENTER))
            view = card; dim = shade
            for (v in listOf(shade, card)) v.animate().alpha(1f).setDuration(FADE).start()
            Doors.cardShown(base)
            return
        }
        val full = WindowManager.LayoutParams.MATCH_PARENT
        val shadeLp = WindowManager.LayoutParams(full, full, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT)
        shade.alpha = 0f; card.alpha = 0f
        if (runCatching { wm.addView(shade, shadeLp) }.isFailure) return
        if (runCatching { wm.addView(card, lp) }.isFailure) { runCatching { wm.removeView(shade) }; return }
        view = card; dim = shade
        for (v in listOf(shade, card)) v.animate().alpha(1f).setDuration(FADE).start()
        added()
        Doors.cardShown(base)
    }

    private fun fill(row: LinearLayout) {
        // Bilen og teksten er én gruppe som alltid står midt på varselet
        row.removeAllViews()
        val carW = (cardW * 0.36f).toInt(); val carH = (cardH * 0.48f).toInt()
        // Egne bilder (fra telefonen) vises hele; den mørke bakgrunnen deres går i ett med feltet rundt
        // Åpent på begge sider: ett bilde ovenfra som viser alt (eier, 13. desember), ellers bildene fra siden som veksler
        val top = OpenPhotoView.topFor(base, wanted)
        if (top != null || (CarViews.hasOpen(base) && OpenPhotoView.fits(base, wanted))) {
            val v = OpenPhotoView(ctx, wanted, side, top)
            v.corner?.let { panel?.color = it }
            row.addView(v, LinearLayout.LayoutParams(carW, carH))
        } else if (CarViews.has(base)) row.addView(CarPhotoView(ctx, wanted, side), LinearLayout.LayoutParams(carW, carH))
        else row.addView(DoorCarView(ctx, wanted, side), LinearLayout.LayoutParams((carW * 0.75f).toInt(), carH))
        row.addView(DoorText.build(ctx, wanted), LinearLayout.LayoutParams((cardW * 0.215f).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = (cardW * 0.036f).toInt() })
    }
}

/** Teksten i dørvarselet: varsel øverst, et punkt for hvert som er åpent, og hva du skal gjøre. All tekst i full styrke. */
private object DoorText {
    /** Showroom: smal, fet skrift og streker som toner ut. */
    private var sr = false
    private fun Context.label(text: CharSequence, sp: Float, color: Int, bold: Boolean = false): android.widget.TextView =
        if (sr) ShowroomWindow.label(this, text, sp, color, bold) else plainLabel(text, sp, color, bold)

    const val ORANGE = 0xFFFF9632.toInt()
    const val RED = 0xFFFF5046.toInt()

    fun build(ctx: Context, mask: Int): LinearLayout {
        sr = CarLook.showroom(ctx)
        val red = if (sr) ShowroomWindow.RED else RED
        val doors = Integer.bitCount(mask and (Doors.FL or Doors.FR or Doors.RL or Doors.RR))
        val boot = mask and Doors.BOOT != 0
        val head = "WARNING: " + when {
            doors > 1 && boot -> "DOORS & BOOT OPEN"; doors == 1 && boot -> "DOOR & BOOT OPEN"
            doors > 1 -> "DOORS OPEN"; doors == 1 -> "DOOR OPEN"; else -> "BOOT OPEN"
        }
        val foot = when {
            doors > 1 && boot -> "Close all doors and the boot before driving"; doors == 1 && boot -> "Close the door and the boot before driving"
            doors > 1 -> "Close all doors before driving"; doors == 1 -> "Close the door before driving"; else -> "Close the boot before driving"
        }
        val names = Doors.names(mask)
        val big = names.size <= 3
        val match = LinearLayout.LayoutParams.MATCH_PARENT; val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        col.addView(warn(ctx, head, 12.5f, true), LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = 8.dp })
        // Bredden til navnet: spalten i [DoorWindow.fill], uten punktet og «OPEN»
        val room = ctx.resources.displayMetrics.widthPixels * 0.215f - 30.dp
        names.forEach { n ->
            col.addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(0, if (big) 6.dp else 4.dp, 0, if (big) 6.dp else 4.dp)
                addView(View(ctx).apply { background = rounded(red, 4) }, LinearLayout.LayoutParams(7.dp, 7.dp).apply { rightMargin = 11.dp })
                addView(ctx.label(n, if (big) 18f else 16f, Color.WHITE, sr).apply { maxLines = 1; if (sr) ShowroomWindow.fit(this, room - 40.dp) }, LinearLayout.LayoutParams(0, wrap, 1f))
                addView(ctx.label("OPEN", if (big) 14.5f else 13f, red, true))
            }, LinearLayout.LayoutParams(match, wrap))
            col.addView(View(ctx).apply {
                if (sr) background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xB3FF5A50.toInt(), 0x40FF5A50, 0x00FF5A50))
                else setBackgroundColor(0x2DFFFFFF)
            }, LinearLayout.LayoutParams(match, 1))
        }
        col.addView(warn(ctx, foot, 13f, sr), LinearLayout.LayoutParams(match, wrap).apply { topMargin = 12.dp })
        return col
    }

    private fun warn(ctx: Context, text: String, sp: Float, bold: Boolean) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        addView(WarnIcon(ctx), LinearLayout.LayoutParams(14.dp, 13.dp).apply { rightMargin = 7.dp })
        addView(ctx.label(text, sp, ORANGE, bold))
    }

    /** Oransje varseltrekant med utropstegn. */
    private class WarnIcon(ctx: Context) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = Path()
        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            path.reset(); path.moveTo(w / 2, 0f); path.lineTo(w, h); path.lineTo(0f, h); path.close()
            p.color = ORANGE; p.style = Paint.Style.FILL; c.drawPath(path, p)
            p.color = Color.BLACK; p.strokeWidth = w * 0.13f; p.strokeCap = Paint.Cap.ROUND
            c.drawLine(w / 2, h * 0.38f, w / 2, h * 0.66f, p)
            c.drawCircle(w / 2, h * 0.83f, w * 0.07f, p)
        }
    }
}

/** Bildet av bilen, med de åpne dørene markert. */
private class DoorCarView(ctx: Context, private val mask: Int, side: Int) : View(ctx) {
    companion object {
        const val ACCENT = 0xFFFF9D2E.toInt()
        // Omrisset av dørene, som andel av bildets bredde og høyde (passasjersiden; førersiden er speilvendt). Streken stopper ved speilet.
        private val FRONT = floatArrayOf(0.1838f, 0.1019f, 0.206f, 0.0361f, 0.2427f, 0.0235f, 0.2508f, 0.1117f, 0.2589f, 0.2027f, 0.2553f, 0.2237f, 0.2271f, 0.2588f, 0.2078f, 0.3106f, 0.206f, 0.3428f, 0.2133f, 0.4198f, 
            0.2235f, 0.5178f, 0.2281f, 0.6018f, 0.2336f, 0.7139f, 0.1091f, 0.6508f, 0.1008f, 0.5458f, 0.0953f, 0.4338f, 0.0953f, 0.2938f, 0.1045f, 0.2546f, 0.1239f, 0.2069f)
        private val BACK = floatArrayOf(0.1138f, 0.1957f, 0.0935f, 0.2307f, 0.0879f, 0.2602f, 0.0676f, 0.284f, 0.052f, 0.305f, 0.0483f, 0.3498f, 0.0584f, 0.4198f, 0.0658f, 0.4828f, 0.0759f, 0.5598f, 0.0898f, 0.6298f, 
            0.1091f, 0.6508f, 0.1008f, 0.5458f, 0.0953f, 0.4338f, 0.0953f, 0.2938f, 0.1045f, 0.2546f, 0.1239f, 0.2069f)
        private val BOOT = floatArrayOf(.5f, .5748f, .3449f, .5829f, .172f, .5843f, .1537f, .5702f, .1484f, .5572f, .1336f, .2628f, .1438f, .2575f, .1603f, .2359f, .1817f, .2095f,
            .2065f, .1838f, .2451f, .1738f, .2968f, .1637f, .3876f, .1515f, .5f, .1437f, .6124f, .1515f, .7032f, .1637f, .7549f, .1738f, .7935f, .1838f, .8183f, .2095f,
            .8397f, .2359f, .8562f, .2575f, .8664f, .2628f, .8516f, .5572f, .8463f, .5702f, .828f, .5843f, .6551f, .5829f)
    }

    private val right = side == Doors.FR || side == Doors.RR
    private val rear = side == Doors.BOOT
    private val bmp: Bitmap? = runCatching {
        BitmapFactory.decodeResource(resources, if (rear) R.drawable.car_rear else if (right) R.drawable.car_right else R.drawable.car_left)
    }.getOrNull()
    private val shapes = when {
        rear -> listOf(BOOT)
        right -> listOfNotNull(FRONT.takeIf { mask and Doors.FR != 0 }, BACK.takeIf { mask and Doors.RR != 0 })
        else -> listOfNotNull(FRONT.takeIf { mask and Doors.FL != 0 }, BACK.takeIf { mask and Doors.RL != 0 })
    }
    private val dst = RectF()
    private val pic = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
    private val path = Path()

    override fun onDraw(c: Canvas) {
        val b = bmp ?: return
        val k = minOf(width / b.width.toFloat(), height / b.height.toFloat())
        val w = b.width * k; val h = b.height * k
        dst.set((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
        c.drawBitmap(b, null, dst, pic)
        for (s in shapes) {
            path.reset()
            for (i in s.indices step 2) {
                val x = dst.left + (if (!right && !rear) 1f - s[i] else s[i]) * w; val y = dst.top + s[i + 1] * h
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            if (rear) path.close()
            line.strokeWidth = 1.7f * resources.displayMetrics.density; line.color = ACCENT   // tynn strek – teksten er viktigst
            c.drawPath(path, line)
        }
    }
}

/**
 * Bilen tegnet med egne bilder (CarViews): årstidens skrå bilder, eller bilder fra siden og bakfra. Bildet forfra/fra siden
 * viser førersiden og speilvendes for passasjersiden; bildet bakfra viser bagasjeluka. Det som er åpent, gløder i fargen fra
 * coveret – sterkest midt på og svakere mot kantene. Er noe åpent på flere sider, toner bildet mykt mellom dem.
 */
private class CarPhotoView(ctx: Context, private val mask: Int, first: Int) : View(ctx) {
    /** Omriss i bildets egne punkter (bildet er [w]×[h] da de ble målt). */
    private class Shapes(val w: Float, val h: Float, val frontDoor: FloatArray, val backDoor: FloatArray, val boot: FloatArray)

    private companion object {
        // Skrå bilder (1152×864), målt på pressebildene
        val ANGLED_FRONT = Shapes(1152f, 864f,
            floatArrayOf(618f, 388f, 640f, 355f, 680f, 320f, 725f, 300f, 788f, 296f, 790f, 385f, 815f, 390f, 817f, 560f, 720f, 575f, 620f, 590f, 615f, 480f),
            floatArrayOf(800f, 296f, 870f, 300f, 910f, 315f, 945f, 340f, 958f, 360f, 975f, 395f, 973f, 445f, 960f, 470f, 947f, 500f, 942f, 552f, 880f, 558f, 817f, 562f, 815f, 390f, 800f, 385f),
            FloatArray(0))
        val ANGLED_REAR = Shapes(1152f, 864f,
            floatArrayOf(265f, 385f, 285f, 350f, 310f, 330f, 360f, 307f, 400f, 297f, 415f, 297f, 395f, 350f, 380f, 395f, 362f, 400f, 360f, 500f, 358f, 590f, 280f, 585f, 200f, 575f, 198f, 480f, 200f, 405f, 240f, 395f),
            floatArrayOf(412f, 297f, 480f, 294f, 530f, 300f, 560f, 320f, 578f, 350f, 582f, 368f, 575f, 405f, 560f, 440f, 530f, 470f, 510f, 482f, 490f, 515f, 480f, 560f, 475f, 578f, 420f, 585f, 362f, 592f, 362f, 400f, 382f, 395f, 398f, 350f),
            floatArrayOf(785f, 392f, 830f, 375f, 900f, 365f, 1000f, 362f, 1045f, 368f, 1055f, 400f, 1050f, 440f, 1048f, 490f, 1000f, 497f, 900f, 500f, 820f, 492f, 800f, 470f, 795f, 430f))
        // Bilder fra siden (førersiden, fronten til høyre) og rett bakfra, som andel av bredde og høyde
        val SIDE = Shapes(1f, 1f,
            floatArrayOf(.4514f, .8256f, .4486f, .6744f, .4429f, .4651f, .4393f, .2791f, .4429f, .0698f, .5429f, .0744f, .5929f, .1279f,
                .6286f, .2093f, .6464f, .2791f, .6914f, .3953f, .6943f, .5814f, .6929f, .7674f, .6871f, .8256f),
            floatArrayOf(.2179f, .2395f, .25f, .1628f, .3f, .0977f, .3571f, .0698f, .4343f, .0651f, .4414f, .2791f, .4471f, .4651f, .4514f, .6744f,
                .4529f, .8256f, .3714f, .8186f, .2929f, .8093f, .29f, .6977f, .2821f, .6395f, .2643f, .593f, .2464f, .5395f, .2321f, .4651f, .2229f, .3721f),
            FloatArray(0))
        val REAR = Shapes(1f, 1f, FloatArray(0), FloatArray(0),
            floatArrayOf(.1739f, .2471f, .5f, .2412f, .8261f, .2471f, .8304f, .3529f, .8304f, .5294f, .8174f, .5647f, .5f, .5706f, .1826f, .5647f, .1696f, .5294f, .1696f, .3529f))
        const val SHOW_MS = 2600L
        const val FADE_MS = 500L
    }

    /** Hvilket bilde ([rear] = bakfra), om det er speilvendt (høyre side), og hva som gløder på det. */
    private class Look(val rear: Boolean, val right: Boolean, val doors: Int)

    private val set = CarViews.current(ctx)
    private val left = mask and (Doors.FL or Doors.RL)
    private val rightSide = mask and (Doors.FR or Doors.RR)
    private val boot = mask and Doors.BOOT

    private val looks: List<Look> = when {
        // Skrå bilder: bildet bakfra viser både dørene på den ene siden og bagasjeluka – vis dem sammen
        set?.angled == true && boot != 0 -> buildList {
            if (left != 0 || rightSide == 0) add(Look(true, false, left or boot))
            if (rightSide != 0) add(Look(true, true, rightSide or boot))
        }
        else -> buildList {
            if (left != 0) add(Look(false, false, left))
            if (rightSide != 0) add(Look(false, true, rightSide))
            if (boot != 0) add(Look(true, false, boot))
        }.ifEmpty { listOf(Look(false, false, 0)) }
    }.let { l ->
        // Det som nettopp ble åpnet, først
        val i = l.indexOfFirst { it.doors and first != 0 }
        if (i > 0) listOf(l[i]) + (l - l[i]) else l
    }

    /** Et bilde, og den delen av det der bilen er (resten er gjennomsiktig). */
    private class Pic(val bmp: Bitmap, val crop: android.graphics.Rect, val shapes: Shapes)

    private fun load(which: String, shapes: Shapes): Pic? {
        val b = runCatching { CarViews.path(context, which)?.let { BitmapFactory.decodeFile(it) } }.getOrNull() ?: return null
        return Pic(b, opaque(b), shapes)
    }

    /** Hvor bilen er i bildet: alt som ikke er gjennomsiktig. */
    private fun opaque(b: Bitmap): android.graphics.Rect {
        if (!b.hasAlpha()) return android.graphics.Rect(0, 0, b.width, b.height)
        val w = b.width; val h = b.height; val row = IntArray(w)
        var top = h; var bottom = -1; var left = w; var right = -1
        for (y in 0 until h step 2) {
            b.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w step 2) if (row[x] ushr 24 > 24) { if (y < top) top = y; bottom = y; if (x < left) left = x; if (x > right) right = x }
        }
        return if (bottom < 0) android.graphics.Rect(0, 0, w, h) else android.graphics.Rect(maxOf(0, left - 2), maxOf(0, top - 2), minOf(w, right + 3), minOf(h, bottom + 3))
    }

    private val front: Pic? = set?.let { load(it.front, if (it.angled) ANGLED_FRONT else SIDE) }
    private val rear: Pic? = set?.let { load(it.rear, if (it.angled) ANGLED_REAR else REAR) }

    private val pic = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val dst = RectF()
    private var index = 0
    private var fade = 1f
    private var startedAt = 0L

    private val tick = object : Runnable {
        override fun run() {
            if (!isAttachedToWindow) return
            if (looks.size > 1) {
                val t = android.os.SystemClock.uptimeMillis() - startedAt
                val step = SHOW_MS + FADE_MS
                index = ((t / step) % looks.size).toInt()
                val inStep = t % step
                fade = if (inStep < SHOW_MS) 1f else 1f - (inStep - SHOW_MS) / FADE_MS.toFloat()
                invalidate(); postOnAnimation(this)
            } else { invalidate(); postDelayed(this, 500) }    // gløden følger coverfargen
        }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); startedAt = android.os.SystemClock.uptimeMillis(); post(tick) }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        drawLook(c, looks[index], fade)
        if (fade < 1f) drawLook(c, looks[(index + 1) % looks.size], 1f - fade)
    }

    private fun drawLook(c: Canvas, look: Look, alpha: Float) {
        val p = (if (look.rear) rear else front) ?: return
        val cw = p.crop.width().toFloat(); val ch = p.crop.height().toFloat()
        val k = minOf(width * 0.96f / cw, height * 0.84f / ch)
        val w = cw * k; val h = ch * k
        dst.set((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)   // midt på
        val a = (alpha * 255).toInt()
        // Skygge under bilen
        shadow.shader = android.graphics.RadialGradient(dst.centerX(), dst.bottom, w * 0.5f, intArrayOf(0xB0000000.toInt(), 0x00000000), null, android.graphics.Shader.TileMode.CLAMP)
        shadow.alpha = a
        c.save(); c.scale(1f, 0.10f, dst.centerX(), dst.bottom); c.drawCircle(dst.centerX(), dst.bottom, w * 0.5f, shadow); c.restore()
        c.save()
        if (look.right) c.scale(-1f, 1f, dst.centerX(), 0f)
        pic.alpha = a
        c.drawBitmap(p.bmp, p.crop, dst, pic)
        val s = p.shapes
        // Speilvendt viser bildet høyre side: da er det høyre dører som skal gløde
        val d = look.doors
        val open = listOfNotNull(
            s.frontDoor.takeIf { d and (if (look.right) Doors.FR else Doors.FL) != 0 },
            s.backDoor.takeIf { d and (if (look.right) Doors.RR else Doors.RL) != 0 },
            s.boot.takeIf { d and Doors.BOOT != 0 })
        // Punkt i bildet → punkt på skjermen
        val sx = p.bmp.width / s.w; val sy = p.bmp.height / s.h
        fun px(x: Float) = dst.left + (x * sx - p.crop.left) * k
        fun py(y: Float) = dst.top + (y * sy - p.crop.top) * k
        val accent = Ambient.theme.value.accent
        for (poly in open) {
            if (poly.size < 6) continue
            path.reset()
            var cx = 0f; var cy = 0f
            for (i in poly.indices step 2) {
                val x = px(poly[i]); val y = py(poly[i + 1]); cx += x; cy += y
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            val n = poly.size / 2; cx /= n; cy /= n
            var r = 1f
            for (i in poly.indices step 2) r = maxOf(r, kotlin.math.hypot(px(poly[i]) - cx, py(poly[i + 1]) - cy))
            // Sterkest midt på døra, svakere mot kantene
            val light = androidx.core.graphics.ColorUtils.blendARGB(accent, Color.WHITE, 0.25f)
            glow.shader = android.graphics.RadialGradient(cx, cy, r,
                intArrayOf(androidx.core.graphics.ColorUtils.setAlphaComponent(light, (170 * alpha).toInt()),
                    androidx.core.graphics.ColorUtils.setAlphaComponent(accent, (90 * alpha).toInt()),
                    androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 0)),
                floatArrayOf(0f, 0.55f, 1f), android.graphics.Shader.TileMode.CLAMP)
            c.save(); c.clipPath(path); c.drawPaint(glow); c.restore()
        }
        c.restore()
    }
}

/**
 * Bilen med akkurat det som er åpent (egne bilder: fordør, bakdør, bagasjeluke, sett fra førersiden; speilvendt for høyre side).
 * Ingen glød – bildet viser selv hva som er åpent. Bildets kanter toner mykt over i varselet. Er dører åpne på begge sider,
 * toner det mellom de to bildene.
 */
private class OpenPhotoView(ctx: Context, mask: Int, first: Int, top: String? = null) : View(ctx) {
    companion object {
        private fun codes(mask: Int): List<kotlin.Pair<String, Boolean>> {
            val b = if (mask and Doors.BOOT != 0) "B" else ""
            val left = (if (mask and Doors.FL != 0) "F" else "") + (if (mask and Doors.RL != 0) "R" else "")
            val right = (if (mask and Doors.FR != 0) "F" else "") + (if (mask and Doors.RR != 0) "R" else "")
            return buildList {
                if (left.isNotEmpty()) add(left + b to false)
                if (right.isNotEmpty()) add(right + b to true)
                if (isEmpty() && b.isNotEmpty()) add(b to false)
            }
        }
        /** Bildet ovenfra når det er åpne dører på begge sider (null = ikke begge sider, eller ingen bilder). */
        fun topFor(ctx: Context, mask: Int): String? = if (!CarViews.hasTop(ctx)) null else CarViews.topPicture(ctx,
            mask and Doors.FL != 0, mask and Doors.RL != 0, mask and Doors.FR != 0, mask and Doors.RR != 0, mask and Doors.BOOT != 0)
        /** Finnes det et bilde for alt som er åpent? */
        fun fits(ctx: Context, mask: Int) = codes(mask).let { c -> c.isNotEmpty() && c.all { CarViews.openPicture(ctx, it.first) != null } }
        private const val SHOW_MS = 2600L
        private const val FADE_MS = 500L
    }

    private class Look(val bmp: Bitmap, val mirror: Boolean)

    private val looks: List<Look> = if (top != null) listOfNotNull(runCatching { BitmapFactory.decodeFile(top) }.getOrNull()?.let { Look(it, false) })
    else codes(mask).let { c ->
        // Siden som nettopp ble åpnet, først
        val right = first == Doors.FR || first == Doors.RR
        if (c.size > 1 && right) c.reversed() else c
    }.mapNotNull { (code, mirror) ->
        // Høyre side: eget bilde av høyre side hvis det finnes (ikke speilvendt), ellers venstrebildet speilvendt som før
        (if (mirror) CarViews.openPictureRight(ctx, code)?.let { p -> runCatching { BitmapFactory.decodeFile(p) }.getOrNull() }?.let { Look(it, false) } else null)
            ?: CarViews.openPicture(ctx, code)?.let { p -> runCatching { BitmapFactory.decodeFile(p) }.getOrNull() }?.let { Look(it, mirror) }
    }

    /** Fargen i hjørnet av bildet (bakgrunnen rundt bilen), så feltet rundt kan få nøyaktig samme farge. */
    val corner: Int? = looks.firstOrNull()?.bmp?.let { b -> runCatching { b.getPixel(minOf(3, b.width - 1), minOf(3, b.height - 1)) or 0xFF000000.toInt() }.getOrNull() }

    private val pic = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()
    private var index = 0
    private var fade = 1f
    private var startedAt = 0L

    private val tick = object : Runnable {
        override fun run() {
            if (!isAttachedToWindow || looks.size < 2) return
            val t = android.os.SystemClock.uptimeMillis() - startedAt
            val step = SHOW_MS + FADE_MS
            index = ((t / step) % looks.size).toInt()
            val inStep = t % step
            fade = if (inStep < SHOW_MS) 1f else 1f - (inStep - SHOW_MS) / FADE_MS.toFloat()
            invalidate(); postOnAnimation(this)
        }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); startedAt = android.os.SystemClock.uptimeMillis(); post(tick) }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        if (looks.isEmpty()) return
        draw(c, looks[index % looks.size], fade)
        if (fade < 1f) draw(c, looks[(index + 1) % looks.size], 1f - fade)
    }

    private fun draw(c: Canvas, look: Look, alpha: Float) {
        val b = look.bmp
        val k = minOf(width * 1.0f / b.width, height * 1.0f / b.height)
        val w = b.width * k; val h = b.height * k
        dst.set((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)   // midt på
        val layer = c.saveLayerAlpha(dst, (alpha * 255).toInt())
        if (look.mirror) { c.save(); c.scale(-1f, 1f, dst.centerX(), 0f); c.drawBitmap(b, null, dst, pic); c.restore() }
        else c.drawBitmap(b, null, dst, pic)
        // Bildet vises helt, uten at noe toner inn i bilen (eier, 12. desember): feltet rundt har samme farge som bakgrunnen
        c.restoreToCount(layer)
    }
}

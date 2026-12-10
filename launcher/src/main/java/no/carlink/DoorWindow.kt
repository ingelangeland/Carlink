package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import no.carlink.launcher.R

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
class DoorWindow(service: Context, private val wm: WindowManager) {
    private val base = service
    private val ctx = UiScale.wrap(service)
    private val main = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var wanted = 0
    private var side = Doors.FL
    private val timeout = Runnable { hide() }

    /** [opened] = det som nettopp ble åpnet (bestemmer hvilken side av bilen som vises). [added] kalles når vinduet er nytt. */
    fun show(mask: Int, opened: Int, added: () -> Unit) {
        wanted = mask
        val last = listOf(Doors.BOOT, Doors.FL, Doors.FR, Doors.RL, Doors.RR)
        val pick = if (opened != 0) opened else if (mask and side != 0) side else mask
        side = last.first { pick and it != 0 }
        main.removeCallbacks(timeout)
        main.postDelayed(timeout, if (DemoFeeder.active) 20_000 else 6_000)
        view?.let { v -> fill((v as FrameLayout).getChildAt(v.childCount - 1) as LinearLayout); return }
        val pt = Point(); @Suppress("DEPRECATION") wm.defaultDisplay.getRealSize(pt)
        val w = pt.x / 2; val h = pt.y / 2   // halve bredden og halve høyden = en firedel av skjermen
        add(w, h, added)
    }

    fun hide() {
        wanted = 0
        main.removeCallbacks(timeout)
        view?.let { v -> runCatching { wm.removeView(v) } }
        view = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun add(w: Int, h: Int, added: () -> Unit) {
        val r = 28.dp.toFloat()
        val card = FrameLayout(ctx).apply {
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, r)
            }
            setOnClickListener { hide() }
        }
        val fill = FrameLayout.LayoutParams.MATCH_PARENT
        val deep = Ambient.deep(Ambient.theme.value.dark)
        // Tett kort, litt lysere enn skjermen bak (som gjøres mørkere), med tydelig kant
        card.background = rounded(androidx.core.graphics.ColorUtils.blendARGB(deep, Color.WHITE, 0.10f), 28, 0x8CFFFFFF.toInt())
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(22.dp, 18.dp, 26.dp, 18.dp) }
        card.addView(row, FrameLayout.LayoutParams(fill, fill))
        fill(row)
        val lp = WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or WindowManager.LayoutParams.FLAG_DIM_BEHIND, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.CENTER
            dimAmount = 0.5f      // resten av skjermen blir mørkere, men kartet og musikken går som vanlig
        }
        if (runCatching { wm.addView(card, lp) }.isFailure) return
        view = card
        card.alpha = 0f; card.animate().alpha(1f).setDuration(160).start()
        added()
        Doors.cardShown(base)
    }

    private fun fill(row: LinearLayout) {
        row.removeAllViews()
        row.addView(DoorCarView(ctx, wanted, side), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.5f))
        val names = Doors.names(wanted)
        val txt = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        names.forEach { n ->
            txt.addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(View(ctx).apply { background = rounded(DoorCarView.ACCENT, 6) }, LinearLayout.LayoutParams(11.dp, 11.dp).apply { rightMargin = 12.dp })
                addView(ctx.label(n, if (names.size == 1) 22f else 18f, Color.WHITE, true))
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 5.dp })
        }
        txt.addView(ctx.label("Open", 16f, 0xCCFFFFFF.toInt()).apply { setPadding(23.dp, 0, 0, 0) })
        row.addView(txt, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = 20.dp })
    }
}

/** Bildet av bilen, med de åpne dørene markert. */
private class DoorCarView(ctx: Context, private val mask: Int, side: Int) : View(ctx) {
    companion object {
        const val ACCENT = 0xFFFF9D2E.toInt()
        // Omrisset av dørene, som andel av bildets bredde og høyde (førersiden; passasjersiden er speilvendt)
        private val FRONT = floatArrayOf(0.6654f, 0.2647f, 0.6689f, 0.2293f, 0.6768f, 0.1787f, 0.6847f, 0.1154f, 0.6917f, 0.0724f, 0.7074f, 0.0496f, 0.7301f, 0.0395f, 0.7529f, 0.042f, 0.7678f, 0.1002f, 0.7861f, 0.1635f, 
            0.8054f, 0.2268f, 0.8395f, 0.2546f, 0.8526f, 0.2774f, 0.8561f, 0.3103f, 0.8543f, 0.6114f, 0.7109f, 0.7151f, 0.7109f, 0.4064f, 0.7048f, 0.3558f, 0.6768f, 0.2951f)
        private val BACK = floatArrayOf(0.7581f, 0.042f, 0.7922f, 0.0496f, 0.8202f, 0.0648f, 0.843f, 0.0851f, 0.8543f, 0.1154f, 0.8701f, 0.166f, 0.885f, 0.2141f, 0.9147f, 0.2192f, 0.9339f, 0.2318f, 0.9436f, 0.2799f, 
            0.9374f, 0.3432f, 0.9261f, 0.4191f, 0.9173f, 0.495f, 0.9095f, 0.5557f, 0.8587f, 0.6089f, 0.8587f, 0.3103f, 0.8543f, 0.2748f, 0.8395f, 0.2521f, 0.8089f, 0.2268f, 0.7905f, 0.161f)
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
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
    private val path = Path()

    override fun onDraw(c: Canvas) {
        val b = bmp ?: return
        val k = minOf(width / b.width.toFloat(), height / b.height.toFloat())
        val w = b.width * k; val h = b.height * k
        dst.set((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
        c.drawBitmap(b, null, dst, pic)
        fill.shader = LinearGradient(0f, dst.top, 0f, dst.top + h * .72f, Ambient.alpha(ACCENT, 0x2E), Ambient.alpha(ACCENT, 0x6B), Shader.TileMode.CLAMP)
        for (s in shapes) {
            path.reset()
            for (i in s.indices step 2) {
                val x = dst.left + (if (right && !rear) 1f - s[i] else s[i]) * w; val y = dst.top + s[i + 1] * h
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            c.drawPath(path, fill)
            // Lysende kant: bred og svak innerst, smal og klar øverst
            for ((wd, col) in listOf(9f to Ambient.alpha(ACCENT, 0x38), 5.5f to Ambient.alpha(ACCENT, 0x60), 2.6f to ACCENT, 1f to 0xFFFFD9A0.toInt())) {
                line.strokeWidth = wd * resources.displayMetrics.density * .8f; line.color = col
                c.drawPath(path, line)
            }
        }
    }
}

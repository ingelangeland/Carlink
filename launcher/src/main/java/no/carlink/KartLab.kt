package no.carlink

import android.app.Activity
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * BARE LABORATORIET (grenen bil-kartvindu-lab, flettes aldri inn): kan ekte Google Maps vises i et avrundet felt i CarLink på Android 9?
 *
 * [KartLabActivity] viser feltet, [MapHelper] (eget program med root, bruker «shell») eier den virtuelle skjermen Maps tegner på.
 * All trafikk går gjennom [KartProvider], og det er alltid hjelperen som spør: da trenger CarLink ingen egne rettigheter, og
 * hjelperen merker med en gang at CarLink er borte.
 */
object KartLab {
    const val AUTHORITY = "no.carlink.launcher.kartlab"
    private val lock = Object()
    private val queue = ArrayList<Bundle>()
    private var helperPid = -1
    @Volatile var listener: ((String, String) -> Unit)? = null
    @Volatile var owner: KartLabActivity? = null
    private var proc: Process? = null

    fun send(cmd: String, fill: Bundle.() -> Unit = {}) {
        val b = Bundle().apply { putString("cmd", cmd); fill() }
        synchronized(lock) { queue.add(b); lock.notifyAll() }
    }

    /** En ny hjelper overtar. En gammel som fortsatt spør, får beskjed om å lukke seg. */
    fun hello(pid: Int) = synchronized(lock) { helperPid = pid; lock.notifyAll() }
    fun isCurrent(pid: Int) = synchronized(lock) { pid == helperPid }

    /** Hjelperen henter det som venter, eller venter til noe kommer. */
    fun take(pid: Int, waitMs: Long): ArrayList<Bundle> = synchronized(lock) {
        val end = SystemClock.uptimeMillis() + waitMs
        while (pid == helperPid && queue.isEmpty()) {
            val left = end - SystemClock.uptimeMillis()
            if (left <= 0) break
            lock.wait(left)
        }
        if (pid != helperPid) arrayListOf(Bundle().apply { putString("cmd", "close") })
        else ArrayList(queue).also { queue.clear() }
    }

    /** Hjelperen startes med root, som LightKeeper. Uten su (emulatoren) må testen starte den selv med adb. */
    fun startHelper(ctx: Context) {
        synchronized(lock) { queue.clear(); helperPid = -1; lock.notifyAll() }
        val apk = ctx.applicationInfo.sourceDir
        Thread({
            runCatching {
                val p = ProcessBuilder("su", "-c", "sh").redirectErrorStream(true).start()
                proc = p
                p.outputStream.write("CLASSPATH=$apk exec app_process /system/bin no.carlink.MapHelper\n".toByteArray())
                p.outputStream.flush()
                p.inputStream.bufferedReader().useLines { l -> l.forEach { AppLog.i("mapwindow", "helper: $it") } }
                AppLog.i("mapwindow", "helper ended (code ${p.waitFor()})")
                if (proc === p) { proc = null; listener?.invoke("ended", "") }
            }.onFailure { AppLog.w("mapwindow", "helper could not start with root: $it") }
        }, "carlink-map-helper").apply { isDaemon = true; start() }
    }
}

/** Eneste vei inn for hjelperen. Bare root og «shell» slipper til. */
class KartProvider : ContentProvider() {
    override fun onCreate() = true
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val uid = Binder.getCallingUid()
        if (uid != 0 && uid != 2000) throw SecurityException("not allowed")
        val pid = Binder.getCallingPid()
        return when (method) {
            "hello" -> { KartLab.hello(pid); null }
            "next" -> Bundle().apply { putParcelableArrayList("cmds", KartLab.take(pid, arg?.toLongOrNull() ?: 1000L)) }
            "event" -> if (!KartLab.isCurrent(pid)) { AppLog.i("mapwindow", "old helper: $arg"); null } else {
                val what = arg.orEmpty(); val text = extras?.getString("text").orEmpty()
                AppLog.i("mapwindow", "$what $text".trim())
                KartLab.listener?.invoke(what, text); null
            }
            else -> null
        }
    }
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}

class KartLabActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var field: FrameLayout
    private lateinit var surface: SurfaceView
    private lateinit var card: LinearLayout
    private lateinit var status: TextView
    private lateinit var floating: LinearLayout
    private var fieldWidth = 1240
    private var closing = false
    private var openedAt = 0L
    private var pictureSeen = false
    private var downs = 0
    private var moves = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        openedAt = SystemClock.elapsedRealtime()
        AppLog.i("mapwindow", "trial opened · display feature: ${packageManager.hasSystemFeature("android.software.activities_on_secondary_displays")} · dpi ${resources.configuration.densityDpi} · ${Perf.memSummary()}")
        @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        @Suppress("DEPRECATION") window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        setContentView(build())
        KartLab.owner = this
        KartLab.listener = { what, text -> main.post { helperSaid(what, text) } }
        // Uten denne egenskapen legger Android 9 Maps på hovedskjermen i stedet, over CarLink. Da prøves det ikke.
        if (packageManager.hasSystemFeature("android.software.activities_on_secondary_displays")) KartLab.startHelper(this)
        else { AppLog.w("mapwindow", "this screen does not support apps on a second display – way 2 is not possible here"); status.text = "Not supported on this screen" }
    }

    private fun build(): View {
        surface = SurfaceView(this)
        surface.holder.setFormat(PixelFormat.RGBX_8888)
        surface.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(h: SurfaceHolder) {}
            override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, hgt: Int) {
                val at = IntArray(2); surface.getLocationInWindow(at)
                KartLab.send("surface") {
                    putParcelable("surface", h.surface); putInt("w", w); putInt("h", hgt); putInt("dpi", resources.configuration.densityDpi)
                    putBinder("window", surface.windowToken)
                }
                AppLog.i("mapwindow", "field is ${w}x$hgt at ${at[0]},${at[1]}")
                if (!pictureSeen) lookForPicture()
            }
            override fun surfaceDestroyed(h: SurfaceHolder) { AppLog.i("mapwindow", "field hidden"); KartLab.send("nosurface") }
        })
        @Suppress("ClickableViewAccessibility")
        surface.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downs++; moves = 0 }
                MotionEvent.ACTION_MOVE -> moves++
                MotionEvent.ACTION_UP -> AppLog.i("mapwindow", "touch sent: #$downs at ${e.x.toInt()},${e.y.toInt()} ($moves moves, ${e.eventTime - e.downTime} ms)")
            }
            val copy = MotionEvent.obtain(e)
            KartLab.send("touch") { putParcelable("event", copy) }
            true
        }
        surface.setOnGenericMotionListener { _, e -> val copy = MotionEvent.obtain(e); KartLab.send("touch") { putParcelable("event", copy) }; true }

        field = FrameLayout(this).apply {
            addView(surface, FrameLayout.LayoutParams(-1, -1))
            addView(Corners(context), FrameLayout.LayoutParams(-1, -1))
        }
        status = TextView(this).apply { textSize = 20f; setTextColor(0xFFB8BEC8.toInt()); text = "Starting…" }
        card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(24, 24, 24, 24)
            background = rounded(RADIUS, 0xFF1B1E24.toInt())
            addView(TextView(context).apply { text = "Music card (placeholder)"; textSize = 28f; setTextColor(Color.WHITE) })
            addView(status, LinearLayout.LayoutParams(-2, -2).apply { topMargin = 12; bottomMargin = 24 })
            addView(buttons())
        }
        floating = buttons().apply { visibility = View.GONE }
        return FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(field); addView(card)
            addView(floating, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = GAP + 16 })
            place()
        }
    }

    private fun buttons() = LinearLayout(this).apply {
        fun b(label: String, act: () -> Unit) = addView(TextView(context).apply {
            text = label; textSize = 22f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(26, 0, 26, 0)
            background = rounded(36f, 0xFF343A46.toInt())
            isClickable = true; setOnClickListener { act() }
        }, LinearLayout.LayoutParams(-2, 84).apply { marginEnd = 12 })
        b("Width") { fieldWidth = when (fieldWidth) { 1240 -> 936; 936 -> 1888; else -> 1240 }; AppLog.i("mapwindow", "resize asked: $fieldWidth"); place() }
        b("Full Maps") { fullMaps() }
        b("Restart") { KartLab.send("launch") }
        b("Close") { close("Close button") }
    }

    private fun rounded(r: Float, colour: Int) = GradientDrawable().apply { cornerRadius = r; setColor(colour) }

    private fun place() {
        field.layoutParams = FrameLayout.LayoutParams(fieldWidth, HEIGHT).apply { leftMargin = GAP; topMargin = GAP }
        val left = GAP + fieldWidth + GAP
        card.layoutParams = FrameLayout.LayoutParams((1920 - GAP - left).coerceAtLeast(0), HEIGHT).apply { leftMargin = left; topMargin = GAP }
        card.visibility = if (fieldWidth == 1888) View.GONE else View.VISIBLE
        floating.visibility = if (fieldWidth == 1888) View.VISIBLE else View.GONE
        main.postDelayed({ whereButtons() }, 600)
    }

    /** Midten av knappene i loggen, så bil-økten kan trykke med «input tap» uten å gjette. */
    private fun whereButtons() {
        val row = if (fieldWidth == 1888) floating else card.getChildAt(2) as LinearLayout
        val at = IntArray(2)
        AppLog.i("mapwindow", "buttons: " + (0 until row.childCount).joinToString(" · ") { i ->
            val v = row.getChildAt(i) as TextView; v.getLocationOnScreen(at); "${v.text}=${at[0] + v.width / 2},${at[1] + v.height / 2}"
        })
    }

    private fun fullMaps() {
        AppLog.i("mapwindow", "opening normal full-screen Maps")
        KartLab.send("full")
    }

    /** Maps, eller (bare i emulatoren) appen testen ber om. */
    private fun target() = intent.getStringExtra("app") ?: Launch.MAPS

    private fun helperSaid(what: String, text: String) {
        if (isDestroyed) return
        status.text = "$what $text".trim().take(60)
        when (what) {
            "display-created" -> {
                val c = packageManager.getLaunchIntentForPackage(target())?.component
                if (c == null) { AppLog.w("mapwindow", "${target()} is not installed"); status.text = "Maps is not installed" }
                else KartLab.send("launch") { putString("component", c.flattenToShortString()) }
            }
            "resized" -> { main.postDelayed(refreshFocus, 700); main.postDelayed(refreshFocus, 2500) }
            "field-shows" -> main.postDelayed(refreshFocus, 300)
            "closed" -> goHome()
            "left" -> close("Maps left the field, as with Back")
            "ended" -> if (!closing) status.text = "Helper stopped – press Close"
        }
    }

    /**
     * Android 9 regner bare ut fokus på nytt når et vindu på hovedskjermen endrer seg (WindowManagerService.relayoutWindow).
     * En app som tegner vinduet sitt på nytt i feltet, blir ellers stående uten fokus, og første tastetrykk gir «isn't responding».
     * Å slå «kan ikke få fokus» på og av i CarLinks eget vindu utløser regningen. Vinduet får ikke fokus selv.
     */
    private val refreshFocus = Runnable {
        if (closing || stopped) return@Runnable
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        main.postDelayed({ window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) }, 100)
    }

    private fun lookForPicture() {
        val bmp = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888)
        val started = SystemClock.elapsedRealtime()
        val look = object : Runnable {
            override fun run() {
                if (closing || pictureSeen || isDestroyed || SystemClock.elapsedRealtime() - started > 60_000) return
                val again = this
                if (!surface.holder.surface.isValid) { main.postDelayed(again, 250); return }
                runCatching {
                    PixelCopy.request(surface, bmp, { r ->
                        val px = IntArray(64 * 36); if (r == PixelCopy.SUCCESS) bmp.getPixels(px, 0, 64, 0, 0, 64, 36)
                        val colours = px.toSet().size
                        if (r == PixelCopy.SUCCESS && colours > 8) {
                            pictureSeen = true
                            AppLog.i("mapwindow", "first picture ${SystemClock.elapsedRealtime() - openedAt} ms after the trial was opened ($colours colours)")
                        } else main.postDelayed(again, 250)
                    }, main)
                }.onFailure { main.postDelayed(again, 250) }
            }
        }
        main.postDelayed(look, 250)
    }

    @Deprecated("Deprecated in Java") override fun onBackPressed() = close("Back")

    private fun close(why: String) {
        if (closing) return
        closing = true; showHome = !stopped
        AppLog.i("mapwindow", "closing ($why)")
        KartLab.send("close")
        main.postDelayed({ goHome() }, 2500)      // svarer ikke hjelperen, skal du ut likevel
    }

    private var home = false
    private var showHome = false      // avgjøres når du lukker: når Maps flyttes tilbake, er prøven et øyeblikk skjult
    private fun goHome() {
        if (home) return
        home = true; closing = true
        AppLog.i("mapwindow", "trial closed after ${(SystemClock.elapsedRealtime() - openedAt) / 1000} s · ${Perf.memSummary()}")
        if (showHome) startActivity(Intent(this, ReceiverActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NO_ANIMATION).putExtra("show", "home"))
        finish()
    }

    private var stopped = false
    private val tooLong = Runnable { close("not shown for two minutes") }
    override fun onStart() { super.onStart(); stopped = false; main.removeCallbacks(tooLong); AppLog.i("mapwindow", "trial visible") }
    override fun onStop() { stopped = true; AppLog.i("mapwindow", "trial hidden"); if (!closing) main.postDelayed(tooLong, 120_000); super.onStop() }
    override fun onResume() { super.onResume(); AppLog.i("mapwindow", "focus: CarLink"); if (!closing) KartLab.send("focus") }
    override fun onPause() { AppLog.i("mapwindow", "focus: away from CarLink"); if (!closing) KartLab.send("nofocus"); super.onPause() }
    override fun onDestroy() { main.removeCallbacksAndMessages(null)
        if (KartLab.owner === this) { if (!closing) KartLab.send("close"); KartLab.listener = null; KartLab.owner = null }
        AppLog.i("mapwindow", "trial ended"); super.onDestroy()
    }

    /** Svarte hjørner over kartet (bakgrunnen er svart): billigere enn å klippe selve bildet for hver tegning. */
    private class Corners(ctx: Context) : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        private val path = Path()
        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
            path.reset(); path.fillType = Path.FillType.INVERSE_WINDING
            path.addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), RADIUS, RADIUS, Path.Direction.CW)
        }
        override fun onDraw(c: Canvas) = c.drawPath(path, paint)
    }

    private companion object { const val GAP = 16; const val HEIGHT = 688; const val RADIUS = 32f }
}

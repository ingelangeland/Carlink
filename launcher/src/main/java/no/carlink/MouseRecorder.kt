package no.carlink

import android.content.Context
import android.os.Handler
import android.os.SystemClock

/**
 * Museopptaket (Settings → Joystick → «Record mouse»): hver bevegelse, hvert trykk og hver tast i [seconds] sekunder, sendt til
 * telefonen (og lagret på skjermen). Flyttet ut av JoyMouseService i 3.1.3 (oppdeling R2b) – uendret.
 */
class MouseRecorder(private val ctx: Context, private val main: Handler) {
    @Volatile private var until = 0L
    private var start = 0L
    private val buf = StringBuilder(256 * 1024)

    fun start(seconds: Int, header: String) {
        buf.setLength(0)
        start = SystemClock.uptimeMillis(); until = start + seconds * 1000L
        buf.append(header).append('\n')
        buf.append("time ms · event\n")
        main.postDelayed({ finish() }, seconds * 1000L + 200)
    }

    fun on() = SystemClock.uptimeMillis() < until

    fun log(line: String) {
        if (!on() || buf.length > 3_000_000) return
        synchronized(buf) { buf.append(SystemClock.uptimeMillis() - start).append(' ').append(line).append('\n') }
    }

    private fun finish() {
        until = 0
        val text = synchronized(buf) { buf.toString() }
        val name = "CarLink-mouse-log-" + java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(java.util.Date()) + ".txt"
        val sent = Hub.send(org.json.JSONObject().put("t", "joylog").put("name", name).put("text", text))
        runCatching { java.io.File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, name).writeText(text) }
        android.widget.Toast.makeText(ctx,
            if (sent) "Mouse log sent to the phone – tap the notification there to share it" else "Phone not connected – log saved on the screen",
            android.widget.Toast.LENGTH_LONG).show()
    }
}

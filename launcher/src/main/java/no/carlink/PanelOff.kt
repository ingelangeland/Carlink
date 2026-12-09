package no.carlink

import android.content.Context
import java.util.concurrent.Executors

/** Slår skjermpanelet helt av og på igjen med root (se [PanelPower]). Brukes av «Screen off». */
object PanelOff {
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "carlink-panel").apply { isDaemon = true } }
    @Volatile private var proc: Process? = null
    @Volatile private var isOn = true

    fun wanted(ctx: Context) = ctx.prefs().getBoolean("panelOff", true)

    /** Panelet av. [wake] kalles hvis bilen selv vil ha lys på skjermen (f.eks. ryggekamera). */
    fun off(ctx: Context, wake: () -> Unit) {
        if (proc != null || !wanted(ctx)) return
        val p = runCatching { ProcessBuilder("su", "-c", "sh").redirectErrorStream(true).start() }.getOrNull() ?: return
        proc = p; isOn = false
        val apk = ctx.applicationInfo.sourceDir
        Thread({
            runCatching {
                p.outputStream.write("CLASSPATH=$apk exec app_process /system/bin no.carlink.PanelPower\n".toByteArray())
                p.outputStream.flush()
                p.inputStream.bufferedReader().forEachLine { l ->
                    when {
                        l.startsWith("PANEL-ERROR") || l.contains("-FAILED") -> AppLog.w("screen", "panel: $l")
                        l.startsWith("PANEL-OFF") -> AppLog.i("screen", "backlight off")
                        l.startsWith("PANEL-ON") -> { isOn = true; AppLog.i("screen", "backlight on") }
                        l.startsWith("METHOD") -> AppLog.i("screen", "turned off with ${l.removePrefix("METHOD ")}")
                        l.startsWith("WAKE") -> { AppLog.i("screen", "waking: ${l.removePrefix("WAKE ")}"); wake() }
                    }
                }
            }
            if (proc === p) proc = null
            runCatching { p.destroy() }
        }, "carlink-panel-out").apply { isDaemon = true; start() }
    }

    /** Panelet på igjen. Svarer ikke programmet innen 4 s, startes et nytt som bare slår på. */
    fun on(ctx: Context) {
        val p = proc ?: return
        proc = null
        val apk = ctx.applicationInfo.sourceDir
        worker.execute {
            runCatching { p.outputStream.write("ON\n".toByteArray()); p.outputStream.close() }
            val until = android.os.SystemClock.elapsedRealtime() + 4000
            while (!isOn && android.os.SystemClock.elapsedRealtime() < until) Thread.sleep(50)
            if (!isOn) {
                AppLog.w("screen", "panel did not answer – turning it on again")
                Root.run("CLASSPATH=$apk app_process /system/bin no.carlink.PanelPower on")
                isOn = true
            }
        }
    }
}

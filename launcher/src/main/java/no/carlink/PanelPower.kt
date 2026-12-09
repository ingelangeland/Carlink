package no.carlink

import android.os.IBinder
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Kjøres som eget program med root (app_process), startet av [PanelOff] når du trykker «Screen off»: slår selve
 * skjermpanelet (og baklyset) av, mens Android, musikken og joysticken går videre som før.
 *
 * Slår ALLTID panelet på igjen når CarLink ber om det, og også hvis CarLink stopper (forbindelsen lukkes).
 * Sier fra («WAKE») når bilen selv vil ha lys på skjermen: baklyset slås på, eller ryggekameraet starter.
 * Startet med «on»: slår bare panelet på (reserve).
 */
object PanelPower {
    private const val TAG = "CarLinkPanel"

    @JvmStatic
    fun main(args: Array<String>) {
        if (args.firstOrNull() == "on") { report(set(true), "PANEL-ON"); System.exit(0) }
        val ok = set(false)
        report(ok, "PANEL-OFF")
        if (!ok) { set(true); System.exit(1) }
        Thread({ watchCar() }, "panel-log").apply { isDaemon = true; start() }
        val asked = runCatching { System.`in`.bufferedReader().readLine() }.getOrNull() == "ON"
        // Forbindelsen brutt uten beskjed (CarLink stoppet): på igjen, med mindre Android selv har skjermen av (bilen av)
        if (asked || interactive()) report(set(true), "PANEL-ON")
        System.exit(0)
    }

    private fun report(ok: Boolean, what: String) { println(if (ok) what else "$what-FAILED"); Log.i(TAG, "$what ${if (ok) "ok" else "failed"}") }

    private fun set(on: Boolean): Boolean = runCatching {
        val sc = Class.forName("android.view.SurfaceControl")
        val token = if (android.os.Build.VERSION.SDK_INT >= 29) sc.getMethod("getInternalDisplayToken").invoke(null)
            else sc.getMethod("getBuiltInDisplay", Int::class.javaPrimitiveType).invoke(null, 0)
        requireNotNull(token) { "no display" }
        sc.getMethod("setDisplayPowerMode", IBinder::class.java, Int::class.javaPrimitiveType).invoke(null, token, if (on) 2 else 0)
        true
    }.getOrElse { Log.e(TAG, "could not set the panel", it); println("PANEL-ERROR ${it.cause ?: it}"); false }

    private fun interactive(): Boolean = runCatching {
        val b = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "power") as IBinder
        val pm = Class.forName("android.os.IPowerManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, b)
        pm.javaClass.getMethod("isInteractive").invoke(pm) as Boolean
    }.getOrDefault(true)

    /** Bilens egne meldinger mens panelet er av: baklys på, eller rygging/kamera rundt bilen. */
    private fun watchCar() = runCatching {
        val now = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val p = ProcessBuilder("logcat", "-v", "brief", "-T", now, "-s", "SpdService-BKLight:I", "DVR:I").start()
        p.inputStream.bufferedReader().forEachLine { l ->
            val why = when {
                l.contains("req:isOn = true") -> "the car turned its backlight on"
                l.contains("onHandleReverseAndAvm") && !l.trimEnd().endsWith("arg1=0") -> "reversing"
                else -> null
            }
            if (why != null) { set(true); println("WAKE $why") }
        }
    }
}

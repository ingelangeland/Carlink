package no.carlink

import android.os.IBinder
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Kjøres som eget program med root (app_process), startet av [PanelOff] når du trykker «Screen off»: slår baklyset
 * helt av, mens Android, musikken og joysticken går videre som før.
 *
 *  1) Bilskjermens egen baklysfunksjon (spd.Hal SetBackLightBrightness 0/1 – den samme som knappen i bilens
 *     nedtrekksmeny ender i). Kommer på igjen med en gang.
 *  2) Reserve hvis den ikke svarer: Android slår av hele panelet. Da tar det ca. 2 s å komme på igjen.
 *
 * Slår ALLTID på igjen når CarLink ber om det, og også hvis CarLink stopper (forbindelsen lukkes).
 * Sier fra («WAKE») når bilen selv vil ha lys på skjermen: baklyset slås på, eller bilen settes i revers.
 * Startet med «on»: slår bare på, begge veier (reserve).
 */
object PanelPower {
    private const val TAG = "CarLinkPanel"
    @Volatile private var viaCar = false
    @Volatile private var watcher: Process? = null
    @Volatile private var watchThread: Thread? = null

    @JvmStatic
    fun main(args: Array<String>) {
        if (args.firstOrNull() == "on") { carLight(true); report(panel(true), "PANEL-ON"); System.exit(0) }
        viaCar = carLight(false)
        val ok = viaCar || panel(false)
        report(ok, "PANEL-OFF")
        if (!ok) { carLight(true); panel(true); System.exit(1) }
        println("METHOD ${if (viaCar) "the car's own backlight switch" else "display power (slow to come back)"}")
        watchThread = Thread({ watchCar() }, "panel-log").apply { isDaemon = true; start() }
        val asked = runCatching { System.`in`.bufferedReader().readLine() }.getOrNull() == "ON"
        // Forbindelsen brutt uten beskjed (CarLink stoppet): på igjen, med mindre Android selv har skjermen av (bilen av)
        if (asked || interactive()) report(lightOn(), "PANEL-ON")
        stopWatch()
        System.exit(0)
    }

    /**
     * Stopp loggleseren før programmet avslutter. Før krasjet den (SIGSEGV i «panel-log», 5 ganger 10.–20. desember) fordi
     * Android rev ned programmet mens tråden ennå leste – ufarlig, lyset var alt på, men unødvendig. Venter høyst 0,3 s.
     */
    private fun stopWatch() {
        runCatching { watcher?.destroy() }
        runCatching { watchThread?.join(300) }
    }

    private fun lightOn() = if (viaCar) carLight(true) || carLight(true) else panel(true)

    private fun report(ok: Boolean, what: String) { println(if (ok) what else "$what-FAILED"); Log.i(TAG, "$what ${if (ok) "ok" else "failed"}") }

    /** Bilskjermens egen bryter for baklyset. Høyst 1,5 s ventetid, så den aldri kan henge. */
    private fun carLight(on: Boolean): Boolean {
        var ok = false
        val t = Thread {
            runCatching {
                val b = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "spd.Hal") as? IBinder
                requireNotNull(b) { "spd.Hal not found" }
                val hal = Class.forName("android.spd.ISpdHalService\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, b)
                Class.forName("android.spd.ISpdHalService").getMethod("SetBackLightBrightness", Int::class.javaPrimitiveType).invoke(hal, if (on) 1 else 0)
                ok = true
            }.onFailure { Log.e(TAG, "car backlight", it); println("PANEL-ERROR ${it.cause ?: it}") }
        }.apply { isDaemon = true; start() }
        t.join(1500)
        if (!ok && t.isAlive) println("PANEL-ERROR the car's backlight switch did not answer")
        return ok
    }

    /** Hele panelet via Android (reserve). */
    private fun panel(on: Boolean): Boolean = runCatching {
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

    /** «onHandleReverseAndAvm:100 arg1=1» = revers (bekreftet i bilen 9. desember). De andre numrene er noe annet. */
    private val reverse = Regex("onHandleReverseAndAvm:100 arg1=[1-9]")

    /** Bilens egne meldinger mens lyset er av: baklys på, eller revers. */
    private fun watchCar() = runCatching {
        val now = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val p = ProcessBuilder("logcat", "-v", "brief", "-T", now, "-s", "SpdService-BKLight:I", "DVR:I").start()
        watcher = p
        p.inputStream.bufferedReader().forEachLine { l ->
            val why = when {
                l.contains("req:isOn = true") -> "the car turned its backlight on"
                reverse.containsMatchIn(l) -> "reversing"
                else -> null
            }
            if (why != null) { println("WAKE $why"); lightOn() }
        }
    }
}

package no.carlink

import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.SystemClock
import android.util.Log

/**
 * Kjøres som eget program med root (app_process), startet av JoyMouseService.
 *
 * Registrerer seg som Androids «aktivitetsvakt» og sier nei når bilens eget system
 * (com.spd.xhsntg) prøver å åpne seg rett etter et trykk på pilknappene ved joysticken.
 * Alt annet slipper igjennom: ryggekamera, langt trykk på Hjem (CarLink åpner da med
 * ACTION_MAIN) og alle andre apper. Stopper av seg selv når CarLink lukker forbindelsen.
 */
object StartGuard {
    private const val TAG = "CarLinkGuard"
    private const val DESC = "android.app.IActivityController"
    private const val CAR = "com.spd.xhsntg"

    @Volatile private var arrowAt = 0L
    /** Siste signal fra Hjem-knappen ved joysticken (0x34), fra bilens logg. */
    @Volatile private var homeAt = 0L
    /** Stopp bilens system etter rulleknappene (valget «Car system only by double-clicking Home»). */
    @Volatile private var carBlock = true
    /** Stopp bilens eget «Hjem» rett etter Hjem-knappen (når knappen har fått andre valg i CarLink). */
    @Volatile private var homeBlock = false
    /** Stopp bilskjermens egen telefonapp (svar/legg på på rattet åpner den). Åpner du den selv i CarLink, slipper den igjennom. */
    @Volatile private var phoneBlock = false
    /** Under en samtale: bilens eget system skal ikke ta over skjermen (men ryggekameraet slipper alltid igjennom). */
    @Volatile private var callBlock = false
    /** Bilskjermens egne hjemmeskjermer skal ikke åpne seg. Vakten lever bare mens CarLink gjør det, så de er fortsatt reserven. */
    @Volatile private var otherHome = false
    private val mapsAtStart = MapsAtStart()
    private val reverseSaid = GuardReverse()
    @Volatile private var reversing = false
    @Volatile private var callBlockedAt = -1_000_000L

    /** Bilen går inn i eller ut av revers. Ble bildet stoppet like før meldingen kom, må det åpnes likevel. */
    @Synchronized private fun reverse(on: Boolean) {
        // «Ut av revers» meldes alltid videre: vakten kan ha startet mens bilen alt sto i revers
        if (!reverseSaid.say(on, SystemClock.elapsedRealtime())) return
        reversing = on
        println("REVERSE ${if (on) 1 else 0}")
        if (on && SystemClock.elapsedRealtime() - callBlockedAt < 4000) println("MISSED-REVERSE")
    }

    /** Bilen er av. CarLink får svaret i samme strøm som REVERSE, så en R som kommer etterpå, alltid gjelder. */
    @Synchronized private fun carOff(offAt: Long) {
        if (!reverseSaid.carOff(offAt)) return
        reversing = false
        println("RESTED")
    }

    @JvmStatic
    fun main(args: Array<String>) {
        val controller = object : Binder() {
            init { attachInterface(null, DESC) }
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                if (code == INTERFACE_TRANSACTION) return super.onTransact(code, data, reply, flags)
                runCatching { data.enforceInterface(DESC) }
                val result: Int = when (code) {
                    FIRST_CALL_TRANSACTION -> {      // boolean activityStarting(Intent, String)
                        val intent = if (data.readInt() != 0) Intent.CREATOR.createFromParcel(data) else null
                        val pkg = data.readString()
                        if (allow(intent, pkg)) 1 else 0
                    }
                    FIRST_CALL_TRANSACTION + 1 -> 1  // activityResuming
                    FIRST_CALL_TRANSACTION + 2 -> 1  // appCrashed: vanlig behandling
                    FIRST_CALL_TRANSACTION + 3 -> 0  // appEarlyNotResponding
                    FIRST_CALL_TRANSACTION + 4 -> 0  // appNotResponding: vanlig dialog
                    FIRST_CALL_TRANSACTION + 5 -> -1 // systemNotResponding: vanlig behandling
                    else -> 1
                }
                reply?.writeNoException()
                reply?.writeInt(result)
                return true
            }
        }
        try {
            val am = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)
            val ctl = Class.forName("android.app.IActivityController\$Stub")
                .getMethod("asInterface", IBinder::class.java).invoke(null, controller)
            am.javaClass.getMethod("setActivityController", Class.forName(DESC), Boolean::class.javaPrimitiveType)
                .invoke(am, ctl, false)
            Log.i(TAG, "guard active")
            println("GUARD-OK")
        } catch (e: Throwable) {
            Log.e(TAG, "could not register", e)
            println("GUARD-FAIL $e")
            return
        }
        // To lesere som bare får linjene fra hvert sitt program (--pid), ikke hele systemloggen – den kan ligge sekunder etter
        Thread({ follow("com.spd.carinfo", "XCarBusLexusCar:D") { l -> buttons(l) } }, "guard-buttons").apply { isDaemon = true; start() }
        Thread({ follow("com.spd.dvr", "DVR:I") { l ->
            if (l.startsWith("onHandleReverseAndAvm:100 arg1=")) reverse(!l.trimEnd().endsWith("arg1=0"))
        } }, "guard-reverse").apply { isDaemon = true; start() }
        // Kjør til CarLink lukker forbindelsen. CarLink sender valgene som linjer: «CARBLOCK 1», «HOMEBLOCK 0».
        runCatching {
            System.`in`.bufferedReader().forEachLine { l ->
                when {
                    l.startsWith("REST ") -> l.substring(5).trim().toLongOrNull()?.let { carOff(it) }
                    l.startsWith("DUCK ") -> GuardDuck.line(l)      // musikken når Maps snakker: egen tråd, venter aldri her
                    l.startsWith("CARBLOCK") -> carBlock = l.trim().endsWith("1")
                    l.startsWith("MAPSBLOCK") -> mapsAtStart.pending(l.trim().endsWith("1"), SystemClock.elapsedRealtime())
                    l.startsWith("OTHERHOME") -> otherHome = l.trim().endsWith("1")
                    l.startsWith("CALLBLOCK") -> callBlock = l.trim().endsWith("1")
                    l.startsWith("PHONEBLOCK") -> phoneBlock = l.trim().endsWith("1")
                    l.startsWith("HOMEBLOCK") -> homeBlock = l.trim().endsWith("1")
                }
            }
        }
        // Det eneste vakten har endret, er lyden i YouTube Music. Stoppene (Hjem, telefon, bilens system) gjelder bare mens vakten lever: Android merker
        // selv at den er borte. Den meldes ikke av her, for da kunne den ha tatt med seg vakten til en CarLink som alt er startet på nytt.
        HelperExit.end({ GuardDuck.close() }, { Log.i(TAG, it) }, { android.os.Process.killProcess(android.os.Process.myPid()) }, { System.exit(0) })
    }

    private fun allow(intent: Intent?, pkg: String?): Boolean {
        if (intent != null && mapsAtStart.stops(pkg, intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER), intent.`package` != null,
                intent.hasCategory(Launch.BY_USER), SystemClock.elapsedRealtime())) {
            Log.i(TAG, "blocked the screen's own start of Google Maps")
            println("MAPS-BLOCKED")
            return false
        }
        if (otherHome && (pkg == "com.spd.home" || pkg == "com.android.launcher3") && "Recents" !in (intent?.component?.className ?: "")) {
            Log.i(TAG, "blocked the screen's own home screen")
            println("OTHER-HOME ${intent?.component?.flattenToShortString() ?: pkg}")
            return false
        }
        // Bilens eget «Hjem» rett etter Hjem-knappen: CarLink utfører det valgte i stedet (Back, en app …).
        // Bare når knappen er trykket (siste 1,2 s) – alle andre veier hjem slipper igjennom.
        if (homeBlock && intent != null && intent.hasCategory(Intent.CATEGORY_HOME)) {
            val deadline = SystemClock.elapsedRealtime() + 400
            while (SystemClock.elapsedRealtime() - homeAt > 1200 && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(10)
            if (SystemClock.elapsedRealtime() - homeAt <= 1200) {
                Log.i(TAG, "blocked the car's own Home after the Home button")
                println("HOME-BLOCKED")
                return false
            }
            return true
        }
        if (phoneBlock && pkg == JoyMouseService.PHONE_APP && intent?.hasCategory(Launch.BY_USER) != true) {
            Log.i(TAG, "blocked the screen's own phone app")
            println("PHONE-BLOCKED ${intent?.component?.shortClassName ?: ""}")
            return false
        }
        // En samtale åpner bilens system på samme måte som parkeringssensorene («ntg.radar.START», loggen 10. desember).
        // Revers åpner det likt, men bilen melder fra om revers rett før: vent litt på den meldingen, og stopp aldri revers.
        if (callBlock && pkg == CAR && intent?.action == null) {
            val deadline = SystemClock.elapsedRealtime() + 250
            while (!reversing && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(10)
            if (reversing) return true
            callBlockedAt = SystemClock.elapsedRealtime()
            Log.i(TAG, "blocked car system during a call")
            println("CALL-BLOCKED")
            return false
        }
        if (!carBlock) return true
        if (pkg != CAR || intent == null) return true
        if (intent.action != null) return true            // CarLinks lange Hjem-trykk, og andre som starter den vanlig
        // Bilens programvare starter med en tom handling. Vent litt på loggen hvis trykket ikke er sett ennå.
        val deadline = SystemClock.elapsedRealtime() + 400
        while (!reversing && SystemClock.elapsedRealtime() - arrowAt > 1500 && SystemClock.elapsedRealtime() < deadline) {
            SystemClock.sleep(10)
        }
        if (reversing) return true                       // ryggekameraet slipper alltid igjennom
        val since = SystemClock.elapsedRealtime() - arrowAt
        val block = since <= 1500
        if (block) Log.i(TAG, "blocked car system after arrow button")
        // 3.3.3: sluppet igjennom – fortell CarLink hvor lenge siden siste pilknapp (forklarer et hopp; samme avgjørelse som før)
        else println("CAR-LET-THROUGH last arrow ${if (arrowAt == 0L) "never" else "${since / 100 / 10.0} s"} ago")
        return !block
    }

    private fun buttons(l: String) {
        val i = l.indexOf("rxData:22 2 3"); if (i < 0) return
        val code = l.substring(i + 7).split(' ', ',').getOrNull(2)?.toIntOrNull(16)
        if (code == 0x32 || code == 0x33) arrowAt = SystemClock.elapsedRealtime()
        if (code == 0x34) homeAt = SystemClock.elapsedRealtime()
    }

    private fun cmdline(pid: String) = runCatching { java.io.File("/proc/$pid/cmdline").readText().substringBefore('\u0000').trim() }.getOrNull()
    private fun pidOf(name: String): String? =
        java.io.File("/proc").list().orEmpty().firstOrNull { it[0].isDigit() && cmdline(it) == name }

    /** Les én type linjer fra ett av bilskjermens programmer. Starter på nytt hvis programmet gjør det. */
    @android.annotation.SuppressLint("NewApi")   // Process.isAlive (Android 8+): StartGuard kjører bare på bilskjermen (Android 9)
    private fun follow(program: String, tag: String, line: (String) -> Unit) {
        while (true) {
            runCatching {
                val pid = pidOf(program)
                val p = ProcessBuilder(listOfNotNull("logcat", "-b", "main", "-v", "raw", "-T", "1", pid?.let { "--pid=$it" }, "-s", tag)).start()
                val watch = Thread({
                    while (p.isAlive) {
                        SystemClock.sleep(10_000)
                        if (if (pid != null) cmdline(pid) != program else pidOf(program) != null) { p.destroy(); break }
                    }
                }, "guard-watch").apply { isDaemon = true; start() }
                p.inputStream.bufferedReader().useLines { lines -> for (l in lines) line(l) }
                p.destroy(); watch.interrupt()
            }
            SystemClock.sleep(2000)
        }
    }
}

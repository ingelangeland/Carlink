package no.carlink

import java.io.File

/**
 * Kjøres som eget program med root (app_process), startet av [LightHold] hele tiden bilen er på.
 *
 * Bilskjermen setter skjermlyset (særlig når billysene slås av og på) rett i maskinvaren (til ca. 145 av 255) når den selv vil. Dette
 * programmet ser etter 33 ganger i sekundet og setter CarLinks nivå tilbake med en gang, så hoppet ikke
 * rekker å synes. Er lyset helt av (0), røres det ikke: da har bilen slått skjermen av.
 *
 * Får linjer på standard inn: «SET 12» = hold dette nivået, «OFF» = slipp. Stopper av seg selv når
 * CarLink lukker forbindelsen. Skriver «HOP <antall> <nivå> <avlest etterpå>» når bilskjermen har endret lyset.
 */
object LightKeeper {
    private val file = File("/sys/class/leds/lcd-backlight/brightness")
    private val lock = Any()
    private var want = -1
    /** Det maskinvaren svarer etter at [want] er skrevet. Bare en liten avrunding godtas – ellers har bilen skrevet imens. */
    private var settled = -1
    private var after = -1

    private fun read() = runCatching { file.readText().trim().toInt() }.getOrDefault(-1)
    private fun put(v: Int) { runCatching { file.writeText(v.toString()) }; after = read(); settled = if (kotlin.math.abs(after - v) <= 3) after else -1 }

    @JvmStatic
    fun main(args: Array<String>) {
        if (read() < 0) { println("LIGHT-FAIL cannot read the backlight"); return }
        println("LIGHT-OK")
        Thread({
            var hops = 0; var level = 0; var reportAt = 0L
            while (true) {
                synchronized(lock) {
                    if (want > 0) {
                        val c = read()
                        if (c > 0 && c != want && c != settled) { put(want); hops++; level = c }
                    }
                }
                val now = android.os.SystemClock.elapsedRealtime()
                if (hops > 0 && now - reportAt > 5000) { println("HOP $hops $level $after"); hops = 0; reportAt = now }
                Thread.sleep(30)
            }
        }, "light-keeper").apply { isDaemon = true; start() }
        runCatching {
            System.`in`.bufferedReader().forEachLine { l ->
                synchronized(lock) {
                    if (l.startsWith("SET ")) {
                        val v = l.substring(4).trim().toIntOrNull() ?: -1
                        if (v > 0) { want = v; if (read() > 0) put(v) else settled = -1 }
                    } else if (l.startsWith("OFF")) { want = -1; settled = -1 }
                }
            }
        }
        System.exit(0)
    }
}

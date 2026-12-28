package no.carlink

import java.io.File

/**
 * Kjøres som eget program med root (app_process), startet av [LightHold] hele tiden bilen er på.
 *
 * Bilskjermen setter skjermlyset (særlig når billysene slås av og på) rett i maskinvaren (til ca. 145 av 255) når den selv vil. Dette
 * programmet ser etter 10 ganger i sekundet og setter CarLinks nivå tilbake med en gang, så hoppet ikke
 * rekker å synes. Er lyset helt av (0), røres det ikke: da har bilen slått skjermen av.
 *
 * Får linjer på standard inn: «SET 12» = hold dette nivået, «GLIDE 12 2000» = gli mykt dit på 2000 ms, «OFF» = slipp. Stopper av seg selv når
 * CarLink lukker forbindelsen. Skriver «HOP <antall> <nivå> <avlest etterpå>» når bilskjermen har endret lyset.
 */
object LightKeeper {
    private val file = File("/sys/class/leds/lcd-backlight/brightness")
    private val lock = Any()
    private var want = -1
    /**
     * Det maskinvaren svarer når [want] står inne (-1 = ikke kjent ennå). Svaret er ikke alltid det samme tallet:
     * bilskjermen svarte 145 hver gang rett etter at 12 var skrevet (loggen 9. desember). Derfor læres svaret:
     * samme svar rett etter tre skrivinger på rad = det er slik vårt nivå ser ut.
     */
    private var settled = -1
    private var after = -1
    private var same = 0
    private var putAt = 0L

    /** Filen holdes åpen: å åpne den på nytt hver gang var unødig arbeid og fylte systemloggen. */
    private var raf: java.io.RandomAccessFile? = null
    private val buf = ByteArray(16)
    private fun <T> withFile(block: (java.io.RandomAccessFile) -> T): T? = runCatching {
        block(raf ?: java.io.RandomAccessFile(file, "rw").also { raf = it })
    }.getOrElse { runCatching { raf?.close() }; raf = null; null }

    private fun read(): Int = withFile { f -> f.seek(0); val n = f.read(buf); if (n > 0) String(buf, 0, n).trim().toInt() else -1 } ?: -1
    private fun store(v: Int) { withFile { f -> f.seek(0); f.write(v.toString().toByteArray()) } }
    private fun put(v: Int) {
        store(v)
        val before = after
        after = read()
        same = if (after == before) same + 1 else 1
        if (kotlin.math.abs(after - v) <= 3 || same >= 3) settled = after
        putAt = android.os.SystemClock.elapsedRealtime()
    }
    // ---- Myk overgang: lyset glir jevnt for øyet (like stor endring i forhold til lyset hele veien), 60 ganger i sekundet
    private var glideFrom = 0; private var glideTo = -1; private var glideMs = 0L; private var glideStart = 0L

    private fun glide(to: Int, ms: Long) {
        if (want <= 0 || ms <= 0 || read() <= 0) { glideTo = -1; set(to); return }   // vet ikke hvor lyset er: rett på
        glideFrom = want; glideTo = to; glideMs = ms; glideStart = 0L
    }

    /** Ett steg i overgangen. Gir false når den er ferdig. */
    private fun glideStep(now: Long): Boolean {
        if (glideStart == 0L) glideStart = now
        val p = ((now - glideStart).toDouble() / glideMs).coerceIn(0.0, 1.0)
        if (p >= 1.0) { val to = glideTo; glideTo = -1; set(to); return false }
        val s = p * p * (3 - 2 * p)      // rolig start og slutt
        val v = Math.round(Math.exp(Math.log(glideFrom.toDouble()) + (Math.log(glideTo.toDouble()) - Math.log(glideFrom.toDouble())) * s)).toInt().coerceAtLeast(1)
        if (v != want) { want = v; settled = -1; same = 0; after = -1; if (read() > 0) store(v) }
        return true
    }

    private fun set(v: Int) { want = v; settled = -1; same = 0; after = -1; if (read() > 0) put(v) }

    @JvmStatic
    fun main(args: Array<String>) {
        if (read() < 0) { println("LIGHT-FAIL cannot read the backlight"); return }
        println("LIGHT-OK")
        Thread({
            var hops = 0; var level = 0; var reportAt = 0L
            while (true) {
                var gliding = false
                synchronized(lock) {
                    if (glideTo > 0 && want > 0) gliding = glideStep(android.os.SystemClock.elapsedRealtime())
                    else if (want > 0) {
                        val c = read()
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (c > 0 && c != want && c != settled) {
                            // Et hopp er bare når vi visste hvordan vårt nivå ser ut, og det endret seg
                            if (settled >= 0) { hops++; level = c; settled = -1; same = 0; after = -1 }
                            put(want)
                        } else if (c > 0 && now - putAt > 2000) {
                            // For sikkerhets skyld: skriv nivået på nytt annethvert sekund (uten at det synes)
                            store(want); putAt = now
                        }
                    }
                }
                val now = android.os.SystemClock.elapsedRealtime()
                if (hops > 0 && now - reportAt > 5000) { println("HOP $hops $level $after"); hops = 0; reportAt = now }
                Thread.sleep(if (gliding) 16 else 100)
            }
        }, "light-keeper").apply { isDaemon = true; start() }
        runCatching {
            System.`in`.bufferedReader().forEachLine { l ->
                synchronized(lock) {
                    if (l.startsWith("SET ")) {
                        val v = l.substring(4).trim().toIntOrNull() ?: -1
                        if (v > 0) { glideTo = -1; set(v) }
                    } else if (l.startsWith("GLIDE ")) {
                        val f = l.split(' ')
                        val v = f.getOrNull(1)?.toIntOrNull() ?: -1
                        if (v > 0) glide(v, f.getOrNull(2)?.trim()?.toLongOrNull() ?: 0L)
                    } else if (l.startsWith("OFF")) { want = -1; settled = -1; glideTo = -1 }
                }
            }
        }
        // Lyset blir stående der CarLink satte det, som før: et hopp til bilens nivå ville blendet i mørket. Låsen: ingen skriving etter dette.
        HelperExit.end({ synchronized(lock) { want = -1; glideTo = -1 } }, { android.util.Log.i("CarLinkLight", it) },
            { android.os.Process.killProcess(android.os.Process.myPid()) }, { System.exit(0) })
    }
}

package no.carlink

import android.content.Context
import android.os.SystemClock
import java.util.concurrent.Executors

/** Starter og styrer [LightKeeper] – holder skjermlyset der CarLink vil ha det hele tiden bilen er på. */
object LightHold {
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "carlink-light").apply { isDaemon = true } }
    @Volatile private var proc: Process? = null
    @Volatile private var ready = false
    @Volatile private var want = -1
    @Volatile private var startedAt = -1_000_000L

    /** Er vakten i gang (så den gamle måten ikke trengs)? */
    val active get() = ready

    /** Hold dette nivået (1–255). Starter vakten om nødvendig. */
    fun hold(ctx: Context, level: Int) {
        if (level <= 0) { release(); return }
        val same = want == level
        want = level
        if (proc == null) start(ctx.applicationContext) else if (ready && !same) send("SET $level")
    }

    /** Gli mykt til dette nivået. Bare når vakten er i gang ([active]). */
    fun glide(level: Int, ms: Long) { want = level; send("GLIDE $level $ms") }

    /** Slipp lyset (billysene av, skjermen av, bilen av). Vakten lukkes og bruker ingenting. */
    fun release() {
        if (want < 0 && proc == null) return
        want = -1; ready = false
        startedAt = -1_000_000L      // sluppet med vilje: kan startes igjen med en gang
        val p = proc; proc = null
        if (p != null) worker.execute { runCatching { p.outputStream.write("OFF\n".toByteArray()); p.outputStream.close() } }
    }

    private fun send(line: String) {
        val p = proc ?: return
        worker.execute { runCatching { p.outputStream.write("$line\n".toByteArray()); p.outputStream.flush() } }
    }

    private var hopsLogged = -1_000_000L
    private var hopsSum = 0

    private fun start(ctx: Context) {
        val now = SystemClock.elapsedRealtime()
        if (now - startedAt < 10_000) return      // feiler den, prøv ikke oftere enn hvert 10. sekund
        startedAt = now
        val apk = ctx.applicationInfo.sourceDir
        val p = runCatching { ProcessBuilder("su", "-c", "sh").redirectErrorStream(true).start() }.getOrNull() ?: return
        proc = p
        Thread({
            runCatching {
                p.outputStream.write("CLASSPATH=$apk exec app_process /system/bin no.carlink.LightKeeper\n".toByteArray())
                p.outputStream.flush()
                p.inputStream.bufferedReader().useLines { lines ->
                    for (l in lines) when {
                        l.startsWith("LIGHT-OK") -> if (proc === p) {
                            ready = true; AppLog.i("light", "light keeper active (CarLink decides the screen light, whatever the car's lights do)")
                            if (want > 0) send("SET $want")
                        }
                        l.startsWith("LIGHT-FAIL") -> AppLog.w("light", "light keeper failed: $l")
                        l.startsWith("HOP ") -> {
                            val f = l.split(' ')
                            hopsSum += f.getOrNull(1)?.toIntOrNull() ?: 0
                            val t = SystemClock.elapsedRealtime()
                            if (t - hopsLogged > 30_000) {
                                AppLog.i("light", "the car changed the screen light $hopsSum time(s) (last to ${f.getOrNull(2)}) – put back to $want at once (reads ${f.getOrNull(3)} after)")
                                hopsLogged = t; hopsSum = 0
                            }
                        }
                    }
                }
            }
            if (proc === p) { proc = null; ready = false; AppLog.w("light", "light keeper stopped") }
            runCatching { p.destroy() }
        }, "carlink-light-out").apply { isDaemon = true; start() }
    }
}

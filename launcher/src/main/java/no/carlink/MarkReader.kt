package no.carlink

import android.content.Context
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock

/**
 * Henter det skjermen selv skrev rundt et trykk på «Noe er feil» (valget av linjer: [MarkLines]). Én lesing per trykk, på en egen tråd med
 * lav prioritet, 2 s etter at vinduet ble bedt om, så trykket svarer like raskt som før. Leser aldri når bilen er av.
 */
object MarkReader {
    private var last = -1_000_000L

    /** [clock] = klokkeslettet på merket, så blokken i loggen kan knyttes til riktig trykk. */
    fun read(ctx: Context, clock: String) {
        val now = SystemClock.elapsedRealtime()
        if (synchronized(this) { MarkLines.shares(last, now).also { if (!it) last = now } }) {
            AppLog.i(TAG, "$clock shares the reading from ${(now - last) / 1000} s earlier"); return
        }
        val app = ctx.applicationContext
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            SystemClock.sleep(MarkLines.WAIT_MS)
            if (Hub.parked.value || !app.getSystemService(PowerManager::class.java).isInteractive) {
                AppLog.i(TAG, "$clock not read – the car or the screen is off")
            } else {
                val t0 = SystemClock.elapsedRealtime()
                val out = Root.run(MarkLines.script(), 20)
                val t1 = SystemClock.elapsedRealtime()
                val text = runCatching { MarkLines.block(out, t1 - t0) }.logFail("marklog").getOrNull()
                AppLog.i(TAG, "$clock " + (text?.let { it.replaceFirst("\n", " · sorting ${SystemClock.elapsedRealtime() - t1} ms\n") }
                    ?: "could not read the screen's own log"))
            }
            AppLog.saveNow()
        }, "carlink-marklog").apply { isDaemon = true; start() }
    }
    private const val TAG = "marklog"
}

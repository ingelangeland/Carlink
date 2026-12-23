package no.carlink

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Tar vare på systemlinjene som forklarer tilkoblingen, én gang per start (PLAN 2.14, valget av linjer: [SystemLines]).
 * Leser 20 s etter at telefonen er tilkoblet, når musikken og musa er i gang, eller etter 90 s uten tilkobling. Mellom startene
 * venter den bare på et signal: ingen løkke, ingen wake lock, og den leser aldri når bilen er av. Endrer ingenting på skjermen.
 */
object StartLines {
    private const val AFTER_CONNECTED = 20_000L
    private const val GIVE_UP = 90_000L
    private var job: Job? = null

    fun start(ctx: Context) {
        if (job != null) return
        val app = ctx.applicationContext
        job = CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            // En ny start mens den forrige venter: den gamle ventingen avbrytes
            ConnTimeline.starts.collectLatest { n -> if (n > 0) runStart(app) }
        }
    }

    private suspend fun runStart(ctx: Context) {
        while (true) {
            Hub.parked.first { !it }
            val connected = withTimeoutOrNull(GIVE_UP) { Hub.connected.first { it } } != null
            if (connected) delay(AFTER_CONNECTED)
            if (Hub.parked.value) continue              // bilen ble slått av imens: vent til den er på igjen
            if (!ctx.getSystemService(PowerManager::class.java).isInteractive) {
                AppLog.i("syslines", "not read – the screen is off"); return
            }
            read(if (connected) "connected" else "no connection after ${GIVE_UP / 1000} s")
            return
        }
    }

    private fun read(how: String) {
        val t0 = SystemClock.elapsedRealtime()
        val out = Root.run(SystemLines.script(), 20)
        val block = runCatching { SystemLines.block(out, how, SystemClock.elapsedRealtime() - t0) }.logFail("syslines").getOrNull()
        AppLog.i("syslines", block?.text ?: "$how · could not read the screen's own log")
    }
}

package no.carlink

import android.os.Handler
import android.os.SystemClock

/**
 * Leser bilens meldinger (joystick, knapper, rattet, dører) fra systemloggen – bilskjermens eget program (com.spd.carinfo) skriver
 * dem der under taggen «XCarBusLexusCar». Hver linje gis til [Host.onLine] (JoyMouseService.parse).
 * Flyttet ut av JoyMouseService i 3.4.0 (oppdeling R2e), uendret: samme prioritet, samme omstart når loggen henger (5 gamle meldinger
 * på rad, eller stille fra bilen), samme forsinkelsesmåling (3.3.3). Avspillingen på GitHub går også gjennom [feed].
 */
internal class CarBusReader(private val host: Host) {
    interface Host {
        val main: Handler
        /** Én linje fra loggen (på lesetråden). */
        fun onLine(line: String)
        /** Helt stille fra bilen i [quietMs]: sjekk om bilen er av. Gir true hvis bilen er av (da stopper vakten). */
        fun carSilent(quietMs: Long): Boolean
        /** Er bilen av (hvilemodus)? */
        fun parked(): Boolean
    }

    @Volatile var on = false; private set
    /** Når lesingen sist startet (de første 0,8 s regnes ikke: gamle meldinger fra loggen). */
    @Volatile var startedAt = 0L; private set
    /** Når siste linje kom. */
    @Volatile var lastLineAt = 0L
    /** Simuleringen spiller av et opptak: ikke les loggen imens. */
    @Volatile var paused = false

    private var thread: Thread? = null
    @Volatile private var proc: Process? = null
    @Volatile private var usePid = true
    @Volatile private var quickRestart = false
    private var late = 0
    private var lastLateRestart = -1_000_000L
    private var quietLimit = 15_000L

    fun start() {
        if (on) return
        on = true
        usePid = true; quietLimit = 15_000L
        lagSinceStart = SystemClock.elapsedRealtime(); firstLiveLogged = false; lagReset(lagSinceStart)
        thread = Thread({ loop() }, "carlink-joymouse").apply { isDaemon = true; start() }
        host.main.removeCallbacks(watch); host.main.postDelayed(watch, 5000)
    }

    fun stop() {
        on = false
        runCatching { proc?.destroy() }
        proc = null
        host.main.removeCallbacks(watch)
        thread?.interrupt(); thread = null
    }

    /** Én linje gjennom tolkningen – feil i én melding stopper ikke lesingen. Brukes også av avspillingen. */
    fun feed(line: String) {
        try { host.onLine(line) } catch (e: Exception) { AppLog.caught("joystick: car message", e) }
    }

    /** Leser bilens meldinger fra systemloggen. Starter på nytt hvis noe stopper. Høyeste prioritet. */
    private fun loop() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY)
        while (on) {
            if (paused) { runCatching { Thread.sleep(500) }; continue }      // simuleringen spiller av et opptak i stedet
            runCatching {
                val p = ProcessBuilder("su", "-c", "sh").redirectErrorStream(true).start()
                proc = p
                startedAt = SystemClock.elapsedRealtime(); lastLineAt = startedAt; late = 0
                // 1) Ut av Androids «bakgrunn»-gruppe (få og trege prosessorkjerner) og opp i prioritet.
                // 2) --pid: Android sender bare linjene fra bilens eget program hit, i stedet for hele systemloggen. Er loggen
                //    full eller det er mye annet som skjer, ble joysticken opptil 10 s forsinket (loggen 11. desember 13:24).
                val pid = if (usePid) "set -- \$(pidof com.spd.carinfo)\n" else "set --\n"
                p.outputStream.write(("for f in /dev/cpuset/foreground/tasks /dev/stune/foreground/tasks /dev/cpuctl/tasks; do echo \$\$ > \$f; done 2>/dev/null\n" +
                    "renice -n -10 -p \$\$ >/dev/null 2>&1\n" + pid +
                    "exec logcat -b main -v epoch -T 1 \${1:+--pid=\$1} -s XCarBusLexusCar:D\n").toByteArray())
                p.outputStream.flush()
                p.inputStream.bufferedReader().useLines { lines ->
                    for (line in lines) {
                        if (!on || proc !== p) break
                        feed(line)
                    }
                }
            }.onFailure { if (it !is java.io.IOException) AppLog.caught("joystick: car-signal reader", it) }   // stenging ved omstart er ikke en feil
            if (on) runCatching { Thread.sleep(if (quickRestart) 100 else 2000) }
            quickRestart = false
        }
    }

    private fun restart(why: String) {
        AppLog.i("joystick", "$why – starting the reading again")
        quickRestart = true
        val p = proc; proc = null
        Thread { runCatching { p?.destroy() } }.start()
    }

    /**
     * Er signalet gammelt? Da skal det ikke brukes: pekeren ville hoppet rundt og knappene virket lenge etter at du trykket.
     * Kommer flere gamle på rad, hopper lesingen rett til de nyeste.
     */
    fun tooLate(line: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - startedAt < 800) return false
        val s = line.trimStart()
        val at = s.substringBefore(' ').toDoubleOrNull() ?: return false
        val lag = System.currentTimeMillis() - (at * 1000).toLong()
        noteLag(lag, now)
        if (lag !in 700..120_000) { late = 0; return false }
        if (++late >= 5 && now - lastLateRestart > 3000) {
            lastLateRestart = now; late = 0
            // 3.3.2: loggen tømmes ikke lenger. Det tok 3,8 s, hjalp ikke (21. desember 08:32:29 → fortsatt 8,0 s for sent 08:32:46)
            // og slettet loggen som sendes til Claude. Mindre støy i loggen (LogQuiet) gjør jobben i stedet.
            restart("signals from the car were ${"%.1f".format(java.util.Locale.US, lag / 1000.0)} s late")
        }
        return true
    }

    /** Helt stille fra bilen (den sender noe flere ganger i minuttet): start lesingen på nytt, sjeldnere og sjeldnere. */
    private val watch = object : Runnable {
        override fun run() {
            if (!on) return
            val quiet = SystemClock.elapsedRealtime() - lastLineAt
            if (quiet < 10_000 && lastLineAt > startedAt) quietLimit = 15_000L
            if (host.carSilent(quiet)) return
            if (!host.parked() && quiet > quietLimit) {
                quietLimit = (quietLimit * 2).coerceAtMost(120_000L)
                usePid = !usePid          // prøv også på den gamle måten (hele loggen), i tilfelle bilens program heter noe annet
                restart("no signals from the car for ${quiet / 1000} s")
            }
            host.main.postDelayed(this, 5000)
        }
    }

    // ---- Forsinkelsen på bilens meldinger (3.3.3, til bil-økten): de første 3 minuttene etter start hvert 30. sekund, siden hvert
    // 10. minutt hvis noe var tregere enn 0,3 s. Og når den første ferske meldingen kom (da virker musa). Bare på lesetråden.
    private var lagSinceStart = 0L
    private var firstLiveLogged = false
    private var lagN = 0
    private var lagSum = 0L
    private var lagMax = 0L
    private var lagLate = 0
    private var lagWinAt = 0L

    private fun lagReset(now: Long) { lagN = 0; lagSum = 0L; lagMax = 0L; lagLate = 0; lagWinAt = now }

    private fun noteLag(lag: Long, now: Long) {
        if (lag < -2000 || lag > 120_000) return               // klokka ikke stilt ennå, eller en gammel linje
        val l = lag.coerceAtLeast(0)
        TripCounts.lag(l, now, System.currentTimeMillis())
        if (!firstLiveLogged && l < 700) {
            firstLiveLogged = true
            AppLog.i("joystick", "first live car signal ${(now - lagSinceStart) / 100 / 10.0} s after the reading started")
        }
        lagN++; lagSum += l; if (l > lagMax) lagMax = l; if (l >= 700) lagLate++
        val early = now - lagSinceStart < 180_000
        if (now - lagWinAt < (if (early) 30_000 else 600_000)) return
        if (early || lagMax >= 300) AppLog.i("joystick", "car signal delay: avg ${lagSum / lagN} ms, max $lagMax ms, $lagLate of $lagN late" +
            (if (early) " (${(now - lagSinceStart) / 1000} s after start)" else ""))
        lagReset(now)
    }
}

package no.carlink

/**
 * Slutten for hjelpeprogrammene med root ([StartGuard] og [LightKeeper]) når CarLink lukker forbindelsen: sett tilbake, skriv loggen, og ut med en gang.
 *
 * System.exit river ned minnet mens de andre trådene fortsatt går. Traff en av dem en lås som alt var borte, krasjet programmet på vei ut
 * («guard-buttons» 15. desember, «light-keeper» 27. desember 2026 17:28:16: «pthread_mutex_lock called on a destroyed mutex»). Runtime.halt gjør det
 * samme på Android. [kill] er derfor SIGKILL til seg selv: Android lukker filer og forbindelser, og ingen tråd rekker å gjøre mer.
 */
object HelperExit {
    const val UNDO_MS = 500L

    /** [undo] får høyst [UNDO_MS]; en feil eller en henging der stopper aldri avslutningen. [exit] brukes bare hvis [kill] ikke virket. */
    fun end(undo: () -> Unit, log: (String) -> Unit, kill: () -> Unit, exit: () -> Unit) {
        val t0 = System.nanoTime()
        var how = "not finished in time"
        val t = Thread({ how = try { undo(); "done" } catch (e: Throwable) { "failed: $e" } }, "helper-undo").apply { isDaemon = true; start() }
        t.join(UNDO_MS)
        try { log("clean stop – set back what it had changed: $how (${(System.nanoTime() - t0) / 1_000_000} ms)") } catch (_: Throwable) { }
        try { kill() } catch (_: Throwable) { }
        exit()
    }
}

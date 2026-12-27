package no.carlink

/**
 * Noe som startes i en egen tråd og alltid skal stoppe, også når det stoppes før det har rukket å komme i gang (PLAN 2.6). Lukket man
 * app-veksleren i samme øyeblikk som den ble åpnet, fant stopp ingenting å stoppe, og målingen gikk videre i bakgrunnen.
 */
class OneRun {
    class Run internal constructor() { internal var stop: (() -> Unit)? = null; internal var over = false }
    private var now: Run? = null

    /** Null = den går alt. */
    @Synchronized fun begin(): Run? = if (now != null) null else Run().also { now = it }
    /** Den er i gang og kan stoppes med [stop]. Er den stoppet imens, skjer det med en gang; svaret er da false. */
    fun started(r: Run, stop: () -> Unit): Boolean {
        synchronized(this) { if (!r.over) { r.stop = stop; return true } }
        stop(); return false
    }
    /** Den tok slutt av seg selv. En ny som er begynt imens, røres ikke. */
    @Synchronized fun ended(r: Run) { r.over = true; r.stop = null; if (now === r) now = null }
    fun stop() { val s = synchronized(this) { val r = now; now = null; r?.over = true; r?.stop.also { r?.stop = null } }; s?.invoke() }
    @Synchronized fun current(r: Run) = now === r
}

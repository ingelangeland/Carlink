package no.carlink

/**
 * Alt som skjer med Wi-Fi fra skjermen begynner å lete til den er koblet til, i rekkefølge og med gjentakelser (ConnTimeline
 * noterer bare første gang av hvert steg, så avviste forsøk og nye søk syntes ikke). Skrives som én logglinje når forbindelsen er
 * oppe. Ren logikk, testet i WifiTraceTest.
 */
class WifiTrace(private val max: Int = 40) {
    private var t0 = 0L
    private val steps = ArrayList<Pair<Long, String>>()

    @Synchronized fun begin(now: Long) { t0 = now; steps.clear() }

    /** Samme steg to ganger på rad noteres bare én gang. */
    @Synchronized fun add(now: Long, step: String) {
        if (steps.size >= max || steps.lastOrNull()?.second == step) return
        steps += (now - t0) to step
    }

    @Synchronized fun summary() = steps.joinToString(" → ") { (t, s) -> "$s ${sec(t)}" }

    companion object {
        fun sec(ms: Long) = String.format(java.util.Locale.US, "%.1f", ms / 1000.0)

        /**
         * Tiden skjermen brukte etter at telefonens hotspot var klar – den eneste delen skjermen kan gjøre noe med. Telefonen sier hvor
         * lenge siden hotspoten kom ([hotspotAgo]) og bilens Bluetooth ([bluetoothAgo]) i det forbindelsen er oppe; da trengs ingen like
         * klokker. null når telefonen ikke vet det (hotspoten sto på fra før).
         */
        fun afterHotspot(hotspotAgo: Long, bluetoothAgo: Long): String? {
            if (hotspotAgo !in 0..120_000) return null
            val phone = if (bluetoothAgo in hotspotAgo..300_000) " · the phone's hotspot came ${sec(bluetoothAgo - hotspotAgo)} s after the car's Bluetooth" else ""
            return "connected ${sec(hotspotAgo)} s after the hotspot was on$phone"
        }
    }
}

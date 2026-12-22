package no.carlink

/** Rene regler for musikknappene, uten Android, så de kan testes. */
object MediaCommand {
    /** Så lenge etter at musikken stoppet regnes den som i gang: musikkappen melder «pause» mens neste sang lastes. */
    const val RECENT_MS = 10_000L

    /**
     * Skal «neste» starte musikken i stedet for å hoppe over en sang? Bare når den virkelig har stått stille. Før ble raske trykk til
     * «start musikken» i pausen mellom to sanger, og gikk tapt (logg 22. desember 2026 kl. 16:02). [stoppedAt] = null: har ikke spilt.
     */
    fun nextStarts(playing: Boolean, stoppedAt: Long?, now: Long): Boolean = !playing && (stoppedAt == null || now - stoppedAt > RECENT_MS)

    /** Spol til [ms] i sangen. Sendes som vanlig kommando; en eldre telefonapp kjenner den ikke og gjør ingenting. */
    fun seek(ms: Long): String = "seek:" + ms.coerceAtLeast(0)
    fun seekMs(action: String): Long? = if (action.startsWith("seek:")) action.substring(5).toLongOrNull()?.takeIf { it >= 0 } else null
}

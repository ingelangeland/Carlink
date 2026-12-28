package no.carlink

/**
 * Musikken når Maps snakker (PLAN 2.22). Bilskjermen demper musikken selv, men YouTube Music fikk også Androids beskjed om å dempe
 * seg, så musikken ble nesten borte. Bilskjermens Android har et eget filter for den beskjeden: står [PROP] på «true», kommer
 * dempe-beskjeden ikke fram til appene, og bare bilskjermen demper. Prøvd i bilen 28. desember 2026: «1» og app-navn virker ikke.
 *
 * Verdien ligger bare i minnet: borte ved full omstart (CarLink setter den igjen), men ikke når bilen bare slås av og på.
 * Av igjen for hånd, som root: `setprop spd.filter.navi.audio.focus.message ""`.
 */
object DuckFilter {
    const val PROP = "spd.filter.navi.audio.focus.message"
    private const val MARK = "duckfilter "

    /** Skriptet (kjøres med root): setter bare når det trengs, og leser tilbake. Skriver én linje: «duckfilter <før>|<nå>». */
    fun script(): String =
        "b=\"\$(getprop $PROP)\"; [ \"\$b\" = true ] || setprop $PROP true; echo \"$MARK\$b|\$(getprop $PROP)\""

    /** Logglinjen. [out] er alt skriptet skrev, null = ingen root. */
    fun report(out: String?): String {
        val v = out?.lineSequence()?.firstOrNull { it.startsWith(MARK) }?.removePrefix(MARK)?.trim()
            ?: return "duck filter: not set (${if (out == null) "no root" else "no answer"})"
        val before = v.substringBeforeLast('|'); val now = v.substringAfterLast('|')
        return when {
            now != "true" -> "duck filter: could not be set (is «$now»)"
            before == "true" -> "duck filter: on (already set)"
            before.isEmpty() -> "duck filter: on (set now)"
            else -> "duck filter: on (was «$before»)"
        }
    }

    /** Det de andre linjene i samme kjøring svarte. */
    fun others(out: String): String = out.lineSequence().filterNot { it.startsWith(MARK) || PROP in it }.joinToString("\n").trim().replace('\n', ' ')
}

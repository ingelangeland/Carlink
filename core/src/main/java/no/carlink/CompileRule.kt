package no.carlink

/**
 * Når CarLinks kode kan forhåndsoversettes (se CodeCompile på bilskjermen): bilen på og telefonen tilkoblet uten avbrudd i [readyMs],
 * og skjermen stille akkurat nå. Høyst ett forsøk per installert versjon, også når det gikk galt. Testet i CompileRuleTest.
 */
class CompileRule(private val readyMs: Long = 5 * 60_000L, private val quietMs: Long = 60_000L) {
    private var readySince = -1L

    /** Spørres jevnlig. [now] går bare mens skjermen er våken. true = kjør nå. */
    fun ready(now: Long, carOn: Boolean, connected: Boolean, sinceUserMs: Long, busy: Boolean): Boolean {
        if (!carOn || !connected) { readySince = -1; return false }
        if (readySince < 0) readySince = now
        return now - readySince >= readyMs && sinceUserMs >= quietMs && !busy
    }

    companion object {
        /** Mer enn dette: koden er oversatt. Uten oversetting er fila ca. 70 kB. */
        const val COMPILED_KB = 1024L

        /** Én installasjon: versjonen og tidspunktet den ble lagt inn (samme versjon lagt inn på nytt mister oversettingen). */
        fun stamp(versionCode: Long, installedAt: Long) = "$versionCode@$installedAt"

        fun script(pkg: String) = "cmd package compile -m speed-profile -f $pkg"

        /** Enkel, brukbar kode igjen. ALDRI «--reset»: den tvangsstopper CarLink, og dermed musa (sett på Android 9). */
        fun repairScript(pkg: String) = "cmd package compile -m quicken -f $pkg"

        /** Slik Android selv ser på koden nå (leses med [state]). */
        const val STATE_SCRIPT = "dumpsys package dexopt"

        /**
         * Androids status for [pkg], f.eks. «speed-profile», eller null når den ikke finnes i svaret. «run-from-apk» = ingen brukbar
         * oversetting i det hele tatt: det blir resultatet når strømmen går eller oversetteren dør midt i (prøvd på Android 9).
         */
        fun state(out: String?, pkg: String): String? {
            val lines = out?.lines() ?: return null
            val at = lines.indexOfFirst { it.trim() == "[$pkg]" }
            if (at < 0) return null
            return lines.drop(at + 1).takeWhile { !(it.trim().startsWith("[") && it.trim().endsWith("]") && "=" !in it) }
                .firstNotNullOfOrNull { Regex("""\[status=([^\]]+)]""").find(it)?.groupValues?.get(1) }
        }

        fun broken(state: String?) = state == "run-from-apk"

        /** Svaret fra Android: «Success», eller det den skrev i stedet. */
        fun result(out: String?): String = when {
            out == null -> "no answer within the time limit"
            out.lineSequence().any { it.trim() == "Success" } -> "Success"
            else -> "failed: " + out.trim().ifBlank { "no text" }.take(200)
        }
    }
}

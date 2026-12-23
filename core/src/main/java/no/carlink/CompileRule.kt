package no.carlink

/**
 * Når CarLinks kode kan forhåndsoversettes (se CodeCompile på bilskjermen): bilen på og telefonen tilkoblet uten avbrudd i [readyMs],
 * og skjermen stille akkurat nå. Høyst [MAX_TRIES] forsøk per installert versjon, ett per start. Testet i CompileRuleTest.
 */
class CompileRule(private val readyMs: Long = 5 * 60_000L) {
    private var readySince = -1L

    /** Spørres jevnlig. [now] går bare mens skjermen er våken. true = ellers klart; sjekk til slutt at skjermen er stille ([quiet]). */
    fun ready(now: Long, carOn: Boolean, connected: Boolean, sinceJoystickMs: Long, busy: Boolean): Boolean {
        if (!carOn || !connected) { readySince = -1; return false }
        if (readySince < 0) readySince = now
        return now - readySince >= readyMs && quiet(sinceJoystickMs) && !busy
    }

    enum class Next { DONE, CHECK_STATE, COMPILE, GIVE_UP }

    companion object {
        const val MAX_TRIES = 2
        const val QUIET_MS = 60_000L
        /** Mer enn dette: koden er oversatt. Uten oversetting er fila ca. 70 kB, med er den ca. 6 MB. */
        const val COMPILED_KB = 1024L

        /** Én installasjon: versjonen og tidspunktet den ble lagt inn (samme versjon lagt inn på nytt mister oversettingen). */
        fun stamp(versionCode: Long, installedAt: Long) = "$versionCode@$installedAt"

        fun quiet(sinceUseMs: Long) = sinceUseMs >= QUIET_MS

        /** Hjemmeskjermen fremme og helt i ro? [showing] er «home», eller mer når noe er åpnet («home, settings open», «split view map»). */
        fun homeIdle(carLinkInFront: Boolean, showing: String, navigating: Boolean) = carLinkInFront && showing == "home" && !navigating

        /**
         * Hva nå? [tries] = forsøk begynt på denne installasjonen, [confirmed] = et av dem er sett å være helt ferdig.
         * Er fila stor, men forsøket aldri sett ferdig, kan strømmen ha gått mens den ble skrevet: da spørres Android ([state]).
         */
        fun next(sizeKb: Long, tries: Int, confirmed: Boolean): Next = when {
            tries > MAX_TRIES -> Next.GIVE_UP                 // satt når også det siste ble ødelagt
            sizeKb >= COMPILED_KB -> if (confirmed || tries == 0) Next.DONE else Next.CHECK_STATE
            tries >= MAX_TRIES -> Next.GIVE_UP
            else -> Next.COMPILE
        }

        /** Aldri «--reset»: den tvangsstopper CarLink, og dermed musa, og sletter profilen (sett på Android 9). */
        fun script(pkg: String) = "cmd package compile -m speed-profile -f $pkg"

        /**
         * Før forsøk nr. 2: legg lista over hva som skal oversettes (profilen i APK-en) på plass igjen. Dør oversetteren, sletter Android den,
         * og uten den oversettes nesten ingenting (prøvd på Android 9). Biblioteket legger den ellers bare ut én gang per installasjon.
         */
        fun profileScript(pkg: String) =
            "am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE $pkg/androidx.profileinstaller.ProfileInstallReceiver | grep -o 'result=.*'"

        /** Slik Android selv ser på koden nå (leses med [state]). */
        const val STATE_SCRIPT = "dumpsys package dexopt"

        /** Sist noen brukte skjermen, i hvilken som helst app: trykk på skjermen, taster og musa (leses med [sinceUse]). */
        const val USE_SCRIPT = "dumpsys power | grep mLastUserActivityTime="

        /** «  mLastUserActivityTime=1234567 (8901 ms ago)» → 8901. null = står ikke der. */
        fun sinceUse(out: String?): Long? {
            val v = out?.lineSequence()?.firstOrNull { "mLastUserActivityTime=" in it } ?: return null
            return Regex("""\((\d+) ms ago\)""").find(v)?.groupValues?.get(1)?.toLongOrNull() ?: if ("(now)" in v || "(in " in v) 0L else null
        }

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

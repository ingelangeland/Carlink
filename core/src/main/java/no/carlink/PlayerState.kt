package no.carlink

/**
 * Hva YouTube Music holder på med når den er bedt om å spille (PLAN 2.1j). Den svarer ikke på play mens den henter køen, og blir den
 * åpnet midt i det, nullstilte den seg og mistet køen (bilen 22. desember 14:46). Den skriver selv i systemloggen hvor langt den er
 * kommet; det leses bare mens CarLink prøver å få i gang musikken. Finnes ikke linjene (en ny utgave av appen), gjelder bare tidene.
 */
object PlayerState {
    const val YTM = "com.google.android.apps.youtube.music"
    /** Siste linje når systemloggen ble lest helt ferdig. Mangler den, vet vi ikke hva som sto der. */
    const val DONE = "carlink-read-done"
    fun complete(log: String) = log.trimEnd().endsWith(DONE)
    enum class Now { UNKNOWN, WORKING, EMPTY }

    /** Så lenge ventes det på appen før den åpnes. Andre apper enn YouTube Music: som før. */
    fun openAfterMs(pkg: String, now: Now) = when {
        pkg != YTM -> 5_000L
        now == Now.WORKING -> 20_000L
        else -> 12_000L
    }

    /** Den siste linjen som sier noe, gjelder. Rekkefølgen brukes, ikke klokkeslettene: klokka kan bli stilt midt i oppstarten. */
    fun read(log: String): Now {
        for (l in log.lineSequence().toList().asReversed()) when {
            "queue was empty" in l -> return Now.EMPTY
            "onStopped()" in l || "STOPPAGE_DIRECTOR_RESET" in l -> return Now.UNKNOWN
            "restore(START_PLAYING)" in l || "already being restored" in l || "Restoration successful" in l || ".loadOnesieVideo(" in l ||
                ".loadVideo(" in l || ".onPreparing()" in l || ".onBuffering()" in l || ".onPlaying(" in l -> return Now.WORKING
        }
        return Now.UNKNOWN
    }

    /** De siste linjene fra appen i systemloggen (root), til [read]. Kjøres utenfor skjermtråden; høyst 3 s. */
    fun ask(pkg: String): String = runCatching {
        val p = ProcessBuilder("su", "-c", "sh").redirectErrorStream(true).start()
        val kill = Thread { if (!runCatching { p.waitSeconds(3L) }.getOrDefault(true)) p.destroy() }.apply { isDaemon = true; start() }
        p.outputStream.bufferedWriter().use {
            it.write("p=\$(pidof $pkg | cut -d' ' -f1)\n[ -n \"\$p\" ] && logcat -d -b main --pid=\$p -s QueueRestorationCtlr YT.mlplayer | tail -n 40\necho $DONE\nexit\n")
        }
        val out = p.inputStream.bufferedReader().readText()
        kill.join(100)
        out
    }.getOrDefault("")
}

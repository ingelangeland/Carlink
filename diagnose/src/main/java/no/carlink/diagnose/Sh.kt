package no.carlink.diagnose

import java.util.concurrent.TimeUnit

/** Kommandoer med root («su -c sh» med skriptet på standard inn, slik bilskjermen vil ha det). */
object Sh {
    fun run(script: String, timeoutS: Long = 10): String = runCatching {
        val p = ProcessBuilder("su", "-c", "sh").redirectErrorStream(true).start()
        val out = StringBuilder()
        val reader = Thread { runCatching { p.inputStream.bufferedReader().use { out.append(it.readText()) } } }.apply { start() }
        p.outputStream.bufferedWriter().use { it.write(script); it.write("\nexit\n") }
        if (!waitSeconds(p, timeoutS)) { p.destroy(); return@runCatching out.toString() + "\n(timed out)" }
        reader.join(2000)
        // Bilskjermens «su» skriver selv en linje («current_uid 10082») først – den er ikke en del av svaret
        out.toString().lineSequence().filterNot { it.startsWith("current_uid ") }.joinToString("\n")
    }.getOrDefault("(root not available)")

    /** Process.waitFor med tidsgrense, også på Android 7 (der den innebygde mangler – Lint-feil funnet i 3.0-gjennomgangen). */
    private fun waitSeconds(p: Process, seconds: Long): Boolean {
        if (android.os.Build.VERSION.SDK_INT >= 26) return p.waitFor(seconds, TimeUnit.SECONDS)
        val end = System.currentTimeMillis() + seconds * 1000
        while (System.currentTimeMillis() < end) {
            try { p.exitValue(); return true } catch (_: IllegalThreadStateException) { Thread.sleep(50) }
        }
        return false
    }

    /** Starter en root-prosess som skriver linjer fortløpende (f.eks. logcat). Stoppes med destroy(). */
    fun stream(script: String, onLine: (String) -> Unit): Process? = runCatching {
        val p = ProcessBuilder("su", "-c", "sh").redirectErrorStream(true).start()
        p.outputStream.write((script + "\n").toByteArray()); p.outputStream.flush()
        Thread({ runCatching { p.inputStream.bufferedReader().forEachLine(onLine) } }, "diag-stream").apply { isDaemon = true; start() }
        p
    }.getOrNull()
}

/** CarLinks egne filer (leses med root – diagnoseappen endrer dem aldri). */
object CarLinkData {
    const val PKG = "no.carlink.launcher"
    private const val DIR = "/data/data/$PKG"

    /** CarLinks innstillinger som navn → verdi (tekst). */
    fun prefs(): Map<String, String> {
        val xml = Sh.run("cat $DIR/shared_prefs/carlink.xml 2>/dev/null")
        val out = LinkedHashMap<String, String>()
        Regex("""<(string|int|long|boolean|float) name="([^"]+)"(?: value="([^"]*)")?\s*/?>(?:([^<]*)</string>)?""").findAll(xml).forEach { m ->
            out[m.groupValues[2]] = unescape(if (m.groupValues[1] == "string") m.groupValues[4] else m.groupValues[3])
        }
        return out
    }

    /** CarLinks egen logg (de siste 3000 linjene; én fil per dag i files/logs, den gamle fila hvis den finnes). */
    fun log(): List<String> = Sh.run("cat $DIR/files/carlink-log.txt $DIR/files/logs/carlink-*.txt 2>/dev/null | tail -n 3000", 10).lines()

    /** Batterispenningen CarLink har lagret: «<sekunder siden 1970> <tidels volt>» per linje. */
    fun battery(): List<String> = Sh.run("cat $DIR/files/battery/*.txt 2>/dev/null", 20).lines()

    private fun unescape(s: String) = s.replace("&quot;", "\"").replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
}

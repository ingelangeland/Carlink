package no.carlink

import android.content.Context
import android.os.Build
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Rydder gamle Wi-Fi-tellinger på bilskjermen (PLAN 2.1d). Hver gang Wi-Fi slås på, får wlan0 et nytt nummer i kjernen, og tellingene
 * til det gamle nummeret blir liggende. Etter noen dager bruker Androids nettjeneste 15–60 s på dem ved hver tilkobling, og musikken
 * venter så lenge. Selve slettingen gjør et lite program (tools/tellinger) som kjører noen hundredels sekunder og avslutter: det rører
 * bare Wi-Fi-numre som ikke finnes lenger, og feiler det, merker ikke resten av CarLink noe.
 */
object WifiCounters {
    private const val ASSET = "tellinger"

    /** Tellingene ligger slik bare i Android 9, og programmet er laget for skjermens prosessor. */
    private fun fits() = Build.VERSION.SDK_INT == 28 && Build.SUPPORTED_ABIS.firstOrNull() == "arm64-v8a"

    /** Kjøres utenfor skjermtråden. */
    fun clean(ctx: Context) {
        if (!fits()) return
        runCatching {
            val tool = install(ctx) ?: return
            val p = ProcessBuilder("su", "-c", "sh").redirectErrorStream(true).start()
            p.outputStream.bufferedWriter().use { it.write("'${tool.path}' clean 2>&1\nexit\n") }
            // Svaret er noen få linjer og får plass i røret, så det kan leses etterpå
            if (!p.waitFor(10, TimeUnit.SECONDS)) { p.destroy(); AppLog.w("wifi", "old data counters: no answer in 10 s"); return }
            AppLog.i("wifi", report(p.inputStream.bufferedReader().readText()))
        }.logFail("wifi: old data counters")
    }

    /** Legger programmet der det kan kjøres. Samme innhold fra før: ikke skriv på nytt. */
    private fun install(ctx: Context): File? {
        val want = runCatching { ctx.assets.open(ASSET).use { it.readBytes() } }.getOrNull() ?: return null   // telefonappen har den ikke
        val f = File(ctx.noBackupFilesDir, ASSET)
        if (!f.exists() || !f.readBytes().contentEquals(want)) {
            val tmp = File(ctx.noBackupFilesDir, "$ASSET.tmp")
            tmp.writeBytes(want)
            if (!tmp.renameTo(f)) { tmp.delete(); return null }
        }
        if (!f.canExecute() && !f.setExecutable(true, true)) return null
        return f
    }

    /** Linjen til loggen fra programmets svar: «CLEANED removed=28 numbers=2 kept=37 failed=0». */
    fun report(out: String): String {
        val m = Regex("""CLEANED removed=(\d+) numbers=(\d+) kept=(\d+) failed=(\d+)""").find(out)
            ?: return "old data counters: not cleaned (${out.trim().take(120).ifBlank { "no answer" }})"
        val (removed, numbers, kept, failed) = m.destructured
        return "old data counters: removed $removed lines from $numbers earlier Wi-Fi connections, $kept left" +
            if (failed != "0") ", $failed could not be removed" else ""
    }
}

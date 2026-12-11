package no.carlink

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Lagrer bilens batterispenning, så CarLink Diagnose → Battery kan vise utviklingen. Bilen melder den ca. hvert 20. sekund
 * mens skjermen er på; ingenting her holder skjermen våken. Én linje per måling: «<sekunder siden 1970> <tidels volt>»,
 * én fil per måned (files/battery/2026-12.txt, rundt 100 kB), beholdes i 24 måneder.
 */
object BatteryLog {
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "carlink-battery").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    private var lastAt = 0L
    /** Siste måling som var lagret før CarLink startet (det som er eldre, er ikke nytt). */
    private var before = -1L

    private fun dir(ctx: Context) = File(ctx.filesDir, "battery").apply { mkdirs() }

    /** En måling fra bilen akkurat nå. */
    fun add(ctx: Context, v: Int) { val t = System.currentTimeMillis() / 1000; worker.execute { runCatching { init(ctx); if (t - lastAt >= 5 || t < lastAt) { write(ctx, t, v); lastAt = t } } } }

    /** Målinger som lå i bilskjermens logg fra før CarLink rakk å starte – de første etter at bilen har stått er de viktigste. */
    fun addEarlier(ctx: Context, list: List<Pair<Long, Int>>) = worker.execute {
        runCatching { init(ctx); list.filter { it.first > before + 5 }.forEach { (t, v) -> write(ctx, t, v) } }
    }

    private fun init(ctx: Context) {
        if (before >= 0) return
        val files = dir(ctx).listFiles().orEmpty().sortedBy { it.name }
        before = files.lastOrNull()?.useLines { l -> l.mapNotNull { it.substringBefore(' ').toLongOrNull() }.maxOrNull() } ?: 0L
        files.dropLast(24).forEach { it.delete() }
    }

    private fun write(ctx: Context, t: Long, v: Int) {
        if (t < 1_790_000_000L) return             // klokka er ikke stilt ennå
        File(dir(ctx), SimpleDateFormat("yyyy-MM", Locale.US).format(Date(t * 1000)) + ".txt").appendText("$t $v\n")
    }
}

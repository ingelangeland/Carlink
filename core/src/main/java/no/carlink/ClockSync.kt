package no.carlink

import android.content.Context
import android.os.SystemClock
import java.util.Calendar

/**
 * Bilskjermen har ingen klokke som går når strømmen er borte: etter en kald start kan den stå på feil dato
 * (5. september 2023 kl. 22:57, loggen 12. desember) til den får tid fra nettet. Da trodde lyset at det var natt.
 * Telefonen sender sin klokke ved tilkobling; avviker skjermens med mer enn ett minutt, stilles den (root).
 */
object ClockSync {
    /** Er klokka åpenbart feil (før denne versjonen av CarLink fantes)? */
    fun clockWrong(now: Long = System.currentTimeMillis()) = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.YEAR) < 2026

    @Volatile private var phoneMinusUp: Long? = null
    /** Telefonens klokke nå, uansett hva skjermens klokke viser. null = telefonen har ikke sagt hva klokka er. */
    fun phoneNow(): Long? = phoneMinusUp?.let { it + SystemClock.elapsedRealtime() }

    fun fromPhone(ctx: Context, phoneMs: Long) {
        if (phoneMs <= 0) return
        val up = SystemClock.elapsedRealtime(); val boot = bootCount(ctx)
        phoneMinusUp = phoneMs - up
        // Stemmer telleren? (til loggen: grunnlaget for å stille klokka ved start)
        expected(load(ctx), up, boot)?.let { AppLog.i("time", "the screen's own count is ${(it - phoneMs) / 1000.0} s from the phone's clock") }
        ctx.prefs().edit().putLong("clockWall", phoneMs).putLong("clockUp", up).putInt("clockBoot", boot).apply()
        val diff = phoneMs - System.currentTimeMillis()
        if (kotlin.math.abs(diff) < 60_000) return
        AppLog.i("time", "the screen's clock was ${diff / 1000} s off – setting it from the phone")
        set(phoneMs, up)
    }

    /** Riktig tid sist gang den var sikker, og hva telleren og omstartsnummeret var da. */
    data class Mark(val wall: Long, val up: Long, val boot: Int)

    /**
     * Klokka står når bilen er parkert, men telleren «tid siden skjermen startet» går hele tiden (22. desember: klokka 47 min bak, telleren
     * riktig). null = kan ikke regnes ut: skjermen er startet på nytt siden, eller det er mer enn 14 dager siden.
     */
    fun expected(m: Mark?, up: Long, boot: Int): Long? =
        if (m == null || m.wall <= 0 || boot < 0 || m.boot != boot || up < m.up || up - m.up > 14L * 86_400_000) null else m.wall + (up - m.up)

    private fun load(ctx: Context) = ctx.prefs().let { p -> if (p.contains("clockWall")) Mark(p.getLong("clockWall", 0), p.getLong("clockUp", 0), p.getInt("clockBoot", -1)) else null }
    private fun bootCount(ctx: Context) = runCatching { android.provider.Settings.Global.getInt(ctx.contentResolver, android.provider.Settings.Global.BOOT_COUNT) }.getOrDefault(-1)

    /** Bilen er slått på: still klokka etter telleren med en gang. Telefonen kontrollerer den når den er koblet til. */
    fun atStart(ctx: Context) {
        val up = SystemClock.elapsedRealtime()
        val right = expected(load(ctx), up, bootCount(ctx)) ?: return
        val diff = right - System.currentTimeMillis()
        if (kotlin.math.abs(diff) < 20_000) return
        AppLog.i("time", "the screen's clock was ${diff / 1000} s off at the start – setting it from the screen's own count")
        set(right, up)
    }

    /** [rightAtUp] var riktig tid da telleren viste [up]. */
    private fun set(rightAtUp: Long, up: Long) {
        fun right() = rightAtUp + (SystemClock.elapsedRealtime() - up)
        Thread {
            runCatching {
                val p = ProcessBuilder("su", "-c", "sh").redirectErrorStream(true).start()
                p.outputStream.bufferedWriter().use {
                    // IAlarmManager.setTime (Android 9: kode 2) sier fra til resten av systemet; ellers toybox date i UTC
                    val t = right() + 300   // litt tid går med
                    val utc = java.text.SimpleDateFormat("MMddHHmmyyyy.ss", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date(t))
                    it.write("service call alarm 2 i64 $t >/dev/null 2>&1 || date -u $utc\nexit\n")
                }
                p.waitSeconds(8L)
            }
            val left = right() - System.currentTimeMillis()
            AppLog.i("time", if (kotlin.math.abs(left) < 60_000) "clock set" else "could not set the clock (still ${left / 1000} s off)")
            Hub.clockChanged?.invoke()
        }.start()
    }
}

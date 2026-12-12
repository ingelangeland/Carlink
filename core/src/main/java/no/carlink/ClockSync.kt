package no.carlink

import android.content.Context
import java.util.Calendar

/**
 * Bilskjermen har ingen klokke som går når strømmen er borte: etter en kald start kan den stå på feil dato
 * (5. september 2023 kl. 22:57, loggen 12. desember) til den får tid fra nettet. Da trodde lyset at det var natt.
 * Telefonen sender sin klokke ved tilkobling; avviker skjermens med mer enn ett minutt, stilles den (root).
 */
object ClockSync {
    /** Er klokka åpenbart feil (før denne versjonen av CarLink fantes)? */
    fun clockWrong(now: Long = System.currentTimeMillis()) = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.YEAR) < 2026

    fun fromPhone(ctx: Context, phoneMs: Long) {
        if (phoneMs <= 0) return
        val diff = phoneMs - System.currentTimeMillis()
        if (kotlin.math.abs(diff) < 60_000) return
        AppLog.i("time", "the screen's clock was ${diff / 1000} s off – setting it from the phone")
        Thread {
            runCatching {
                val p = ProcessBuilder("su", "-c", "sh").redirectErrorStream(true).start()
                p.outputStream.bufferedWriter().use {
                    // IAlarmManager.setTime (Android 9: kode 2) sier fra til resten av systemet; ellers toybox date i UTC
                    val t = phoneMs + 300   // litt tid går med
                    val utc = java.text.SimpleDateFormat("MMddHHmmyyyy.ss", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date(t))
                    it.write("service call alarm 2 i64 $t >/dev/null 2>&1 || date -u $utc\nexit\n")
                }
                p.waitSeconds(8L)
            }
            val left = phoneMs - System.currentTimeMillis()
            AppLog.i("time", if (kotlin.math.abs(left) < 60_000) "clock set" else "could not set the clock (still ${left / 1000} s off)")
            Hub.clockChanged?.invoke()
        }.start()
    }
}

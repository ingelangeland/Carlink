package no.carlink

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat

/**
 * Telefonens hotspot fortere på (eier, 22. desember 2026). En vanlig app får ikke slå på hotspoten, og Samsungs rutine «Bluetooth
 * tilkoblet» slår den på først ~8 s etter at bilen dukket opp. Rutiner kan også starte på et varsel med et bestemt ord – så CarLink
 * viser et stille varsel i det øyeblikket telefonen får kontakt med bilen, og et annet når bilen er borte. Varslene forsvinner av
 * seg selv. Av som standard: uten rutinene er de bare støy.
 */
object HotspotSignal {
    const val PREF = "hotspotSignal"
    /** Ordene rutinene ser etter. Ingen av dem er en del av den andre (testet), ellers ville «av» også startet «på». */
    const val ON = "CarLink hotspot on"
    const val OFF = "CarLink hotspot off"
    const val CHANNEL = "hotspot_signal"
    private const val ID = 47
    private const val GONE_MS = 20_000L
    private var lastOn: Boolean? = null
    private var lastAt = -1_000_000L

    fun enabled(ctx: Context) = ctx.prefs().getBoolean(PREF, false)

    /** Android melder ofte samme tilkobling to ganger (vanlig og lavenergi-Bluetooth): samme beskjed innen 5 s sendes ikke på nytt. */
    fun repeated(on: Boolean, last: Boolean?, sinceMs: Long) = on == last && sinceMs < 5_000

    /** Si fra til telefonens rutine. [why] til loggen. */
    @Synchronized fun send(ctx: Context, on: Boolean, why: String) {
        val now = SystemClock.elapsedRealtime()
        if (repeated(on, lastOn, now - lastAt)) return
        lastOn = on; lastAt = now
        runCatching {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Hotspot signal", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
            nm.cancel(ID)
            nm.notify(ID, NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentTitle(if (on) ON else OFF)
                .setContentText(if (on) "The car is here" else "The car is gone")
                .setPriority(NotificationCompat.PRIORITY_LOW).setSilent(true).setLocalOnly(true).setTimeoutAfter(GONE_MS).build())
        }.logFail("hotspot signal")
        AppLog.i("hotspot", "signal to the phone's routine: ${if (on) "on" else "off"} ($why)")
        if (on) ConnTimeline.mark("asked the phone's routine for the hotspot")
    }
}

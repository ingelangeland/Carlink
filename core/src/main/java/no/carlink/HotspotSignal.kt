package no.carlink

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat

/**
 * Telefonens hotspot fortere på (eier, 22. desember 2026). En vanlig app får ikke slå på hotspoten, og Samsungs rutine «Bluetooth
 * tilkoblet» slår den på først ~8 s etter at bilen dukket opp. Rutiner kan også starte på et varsel med et bestemt ord – så CarLink
 * viser et stille varsel i det øyeblikket telefonen får kontakt med bilen, og et annet når bilen er borte. Varslene forsvinner av
 * seg selv. Av som standard: uten rutinene er de bare støy.
 *
 * Korte stopp (telefonloggen 22. desember 12:46–12:50): rutinen holdt fortsatt på med «av» da «på» kom, og hotspoten kom sent eller
 * ikke i det hele tatt. Derfor venter «av» i [OFF_DELAY_MS], og «på» sendes på nytt til hotspoten faktisk er på vei opp ([carHere]).
 */
object HotspotSignal {
    const val PREF = "hotspotSignal"
    /** Ordene rutinene ser etter. Ingen av dem er en del av den andre (testet), ellers ville «av» også startet «på». */
    const val ON = "CarLink hotspot on"
    const val OFF = "CarLink hotspot off"
    const val CHANNEL = "hotspot_signal"
    private const val ID = 47
    private const val GONE_MS = 20_000L
    /** Så lenge står hotspoten på etter at bilen er borte. Kortere enn [LinkService.STOP_DELAY_MS]: da lever tjenesten fortsatt. */
    const val OFF_DELAY_MS = 90_000L
    private const val WATCH_MS = 60_000L
    private const val STABLE_MS = 20_000L
    const val MAX_SENDS = 6
    private var lastOn: Boolean? = null
    private var lastAt = -1_000_000L

    fun enabled(ctx: Context) = ctx.prefs().getBoolean(PREF, false)

    /** Android melder ofte samme tilkobling to ganger (vanlig og lavenergi-Bluetooth): samme beskjed innen 5 s sendes ikke på nytt. */
    fun repeated(on: Boolean, last: Boolean?, sinceMs: Long) = on == last && sinceMs < 5_000

    /** Skal «på» sendes en gang til? Vanligvis er hotspoten på vei opp etter 0,5–0,8 s, så 3 s uten den betyr at beskjeden ble borte. */
    fun resend(hotspotOn: Boolean, sends: Int, sinceSendMs: Long) =
        !hotspotOn && sends < MAX_SENDS && sinceSendMs >= if (sends <= 1) 3_000 else 5_000

    // Alt under kjører i hovedtråden (Bluetooth-mottakeren og tjenesten)
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var pendingOff: Runnable? = null
    private var watch: Runnable? = null
    private var awake: PowerManager.WakeLock? = null

    /** Bilens Bluetooth er tilkoblet: hotspoten skal på, og vi følger med til den er det. */
    fun carHere(ctx: Context) {
        val app = ctx.applicationContext
        val cameBack = pendingOff != null
        cancelOff()
        if (watch != null) return   // Android melder ofte samme tilkobling to ganger
        // Kort stopp: «av» ble aldri sendt, så hotspoten står på fra før
        val stillOn = cameBack && hotspotOn(app)
        if (stillOn) AppLog.i("hotspot", "the car is back – the hotspot is still on") else send(app, true, "car Bluetooth")
        val t0 = SystemClock.elapsedRealtime()
        var sends = if (stillOn) 0 else 1
        var lastSend = t0
        var onSince = 0L
        val r = object : Runnable {
            override fun run() {
                if (watch !== this) return
                val now = SystemClock.elapsedRealtime()
                val on = hotspotOn(app)
                if (on && onSince == 0L) {
                    onSince = now
                    if (sends > 1) AppLog.i("hotspot", "the hotspot came ${(now - t0) / 1000} s after the car (signal sent $sends times)")
                }
                if (!on) onSince = 0L
                if (resend(on, sends, now - lastSend)) { sends++; lastSend = now; send(app, true, "the hotspot is not on yet, signal $sends", again = true) }
                if (on && now - onSince >= STABLE_MS) { watch = null; return }
                if (now - t0 >= WATCH_MS) { watch = null; if (!on) AppLog.w("hotspot", "the hotspot did not come on (signal sent $sends times)"); return }
                main.postDelayed(this, 1000)
            }
        }
        watch = r
        main.postDelayed(r, 1000)
    }

    /** Bilens Bluetooth er borte. [canWait] = tjenesten lever en stund til, så «av» kan vente i tilfelle bilen startes igjen. */
    fun carGone(ctx: Context, canWait: Boolean) {
        val app = ctx.applicationContext
        watch = null
        cancelOff()
        if (!canWait) { send(app, false, "car Bluetooth gone"); return }
        AppLog.i("hotspot", "car Bluetooth gone – the hotspot stays on for ${OFF_DELAY_MS / 1000} s in case the car comes back")
        // Telefonen kan sove med skjermen av, og da står klokka til ventingen stille: hold den våken akkurat så lenge
        awake = runCatching { app.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "carlink:hotspotoff")
            .apply { setReferenceCounted(false); acquire(OFF_DELAY_MS + 5_000) } }.getOrNull()
        val r = Runnable { flushOff(app) }
        pendingOff = r
        main.postDelayed(r, OFF_DELAY_MS)
    }

    /** Venter «av» fortsatt? Send den nå (ventetiden er over, eller CarLink stoppes). */
    fun flushOff(ctx: Context) {
        if (pendingOff == null) return
        send(ctx.applicationContext, false, "car Bluetooth gone")
        cancelOff()
    }

    private fun cancelOff() {
        pendingOff?.let { main.removeCallbacks(it) }
        pendingOff = null
        runCatching { awake?.takeIf { it.isHeld }?.release() }
        awake = null
    }

    /** Er telefonens hotspot på eller på vei opp? Android husker siste melding (12 = slår seg på, 13 = på); ellers nettkortet. */
    private fun hotspotOn(ctx: Context): Boolean {
        val state = runCatching { ctx.registerReceiver(null, IntentFilter("android.net.wifi.WIFI_AP_STATE_CHANGED"))?.getIntExtra("wifi_state", -1) }.getOrNull() ?: -1
        if (state >= 0) return state == 12 || state == 13
        return runCatching { java.net.NetworkInterface.getNetworkInterfaces().toList()
            .any { it.isUp && (it.name.startsWith("swlan") || it.name.startsWith("ap") || it.name.startsWith("softap") || it.name == "wlan1") } }.getOrDefault(false)
    }

    /** Si fra til telefonens rutine. [why] til loggen. [again] = send selv om samme beskjed nettopp er sendt. */
    @Synchronized fun send(ctx: Context, on: Boolean, why: String, again: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (!again && repeated(on, lastOn, now - lastAt)) return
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

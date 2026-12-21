package no.carlink

import android.content.Context
import android.os.Handler
import android.os.SystemClock

/**
 * Play/pause i midtkonsollen slår bare av lyden i bilen, og sangen gikk videre uten lyd: CarLink setter musikken på pause
 * imens, og spiller videre når lyden kommer tilbake (Settings → Music → «mutePauses»). Bilen melder lyden i 2a 0a 07 (CarFrames.muted).
 * Flyttet ut av JoyMouseService i 3.3.3 (oppdeling R2d), uendret. Bare på skjermtråden (unntatt [muted], som lesetråden leser).
 */
internal class MutePause(private val ctx: Context, private val main: Handler, private val callOn: () -> Boolean) {
    /** Er lyden i bilen av (null = ikke kjent ennå)? Leses også av lesetråden. */
    @Volatile var muted: Boolean? = null
        private set
    /** Musikken CarLink satte på pause da lyden ble slått av: appen, eller "" for telefonen. */
    private var mutePaused: String? = null
    private var mutePausedAt = 0L
    private val muteApply = Runnable { applyMute() }

    fun carMute(on: Boolean) {
        val first = muted == null
        if (muted == on) return
        muted = on
        if (first) return                       // bare slik det var da CarLink startet
        main.removeCallbacks(muteApply); main.postDelayed(muteApply, 250)
    }

    private fun applyMute() {
        val now = SystemClock.elapsedRealtime()
        if (muted == true) {
            // Samtale, bilen av: ikke rør noe. Da styrer Android og bilen lyden selv.
            if (!ctx.prefs().getBoolean("mutePauses", true) || callOn() || Hub.parked.value || mutePaused != null) return
            val l = Hub.localMedia.value
            if (l?.playing == true && l.pkg.isNotBlank()) {
                LocalResume.carMuted()          // ikke regnet som at du pauset selv: musikken starter som vanlig neste gang
                if (MediaListener.controlPkg(l.pkg, "pause")) { mutePaused = l.pkg; mutePausedAt = now }
            } else if (Hub.remoteMedia.value?.playing == true) { Hub.mediaCommand("pause"); mutePaused = ""; mutePausedAt = now }
            if (mutePaused != null) AppLog.i("music", "the car's sound was turned off – music paused")
            return
        }
        val pkg = mutePaused ?: return
        if (callOn()) { main.postDelayed(muteApply, 2000); return }      // spill videre etter samtalen
        mutePaused = null
        if (now - mutePausedAt > 1_800_000 || Hub.parked.value) return
        if (Hub.localMedia.value?.playing == true || Hub.remoteMedia.value?.playing == true) return
        AppLog.i("music", "the car's sound is back – playing on")
        if (pkg.isEmpty()) Hub.mediaCommand("play")
        else if (!MediaListener.controlPkg(pkg, "play")) LocalResume.playLast(ctx)
    }

    /** En samtale er over mens lyden er av: musikken fra før samtalen starter når lyden kommer tilbake. */
    fun pausedDuringCall(pkg: String) { mutePaused = pkg; mutePausedAt = SystemClock.elapsedRealtime() }

    /** Bilen slått av: glem alt. */
    fun reset() { main.removeCallbacks(muteApply); mutePaused = null; muted = null }
}

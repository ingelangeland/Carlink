package no.carlink

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings

/**
 * Kartsiden fram igjen etter en stopp midt i navigasjonen. Reglene er i [RouteBack]. Bare et tidspunkt lagres, aldri et sted.
 * Ser etter hvert sekund, men bare når det er et merke, og høyst [RouteBack.GIVE_UP_MS] etter at bilen er slått på. Når bilen er av, går ingenting.
 */
object RouteStart {
    private const val KEY = "routeAtCarOff"
    private val main = Handler(Looper.getMainLooper())
    private var off = false
    private var onAt = 0L
    private var playingAt = 0L

    private fun mark(ctx: Context) = RouteBack.read(ctx.prefs().getString(KEY, null))
    private fun boot(ctx: Context) = runCatching { Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT) }.getOrDefault(-1)
    /** Skrives med en gang: starter CarLink på nytt like etter, skal det ikke skje én gang til. */
    private fun forget(ctx: Context) { ctx.prefs().edit().remove(KEY).commit() }

    fun carOff(ctx: Context) {
        main.removeCallbacksAndMessages(null)
        val old = mark(ctx)
        val new = RouteBack.carOff(old, off, MediaListener.navigates, SystemClock.elapsedRealtime(), boot(ctx))
        off = true; onAt = 0L
        if (new == null || new == old) return
        ctx.prefs().edit().putString(KEY, new.write()).apply()
        AppLog.i("map", "route: navigating at car off")
    }

    /** Et nytt sted fra telefonen gjelder i stedet. */
    fun newPlace(ctx: Context) { if (mark(ctx) != null) { stop(ctx, "a new place came from the phone") } }

    fun carOn(act: ReceiverActivity) {
        off = false
        if (onAt != 0L || mark(act) == null) return
        onAt = SystemClock.elapsedRealtime(); playingAt = 0L
        main.postDelayed(look, 1000)
    }

    private val look = Runnable { step(asked = false) }
    /** [asked]: bilens logg er nettopp spurt om R, og den sier nei. */
    private fun step(asked: Boolean) {
        val act = ReceiverActivity.shown?.get()?.takeIf { !it.isDestroyed } ?: return
        val m = mark(act) ?: return
        val now = SystemClock.elapsedRealtime()
        if (Hub.localMedia.value?.playing != true && Hub.remoteMedia.value?.playing != true) playingAt = 0L else if (playingAt == 0L) playingAt = now
        val n = RouteBack.Now(now, boot(act), onAt, Hub.userActiveAt, if (playingAt == 0L) -1 else now - playingAt, now < Hub.introUntil, ReceiverActivity.front === act,
            Reversing.known, CarPhone.call.value != null, MediaListener.navigates, act.pageShows?.hasMap == true)
        when (val d = RouteBack.step(m, n)) {
            RouteBack.Do.Wait -> main.postDelayed(look, 1000)
            is RouteBack.Do.Drop -> stop(act, d.why)
            // Bilens logg spørres om R før skjermen tas. Det kan ta tid, så alt sees på nytt etterpå
            RouteBack.Do.Open -> if (asked) open(act) else Reversing.whenNot("the route from before the car was off", { onAt != 0L && !act.isDestroyed && mark(act) != null }) { step(asked = true) }
        }
    }

    private fun open(act: ReceiverActivity) {
        val s = (SystemClock.elapsedRealtime() - onAt) / 1000
        forget(act)
        if (!act.openMapAfterStart()) { AppLog.i("map", "route: not brought back – the map page is not possible now"); return }
        AppLog.i("map", "route: map page opened, $s s after the start")
        // CarLink ser bare om Maps navigerer, ikke om ruten står klar med Start
        main.postDelayed({ AppLog.i("map", "route: ${if (MediaListener.navigates) "Google Maps navigates" else "Google Maps does not navigate (Start not pressed, or no route)"} 30 s after") }, 30_000)
    }

    private fun stop(ctx: Context, why: String) {
        main.removeCallbacksAndMessages(null)
        forget(ctx)
        AppLog.i("map", "route: not brought back – $why")
    }
}

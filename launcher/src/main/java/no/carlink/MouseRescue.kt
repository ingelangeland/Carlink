package no.carlink

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import no.carlink.MouseRules.Step

/**
 * Ser etter at musa faktisk kom, og får den tilbake når Android ikke kobler den til (PLAN 1.14). Stegene og tidene står i MouseRules.
 * Tidtakerne går på våken tid: sover skjermen, skjer ingenting, og ingenting vekker den. Ett løp per start av CarLink, og ett nytt når
 * bilen slås på igjen hvis det forrige ga opp (MouseRun).
 */
object MouseRescue {
    private val main = Handler(Looper.getMainLooper())
    // Bare på skjermtråden
    private val run = MouseRun()
    private var pending: Runnable? = null
    private var from = 0L
    private var last: Step? = null
    private var postponed = 0

    private fun boot(ctx: Context) = runCatching { Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT) }.getOrDefault(-1)
    private fun locked(ctx: Context) = MouseRules.lockedNow(ctx.prefs().getInt(LOCKED, -1), boot(ctx))
    /** Tjenesten som skal stå i Androids liste nå. */
    fun component(ctx: Context) = if (locked(ctx)) MouseRules.BACKUP else MouseRules.MAIN

    /** Når CarLink starter: er skjermen startet på nytt siden reserven ble tatt i bruk, er den vanlige musa i orden igjen. */
    fun atStart(ctx: Context) {
        // Én linje per slik start: hvilken mus, og hvorfor
        if (locked(ctx)) AppLog.i("joystick", "using the backup mouse: Android locked the ordinary one earlier, until the screen is restarted (screen start no. ${boot(ctx)})")
        if (ctx.prefs().getBoolean(BACKUP_ON, false) && !locked(ctx)) { backup(ctx, false); AppLog.i("joystick", "using the ordinary mouse: the screen has been restarted since the backup was needed, or its counter is unknown – backup switched off") }
    }

    private val name = ComponentName("no.carlink.launcher", "no.carlink.BackupMouse")
    /** Uten at Android stopper CarLink («pm enable» gjør det). Android merker det først etter opptil ~10 s, derfor gjøres det ett steg før. */
    private fun backup(ctx: Context, on: Boolean) {
        ctx.prefs().edit().putBoolean(BACKUP_ON, on).apply()
        runCatching {
            ctx.packageManager.setComponentEnabledSetting(name, if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP)
        }.logFail("backup mouse on=$on")
    }

    /** Skriver Androids liste. Bare CarLinks egne linjer endres. [offMs]: ta dem ut først, og vent så lenge. */
    private fun write(ctx: Context, want: String, offMs: Long): Boolean {
        val cur = Settings.Secure.getString(ctx.contentResolver, KEY)
        val off = MouseRules.list(cur, null); val on = MouseRules.list(cur, want)
        if (off == null || on == null) { AppLog.w("joystick", "the list of accessibility services looks strange – not touched"); return false }
        return Root.run((if (offMs > 0) "settings put secure $KEY '$off'; sleep ${offMs / 1000.0}\n" else "") +
            "settings put secure $KEY '$on'; settings put secure accessibility_enabled 1; echo written") ?.contains("written") == true
    }

    /** Skal musa være i gang uten å være det? Kalles som før: 0,5 s etter start, 2,5 s etter omstart av skjermen og når CarLink vises. */
    fun check(ctx: Context) {
        val app = ctx.applicationContext
        if (!wanted(app) || JoyMouseService.running() || !run.begin()) return
        listen(app)
        from = SystemClock.uptimeMillis(); last = null; postponed = 0
        next(app, MouseRules.stages(locked(app)))
    }
    private fun wanted(ctx: Context) = JoyMouseService.wanted(ctx) || JoyMouseService.homeOnly(ctx)

    private fun next(ctx: Context, left: List<MouseRules.Stage>) {
        val s = left.firstOrNull() ?: return run.end(gaveUp = false)
        val r = Runnable {
            pending = null
            if (JoyMouseService.running() || !wanted(ctx)) return@Runnable run.end(gaveUp = false)
            Thread({
                // Første steg som før: uten å se etter om bilen er av (musa skal være klar når den slås på)
                val lit = ctx.getSystemService(PowerManager::class.java).isInteractive
                val off = s.step != Step.PUT_BACK && MouseRules.carOff(lit,
                    if (lit) Root.run("dumpsys activity activities 2>/dev/null | grep -m1 mResumedActivity") else null)
                val ok = !off && !JoyMouseService.running() && take(ctx, s.step)
                main.post {
                    if (off || !ok && !JoyMouseService.running() && s.step != Step.PUT_BACK && s.step != Step.GIVE_UP && postponed < 6) {
                        // Bilen er av, eller root svarte ikke: samme steg senere. Resten forskyves like mye.
                        if (postponed == 0) AppLog.i("joystick", "mouse not connected, but ${if (off) "the car is off" else "root did not answer"} – waiting")
                        val w = MouseRules.waitMs(postponed++); from += SystemClock.uptimeMillis() + w - (from + s.atMs)
                        run.waiting = true; next(ctx, left)
                    } else { last = s.step; run.waiting = false; if (s.step == Step.GIVE_UP) run.end(gaveUp = true) else next(ctx, left.drop(1)) }
                }
            }, "carlink-mouse-rescue").start()
        }
        pending = r; dueAt = from + s.atMs
        main.postDelayed(r, (dueAt - SystemClock.uptimeMillis()).coerceAtLeast(0))
    }

    /**
     * Skjermen tennes når bilen slås på – også når musa mangler, og da er det musetjenesten som ellers ville sagt fra (Hub.parked).
     * Lyttes det bare etter fra første gang musa mangler.
     */
    private var listening = false
    private fun listen(ctx: Context) {
        if (listening) return
        listening = true
        ctx.registerReceiver(object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: android.content.Intent) = carOn(ctx)
        }, android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_ON))
    }
    private fun carOn(ctx: Context) {
        when (run.carOn()) {
            MouseRun.CarOn.SOONER -> pending?.let {
                main.removeCallbacks(it); postponed = 0
                val now = SystemClock.uptimeMillis(); val at = now + MouseRules.CAR_ON_MS
                from += at - dueAt; dueAt = at
                main.postDelayed(it, MouseRules.CAR_ON_MS)
            }
            MouseRun.CarOn.NEW_RUN -> { AppLog.i("joystick", "the screen is on again and the mouse is missing – one new try"); check(ctx) }
            MouseRun.CarOn.NOTHING -> Unit
        }
    }
    private var dueAt = 0L

    /** Gjør steget (egen tråd). false = root svarte ikke. */
    private fun take(ctx: Context, step: Step): Boolean = when (step) {
        Step.PUT_BACK -> {
            val foreign = !MouseRules.list(Settings.Secure.getString(ctx.contentResolver, KEY), null).isNullOrEmpty()
            write(ctx, component(ctx), if (foreign) 300 else 0).also {
                AppLog.i("joystick", "mouse service was not running – ${if (it) "put back" else "could NOT be put back (root)"}${if (locked(ctx)) " (backup)" else ""}, waiting for it")
            }
        }
        Step.OFF_ON -> {
            write(ctx, component(ctx), 1000).also {
                if (!it) return@also
                backup(ctx, true)      // Android trenger tid på å se den, og den er klar hvis neste steg trengs
                AppLog.w("joystick", "mouse service still not connected after ${since()} s – switched off and on")
            }
        }
        Step.SWITCH -> {
            ctx.prefs().edit().putInt(LOCKED, boot(ctx)).commit()
            write(ctx, MouseRules.BACKUP, 500).also { if (!it) ctx.prefs().edit().remove(LOCKED).apply() else AppLog.w("joystick", "Android does not connect the mouse service (${since()} s) – changing to the backup mouse until the screen is restarted") }
        }
        Step.GIVE_UP -> { AppLog.w("joystick", "mouse STILL MISSING after ${since()} s – no more tries until the car is switched on again. Restarting the screen brings it back"); true }
    }
    private fun since() = (SystemClock.uptimeMillis() - from) / 1000

    /** Musa er tilkoblet (skjermtråden). Skriver bare noe når den måtte hjelpes. */
    fun connected(svc: JoyMouseService) {
        val s = last
        if (run.busy && s != null) AppLog.i("joystick", "mouse connected ${since()} s after CarLink missed it (last step: $s${if (svc is BackupMouse) ", backup mouse" else ""})")
        run.connected()
        // Den vanlige kom likevel: da er den ikke låst
        if (svc !is BackupMouse && locked(svc)) svc.prefs().edit().remove(LOCKED).apply()
    }

    private const val KEY = "enabled_accessibility_services"
    private const val LOCKED = "mouseLockedBoot"
    private const val BACKUP_ON = "mouseBackupOn"
}

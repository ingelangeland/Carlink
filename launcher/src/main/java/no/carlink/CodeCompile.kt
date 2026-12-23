package no.carlink

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Forhåndsoversetter CarLinks egen kode én gang etter hver installasjon, med Androids egen kommando. Androids installasjon på bilskjermen
 * oversetter nesten ingenting (base.odex 69 kB, lest i bilen 23. desember 2026), så koden ble oversatt mens CarLink startet og ble brukt.
 * Android kan gjøre det selv når enheten hviler og lader, men det skjer knapt i en bil.
 *
 * Bare med bilen på, telefonen tilkoblet i fem minutter og skjermen stille ([CompileRule]). Android gjør jobben i en egen prosess med
 * lavere prioritet; CarLink og musa går videre, og resultatet brukes fra neste gang CarLink startes. Slås bilen av og bare CarLink
 * stoppes, gjør Android jobben ferdig. Forsøket merkes FØR det kjøres, så det aldri gjentas for samme installasjon.
 *
 * Går strømmen, eller dør oversetteren, blir koden stående helt uten oversetting – dårligere enn før (prøvd på Android 9). Da settes den
 * tilbake til slik installasjonen etterlot den, én gang.
 */
object CodeCompile {
    private const val CHECK_MS = 60_000L
    private const val LIMIT_S = 180L
    private const val FOR = "compiledFor"
    private const val STEP = "compileStep"
    private const val RUNNING = "running"
    private const val DONE = "done"
    private val main = Handler(Looper.getMainLooper())

    /** Koster ingenting i oppstarten: første sjekk kommer etter ett minutt. */
    fun start(ctx: Context) {
        val app = ctx.applicationContext
        main.postDelayed({ check(app) }, CHECK_MS)
    }

    private fun check(app: Context) {
        val i = runCatching { app.packageManager.getPackageInfo(app.packageName, 0) }.getOrNull() ?: return
        val stamp = CompileRule.stamp(androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(i), i.lastUpdateTime)
        val tried = app.prefs().getString(FOR, null) == stamp
        // Avbrutt sist (CarLink ble stoppet, eller strømmen gikk): se hvordan det gikk, prøv aldri på nytt
        val job: () -> Unit = when {
            !tried -> { { compile(app, stamp) } }
            app.prefs().getString(STEP, null) == RUNNING -> { { finish(app, "interrupted last time") } }
            else -> return
        }
        val rule = CompileRule()
        object : Runnable {
            override fun run() {
                val carOn = !Hub.parked.value && !app.prefs().getBoolean("carIsOff", false)
                val busy = Reversing.known || CarPhone.call.value != null || Updater.busy()
                if (!rule.ready(SystemClock.uptimeMillis(), carOn, Hub.connected.value, SystemClock.elapsedRealtime() - Hub.userActiveAt, busy)) {
                    main.postDelayed(this, CHECK_MS); return
                }
                Thread(job, "carlink-compile").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
            }
        }.run()
    }

    private fun kb(app: Context) = Perf.compiledKb(app.applicationInfo.sourceDir)

    private fun compile(app: Context, stamp: String) {
        val before = kb(app)
        val already = before >= CompileRule.COMPILED_KB
        // Merket skrives til disk før kommandoen: ett forsøk per installasjon, uansett hvordan det går
        if (!app.prefs().edit().putString(FOR, stamp).putString(STEP, if (already) DONE else RUNNING).commit()) {
            AppLog.w("compile", "could not save the mark – not compiling"); return
        }
        if (already) { AppLog.i("compile", "CarLink's code is already compiled (base.odex $before kB)"); return }
        AppLog.i("compile", "compiling CarLink's code once for this version (base.odex $before kB now) – in the background")
        val t0 = SystemClock.elapsedRealtime()
        val r = CompileRule.result(Root.run(CompileRule.script(app.packageName), LIMIT_S))
        finish(app, "$r after ${(SystemClock.elapsedRealtime() - t0) / 100 / 10.0} s, base.odex was $before kB")
    }

    /** Hvordan står det til etterpå? Er oversettingen ødelagt, settes den tilbake til slik installasjonen etterlot den. */
    private fun finish(app: Context, how: String) {
        val state = CompileRule.state(Root.run(CompileRule.STATE_SCRIPT), app.packageName)
        if (state == null) { AppLog.w("compile", "$how – could not read the result, looked at again after the next start"); return }
        app.prefs().edit().putString(STEP, DONE).commit()     // også før tilbakestillingen: den prøves bare én gang
        val now = kb(app)
        if (!CompileRule.broken(state)) {
            val line = "$how → $now kB ($state), used from the next start"
            if (now >= CompileRule.COMPILED_KB) AppLog.i("compile", line) else AppLog.w("compile", "$line – almost nothing was compiled, not tried again for this version")
            return
        }
        AppLog.w("compile", "$how – Android has no usable compiled code ($state), putting it back as the install left it")
        val r = CompileRule.result(Root.run(CompileRule.resetScript(app.packageName), LIMIT_S))
        AppLog.i("compile", "put back: $r, base.odex ${kb(app)} kB (${CompileRule.state(Root.run(CompileRule.STATE_SCRIPT), app.packageName)}) – not tried again for this version")
    }
}

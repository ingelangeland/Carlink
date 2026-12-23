package no.carlink

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Forhåndsoversetter CarLinks egen kode etter hver installasjon, med Androids egen kommando. Androids installasjon på bilskjermen
 * oversetter nesten ingenting (base.odex 69 kB, lest i bilen 23. desember 2026), så koden ble oversatt mens CarLink startet og ble brukt.
 * Android kan gjøre det selv når enheten hviler og lader, men det skjer knapt i en bil.
 *
 * Bare med bilen på, telefonen tilkoblet i fem minutter og skjermen stille ([CompileRule]). Android gjør jobben i en egen prosess med
 * lavere prioritet; CarLink og musa går videre, og resultatet brukes fra neste gang CarLink startes. Slås bilen av og bare CarLink
 * stoppes, gjør Android jobben ferdig. Går strømmen, eller dør oversetteren, er koden uten oversetting til neste kjøretur: da er fila
 * for liten eller borte, og det prøves én gang til. Høyst to forsøk per installasjon, telt FØR de kjøres, så det aldri går i ring.
 */
object CodeCompile {
    private const val CHECK_MS = 60_000L
    private const val LIMIT_S = 180L
    private const val FOR = "compiledFor"
    private const val TRIES = "compileTries"
    private const val OK = "compileOk"
    private val main = Handler(Looper.getMainLooper())

    /** Koster ingenting i oppstarten: første sjekk kommer etter ett minutt. */
    fun start(ctx: Context) {
        val app = ctx.applicationContext
        main.postDelayed({ check(app) }, CHECK_MS)
    }

    private fun kb(app: Context) = Perf.compiledKb(app.applicationInfo.sourceDir)
    private fun state(app: Context) = CompileRule.state(Root.run(CompileRule.STATE_SCRIPT), app.packageName)

    /**
     * Aldri mens det kjøres etter kart: bare når CarLinks egen hjemmeskjerm står fremme uten noen meny åpen, og ingen navigasjon er i gang
     * (verken på skjermen eller telefonen). Heller ikke under rygging, samtale eller oppdatering.
     */
    private fun busy() = !CompileRule.homeIdle(ReceiverActivity.front != null, Perf.where(), Hub.localNav.value != null || Hub.remoteNav.value != null) ||
        Reversing.known || CarPhone.call.value != null || Updater.busy()

    private fun check(app: Context) {
        val i = runCatching { app.packageManager.getPackageInfo(app.packageName, 0) }.getOrNull() ?: return
        val stamp = CompileRule.stamp(androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(i), i.lastUpdateTime)
        val p = app.prefs()
        if (p.getString(FOR, null) != stamp) p.edit().putString(FOR, stamp).remove(TRIES).remove(OK).apply()
        val next = CompileRule.next(kb(app), p.getInt(TRIES, 0), p.getBoolean(OK, false))
        if (next == CompileRule.Next.DONE || next == CompileRule.Next.GIVE_UP) return
        val rule = CompileRule()
        val began = SystemClock.uptimeMillis()
        var told = false
        object : Runnable {
            override fun run() {
                val carOn = !Hub.parked.value && !p.getBoolean("carIsOff", false)
                val again = this
                if (!rule.ready(SystemClock.uptimeMillis(), carOn, Hub.connected.value, SystemClock.elapsedRealtime() - Hub.userActiveAt, busy())) {
                    main.postDelayed(again, CHECK_MS); return
                }
                Thread({
                    // Joysticken og bilknappene kjenner CarLink selv. Trykk på skjermen, i alle apper, vet Android om.
                    val use = CompileRule.sinceUse(Root.run(CompileRule.USE_SCRIPT))
                    if (busy() || use != null && !CompileRule.quiet(use)) {
                        if (!told && SystemClock.uptimeMillis() - began > 15 * 60_000L) { told = true; AppLog.i("compile", "waiting: the screen was used ${use?.let { it / 1000 }} s ago") }
                        main.postDelayed(again, CHECK_MS)
                    } else work(app, use)
                }, "carlink-compile").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
            }
        }.run()
    }

    private fun work(app: Context, sinceUse: Long?) {
        val p = app.prefs()
        val before = kb(app)
        val tries = p.getInt(TRIES, 0)
        if (CompileRule.next(before, tries, p.getBoolean(OK, false)) == CompileRule.Next.CHECK_STATE) {
            val s = state(app) ?: return                      // kunne ikke leses: ses på igjen ved neste start
            if (!CompileRule.broken(s)) { p.edit().putBoolean(OK, true).apply(); AppLog.i("compile", "finished after CarLink was stopped: base.odex $before kB ($s)"); return }
            AppLog.w("compile", "try $tries was cut off: base.odex $before kB, but $s")
            if (tries >= CompileRule.MAX_TRIES) { p.edit().putInt(TRIES, CompileRule.MAX_TRIES + 1).apply(); return }   // ikke spør igjen
        }
        // Telles på disk før kommandoen, så det aldri blir flere enn to, uansett hvordan det går
        val n = tries + 1
        if (!p.edit().putInt(TRIES, n).putBoolean(OK, false).commit()) { AppLog.w("compile", "could not save the count – not compiling"); return }
        AppLog.i("compile", "compiling CarLink's code in the background, try $n of ${CompileRule.MAX_TRIES} (base.odex $before kB now, screen last used ${sinceUse?.let { "${it / 1000} s ago" } ?: "unknown"})")
        if (n > 1) AppLog.i("compile", "list of code to compile put back: ${Root.run(CompileRule.profileScript(app.packageName))?.trim()} (1 = done)")
        val t0 = SystemClock.elapsedRealtime()
        val r = CompileRule.result(Root.run(CompileRule.script(app.packageName), LIMIT_S))
        val took = (SystemClock.elapsedRealtime() - t0) / 100 / 10.0
        val s = state(app); val now = kb(app)
        val line = "$r after $took s, base.odex $before kB → $now kB (${s ?: "state unknown"})"
        if (r == "Success" && now >= CompileRule.COMPILED_KB && !CompileRule.broken(s)) {
            p.edit().putBoolean(OK, true).apply()
            AppLog.i("compile", "$line, used from the next start")
        } else AppLog.w("compile", line + if (n < CompileRule.MAX_TRIES) " – one more try after the next start" else " – not tried again for this version")
    }
}

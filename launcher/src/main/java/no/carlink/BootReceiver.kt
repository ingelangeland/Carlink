package no.carlink

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Bilskjermen starter (eller våkner fra «hurtigstart»): åpne CarLink med en gang, så du ikke
 * må trykke Hjem. Skjermens eget oppstartsvalg pekte på Car Launcher PRO, som er avinstallert.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        AppLog.init(ctx); AppLog.i("app", "boot: ${i.action}")
        Reversing.whenNot("CarLink after boot", { true }) {
            runCatching {
                ctx.startActivity(Intent(ctx, ReceiverActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
            }
        }
        SystemFix.apply(ctx)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ SystemFix.healJoystick(ctx) }, 2500)
    }
}

/** Små rettelser i bilskjermens oppsett som krever root. Kjøres i bakgrunnen, høyst én gang per oppstart. */
object SystemFix {
    @Volatile private var done = false

    /** Bilskjermens sidepanel (fanen på kanten av skjermen, en del av com.spd.home). */
    const val SIDE_PANEL = "com.spd.home/com.spd.ex.window.ExtendsWindowService"
    fun sidePanel(ctx: Context, show: Boolean) {
        ctx.prefs().edit().putBoolean("hideSidePanel", !show).apply()
        AppLog.i("app", "car screen side panel ${if (show) "shown" else "hidden"}")
        Thread {
            Root.run(if (show) "pm enable $SIDE_PANEL; am startservice -n $SIDE_PANEL -a com.spd.ex.window.show"
                     else "am stopservice -n $SIDE_PANEL; pm disable $SIDE_PANEL")
        }.start()
    }

    /**
     * Alt i én root-kommando (raskere oppstart):
     *  - bilskjermens egne hjemmeskjermer skal være PÅ (com.spd.home styrer oppstarten; Launcher3 startes
     *    direkte når bilen slås på – CarLink tar over etterpå) – rydder opp etter en tidligere versjon
     *  - CarLink er valgt hjemmeskjerm og står i skjermens «start ved oppstart»
     *  - logger hva som vises nå, og (én gang) hvilket signal som starter ZLink når bilen slås på
     */
    fun apply(ctx: Context) {
        if (done) return
        done = true
        val pkg = ctx.packageName
        val p = ctx.prefs()
        val probe = !p.getBoolean("accProbeDone", false)
        Thread {
            val out = Root.run(buildString {
                append("pm enable com.spd.home >/dev/null 2>&1\n")
                if (!p.getBoolean("homesRestored", false)) append("pm enable com.android.launcher3 >/dev/null 2>&1\n")
                append("pm set-home-activity $pkg/no.carlink.ReceiverActivity >/dev/null 2>&1\n")
                // Større systemlogg (gjelder til neste omstart), så «Send log» dekker flere minutter enn i dag (40–75 s).
                // Hovedloggen 2 MB, systemdelen 1 MB. (4 MB gjorde hver lesing treg når den var full: 8 s, loggen 11. desember.)
                append("logcat -b main -G 2M >/dev/null 2>&1; logcat -b system -G 1M >/dev/null 2>&1\n")
                append("[ \"$(settings get system SETTING_LUNCH_FIRST_APP)\" = \"$pkg\" ] || { settings put system SETTING_LUNCH_FIRST_APP $pkg; echo LAUNCH_CHANGED; }\n")
                // Skjermtastaturet også når Android tror et fysisk tastatur er koblet til (bilens knapper melder seg som tastatur), og logg
                // hvilke tastaturer som finnes og hvilket som er valgt (eier, 12. desember: T9-tastaturet kom ikke fram)
                append("[ \"$(settings get secure show_ime_with_hard_keyboard)\" = \"1\" ] || { settings put secure show_ime_with_hard_keyboard 1; echo IME_SHOW_ON; }\n")
                append("echo IME; settings get secure default_input_method; ime list -s 2>/dev/null | tr \"\\n\" \" \"; echo\n")
                if (p.getBoolean("hideSidePanel", false)) append("am stopservice -n $SIDE_PANEL >/dev/null 2>&1; pm disable $SIDE_PANEL >/dev/null 2>&1\n")
                append("echo TOP; dumpsys activity activities | grep -m 2 mResumedActivity\n")
                if (probe) append("echo ZLINK; dumpsys package com.zjinnova.zlink | grep -B2 -A8 StartupBroadcastReceiver | head -30\n")
            }, 30) ?: return@Thread
            p.edit().putBoolean("homesRestored", true).remove("disableFactoryHome").remove("disabledHomes").remove("crashTimes").apply()
            if ("LAUNCH_CHANGED" in out) AppLog.i("app", "screen's startup app set to CarLink")
            Keyboards.apply(ctx)
            SystemBars.everywhere(ctx)
            if ("IME_SHOW_ON" in out) AppLog.i("app", "on-screen keyboard now shown even with the car's buttons counted as a keyboard")
            out.substringAfter("IME\n", "").lines().take(2).let { l ->
                if (l.size == 2) AppLog.i("app", "keyboard in use: ${l[0].trim()} · installed: ${l[1].trim().take(300)}")
            }
            out.substringAfter("TOP", "").substringBefore("ZLINK").lines().firstOrNull { "Activity" in it }?.let {
                AppLog.i("app", "in front at start: ${it.trim().take(200)}")
            }
            if (probe && "ZLINK" in out) {
                AppLog.i("app", "zlink startup receiver:\n" + out.substringAfter("ZLINK").lines().filter { it.isNotBlank() }.take(25).joinToString("\n"))
                p.edit().putBoolean("accProbeDone", true).apply()
            }
        }.start()
    }

    /** Bilskjermens egne hjemmeskjermer. De er på (com.spd.home styrer oppstarten), men skal ikke vises. */
    val OTHER_HOMES = listOf("com.spd.home", "com.android.launcher3")
    fun homesAway(ctx: Context) = ctx.prefs().getBoolean("replaceFactoryHome", true)
    @Volatile private var clearing = false

    /**
     * Når bilen slås av, stopper bilskjermen CarLink. Ligger originalens vindu igjen under, er det DET som kommer fram
     * når bilen slås på (loggen 10. desember 19:25: synlig i 14 s). Er det borte, åpner Android CarLink direkte.
     */
    fun clearOtherHomes(ctx: Context) {
        if (!homesAway(ctx) || clearing) return
        clearing = true
        val apk = ctx.applicationInfo.sourceDir
        Thread {
            // Kjører originalen videre i bakgrunnen etter at vinduet er borte (19. desember 11:52: etter en oppdatering av CarLink,
            // 134 MB): stopp den skånsomt med «am kill» – bare det Android selv ville stoppe ved minnemangel (aldri mens den vises
            // eller gjør noe for bilen). Den er fortsatt på, og fortsatt reserven om CarLink krasjer (CLAUDE.md: aldri slå den av).
            val check = """
                sleep 1
                if pidof com.spd.home >/dev/null; then
                  if dumpsys activity activities | grep -q 'mResumedActivity.*com.spd.home'; then echo 'CLEARED-CHECK com.spd.home is showing - left alone'
                  else
                    am kill com.spd.home; sleep 0.5
                    if pidof com.spd.home >/dev/null; then echo 'CLEARED-CHECK com.spd.home still running (busy for the car - left alone)'
                    else echo 'CLEARED-CHECK com.spd.home stopped in the background'; fi
                  fi
                else echo 'CLEARED-CHECK com.spd.home not running'; fi
            """.trimIndent()
            val out = Root.run("CLASSPATH=$apk app_process /system/bin no.carlink.TaskCloser homes ${OTHER_HOMES.joinToString(" ")}\n$check", 12)
            clearing = false
            val lines = out?.lines().orEmpty().filter { "CLEARED" in it || it.startsWith("ERROR") }
            // Bare når noe faktisk ble ryddet eller stoppet (eller feilet), så loggen ikke fylles
            if (lines.any { !it.startsWith("CLEARED-CHECK") || !it.endsWith("not running") }) lines.forEach { AppLog.i("app", "the car screen's own home screen: ${it.trim()}") }
        }.start()
    }

    /** Musestyringen skal kjøre, men tjenesten er ikke i gang (f.eks. etter en oppdatering): slå den på igjen. */
    fun healMediaListener(ctx: Context) {
        if (MediaListener.connected()) return
        val c = "${ctx.packageName}/no.carlink.MediaListener"
        Thread {
            runCatching { android.service.notification.NotificationListenerService.requestRebind(
                android.content.ComponentName(ctx, "no.carlink.MediaListener")) }
            Thread.sleep(3000)
            if (MediaListener.connected()) { AppLog.i("music", "music listener reconnected"); return@Thread }
            Root.run("cmd notification disallow_listener $c; sleep 0.3; cmd notification allow_listener $c")
            Thread.sleep(3000)
            AppLog.i("music", "music listener was not connected – re-enabled (${if (MediaListener.connected()) "ok" else "still missing"})")
        }.start()
    }

    fun healJoystick(ctx: Context) {
        val wanted = ctx.prefs().getBoolean("joyMouse", false) || JoyMouseService.homeOnly(ctx)
        if (!wanted || JoyMouseService.running()) return
        Thread {
            Thread.sleep(1500)
            if (JoyMouseService.running()) return@Thread   // koblet til mens vi ventet
            val c = JoyMouseService.COMPONENT
            val d = "$"
            // Ta den ut og inn igjen, så Android kobler den til på nytt
            Root.run("""
                cur=${d}(settings get secure enabled_accessibility_services | sed 's#$c##g; s#::#:#g; s#^:##; s#:${d}##')
                if [ -z "${d}cur" ] || [ "${d}cur" = "null" ]; then settings put secure enabled_accessibility_services $c
                else settings put secure enabled_accessibility_services "${d}cur"; sleep 0.3; settings put secure enabled_accessibility_services "${d}cur:$c"; fi
                settings put secure accessibility_enabled 1
            """.trimIndent())
            AppLog.i("joystick", "mouse service was not running – re-enabled")
        }.start()
    }
}

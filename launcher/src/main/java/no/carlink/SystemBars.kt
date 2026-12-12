package no.carlink

import android.content.Context
import android.provider.Settings

/**
 * Status- og navigasjonslinja skjult i alle apper, ikke bare i CarLink (eier, 12. desember: Maps og Android-innstillinger viste
 * statuslinja selv). Android 9 har en innebygd regel for det (`policy_control`): linjene kommer bare fram når du drar inn fra kanten
 * (med joysticken holdt nede), og forsvinner igjen av seg selv. «Always show» i menyen tar regelen bort.
 */
object SystemBars {
    private const val HIDE = "immersive.full=*"

    fun everywhere(ctx: Context) {
        val want = if (ctx.prefs().getBoolean("showBars", false)) "null" else HIDE
        val now = runCatching { Settings.Global.getString(ctx.contentResolver, "policy_control") }.getOrNull() ?: "null"
        if (now == want) { AppLog.i("app", "status and navigation bars: ${if (want == HIDE) "hidden in every app" else "shown"} (already set)"); return }
        Thread {
            // Uten «confirmed» viser Android en «sveip ned for å avslutte»-boble første gang i hver app
            Root.run("settings put global policy_control $want; settings put secure immersive_mode_confirmations confirmed")
            AppLog.i("app", if (want == HIDE) "status and navigation bars hidden in every app (drag from the edge shows them)" else "status and navigation bars shown in every app")
        }.start()
    }
}

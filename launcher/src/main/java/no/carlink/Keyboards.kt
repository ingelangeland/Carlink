package no.carlink

import android.content.Context
import android.provider.Settings
import android.view.inputmethod.InputMethodManager

/**
 * Skjermtastaturet (Settings → Screen → Display → On-screen keyboard). Valget settes med root, så det gjelder i alle apper og
 * står seg etter omstart. Uten eget valg brukes CarLinks eget tastatur (ellers Traditional T9 når det er installert).
 */
object Keyboards {
    const val T9 = "io.github.sspanak.tt9"

    data class Kb(val id: String, val label: String)

    /** Alle tastaturer som er installert (også de som ikke er slått på ennå). */
    fun installed(ctx: Context): List<Kb> = runCatching {
        val imm = ctx.getSystemService(InputMethodManager::class.java)
        imm.inputMethodList.map { Kb(it.id, it.loadLabel(ctx.packageManager).toString()) }.sortedBy { it.label.lowercase() }
    }.getOrDefault(emptyList())

    fun current(ctx: Context): String? = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)

    /** Tastaturet CarLink skal sørge for: ditt valg, ellers T9 hvis det finnes, ellers ingen (Android bestemmer). */
    fun wanted(ctx: Context): String? {
        val list = installed(ctx)
        ctx.prefs().getString("keyboard", null)?.let { id -> if (list.any { it.id == id }) return id }
        // CarLinks eget tastatur først (eier, 12. desember), ellers Traditional T9
        return list.firstOrNull { it.id == "${ctx.packageName}/no.carlink.CarLinkKeyboard" }?.id ?: list.firstOrNull { it.id.startsWith("$T9/") }?.id
    }

    fun choose(ctx: Context, id: String) { ctx.prefs().edit().putString("keyboard", id).apply(); apply(ctx) }

    /** Slå på og velg tastaturet hvis det ikke alt er valgt. */
    fun apply(ctx: Context) {
        val id = wanted(ctx) ?: return
        if (current(ctx) == id) return
        val app = ctx.applicationContext
        Thread {
            Root.run("ime enable $id >/dev/null 2>&1; ime set $id")
            val now = current(app)
            AppLog.i("app", "on-screen keyboard: ${if (now == id) "set to" else "could not set"} ${installed(app).firstOrNull { it.id == id }?.label ?: id}")
        }.start()
    }
}

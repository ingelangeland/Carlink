package no.carlink

import android.content.Context
import android.content.Intent

/**
 * Meny- og Hjem-knappen ved joysticken: ett trykk, to trykk og hold inne kan hver få en app eller en
 * CarLink-funksjon (Settings → Joystick → Car buttons). Legg på-knappen på rattet: bare to trykk og hold, for ett trykk er fast
 * (eier, 26. desember 2026, PLAN 2.45). Lagres som tekst: «recents», «app:com.foo» osv.
 */
object MenuButton {
    enum class Press(val key: String, val title: String, val default: String, val home: Boolean = false) {
        SHORT("menuShort", "Menu button – one press", "recents"),
        DOUBLE("menuDouble", "Menu button – two presses", "apps"),
        LONG("menuLong", "Menu button – hold", "settings"),
        HOME_SHORT("homeShort", "Home button – one press", "home", true),
        HOME_DOUBLE("homeDouble", "Home button – two presses", "car", true),
        HOME_LONG("homeLong", "Home button – hold", "none", true),
        HANGUP_DOUBLE("hangUpDouble", "Hang up button – two presses", WRONG),
        HANGUP_LONG("hangUpLong", "Hang up button – hold", "none"),
    }

    /** CarLink-funksjoner som kan velges (nøkkel → navn). Apper kommer i tillegg. */
    val functions = linkedMapOf(
        "none" to "Nothing",
        "back" to "Back",
        "home" to "Home screen",
        "apps" to "All apps",
        "recents" to "Open apps (switcher)",
        "music" to "Music view",
        "map" to "Google Maps",
        "settings" to "CarLink settings",
        "screenoff" to "Screen off",
        "car" to "Lexus screen (or back to CarLink)",
    )

    /** «Noe er feil» (PLAN 2.13). Bare på Legg på-knappen; JoyMouseService utfører den, for den trenger tiden og stedet fra trykket. */
    const val WRONG = "wrong"

    /** Meldingene fra telefonen (eier, 27. desember 2026). Bare på Legg på-knappen, og JoyMouseService åpner dem som telefonmenyen. */
    const val MESSAGES = "messages"
    private const val MESSAGES_NAME = "Messages"

    /** Det som kan velges for [p]. */
    fun choices(p: Press): Map<String, String> =
        if (p == Press.HANGUP_DOUBLE || p == Press.HANGUP_LONG) functions + (MESSAGES to MESSAGES_NAME) + (WRONG to WRONG_NAME) else functions
    private const val WRONG_NAME = "Something is wrong"

    fun get(ctx: Context, p: Press): String = ctx.prefs().getString(p.key, p.default) ?: p.default
    fun set(ctx: Context, p: Press, v: String) = ctx.prefs().edit().putString(p.key, v).apply()

    /**
     * Bilen sender selv «Hjem» til Android hver gang Hjem-knappen slippes. Skal ett trykk gjøre noe annet enn
     * å gå hjem, eller et av trykkene være «Back», må vakten (StartGuard) stoppe bilens eget «Hjem» – ellers
     * havner du på hjemmeskjermen før valget utføres. Med standardvalgene trengs det ikke.
     */
    fun homeBlockWanted(ctx: Context) = get(ctx, Press.HOME_SHORT) != "home" ||
        listOf(Press.HOME_SHORT, Press.HOME_DOUBLE, Press.HOME_LONG).any { get(ctx, it) == "back" }

    fun label(ctx: Context, v: String): String =
        if (v.startsWith("app:")) runCatching {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(v.removePrefix("app:"), 0)).toString()
        }.getOrDefault(v.removePrefix("app:"))
        else if (v == WRONG) WRONG_NAME else if (v == MESSAGES) MESSAGES_NAME else functions[v] ?: v

    /** Utfør valget. [svc] gir tilgang til «tilbake», «skjerm av» og bilens system. */
    fun run(ctx: Context, v: String, svc: JoyMouseService?) {
        when {
            v == "none" -> Unit
            Launch.mapPageFor(ctx, v.removePrefix("app:").takeIf { v.startsWith("app:") }, "button") -> Unit
            v.startsWith("app:") -> ctx.packageManager.getLaunchIntentForPackage(v.removePrefix("app:"))?.let {
                runCatching { ctx.startActivity(Launch.byUser(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)) }
            }
            v == "back" -> svc?.back()
            v == "screenoff" -> svc?.blackout(true)
            v == "car" -> svc?.toggleCarSystem()
            v == "map" -> Launch.maps(ctx, "button")
            else -> runCatching {
                ctx.startActivity(Intent(ctx, ReceiverActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    .putExtra("show", when (v) { "apps" -> "drawer"; "settings" -> "menu"; else -> v }))
            }
        }
    }
}

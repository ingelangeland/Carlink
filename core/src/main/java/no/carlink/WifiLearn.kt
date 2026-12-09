package no.carlink

import android.content.Context

/** Husker hva som er lært om Wi-Fi-oppstarten (reglene står i [WifiWays]). Kan slås av og nullstilles under Settings → Connection. */
object WifiLearn {
    fun on(ctx: Context) = ctx.prefs().getBoolean("wifiLearn", true)
    private fun results(ctx: Context) = WifiWays.decode(ctx.prefs().getString("wifiLearnData", "").orEmpty())
    private fun turns(ctx: Context) = ctx.prefs().getInt("wifiLearnTurns", 0)

    fun choose(ctx: Context): WifiWay = if (on(ctx)) WifiWays.choose(results(ctx), turns(ctx)) else WifiWay.CALM
    fun usual(ctx: Context): Long? = WifiWays.usual(results(ctx))

    fun done(ctx: Context, way: WifiWay, ms: Long) {
        if (!on(ctx)) return
        val r = WifiWays.add(results(ctx), way, ms)
        if (r == null) { AppLog.i("wifi", "start took ${ms / 1000} s – not counted"); return }
        ctx.prefs().edit().putString("wifiLearnData", WifiWays.encode(r)).putInt("wifiLearnTurns", turns(ctx) + 1).apply()
        AppLog.i("wifi", "learned: «${way.label}» took ${sec(ms)} · ${summary(ctx)}")
    }

    fun summary(ctx: Context): String {
        val r = results(ctx)
        if (r.isEmpty()) return "Nothing learned yet"
        val all = r.filterValues { it.isNotEmpty() }.entries.sortedBy { WifiWays.median(it.value) }
        val left = WifiWay.entries.count { r[it].orEmpty().size < 2 }
        return (if (left > 0) "still trying them out · " else "") +
            all.joinToString(" · ") { (w, l) -> "${w.label}: ${sec(WifiWays.median(l)!!)} (${l.size})" }
    }

    fun reset(ctx: Context) {
        ctx.prefs().edit().remove("wifiLearnData").remove("wifiLearnTurns").apply()
        AppLog.i("wifi", "learning reset by user")
    }

    private fun sec(ms: Long) = String.format(java.util.Locale.US, "%.1f s", ms / 1000.0)
}

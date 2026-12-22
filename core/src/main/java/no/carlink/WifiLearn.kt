package no.carlink

import android.content.Context

/** Raskt Wi-Fi-søk ved oppstart (reglene står i [WifiWays]) og hvor lang tid det tok. Kan slås av og nullstilles under Settings → Connection. */
object WifiLearn {
    fun on(ctx: Context) = ctx.prefs().getBoolean("wifiLearn", true)
    private fun results(ctx: Context) = WifiWays.decode(ctx.prefs().getString("wifiLearnData", "").orEmpty())

    fun choose(ctx: Context): WifiWay = if (on(ctx)) WifiWay.SEEN else WifiWay.CALM

    fun done(ctx: Context, way: WifiWay, ms: Long) {
        val r = WifiWays.add(results(ctx), way, ms)
        if (r == null) { AppLog.i("wifi", "start took ${ms / 1000} s – not counted"); return }
        ctx.prefs().edit().putString("wifiLearnData", WifiWays.encode(r)).apply()
        AppLog.i("wifi", "measured: «${way.label}» took ${sec(ms)} · ${summary(ctx)}")
    }

    fun summary(ctx: Context): String {
        val r = results(ctx)
        if (r.isEmpty()) return "Nothing measured yet"
        val all = r.filterValues { it.isNotEmpty() }.entries.sortedBy { WifiWays.median(it.value) }
        return all.joinToString(" · ") { (w, l) -> "${w.label}: ${sec(WifiWays.median(l)!!)} (${l.size})" }
    }

    fun reset(ctx: Context) {
        ctx.prefs().edit().remove("wifiLearnData").remove("wifiLearnTurns").apply()
        AppLog.i("wifi", "measured times reset by user")
    }

    private fun sec(ms: Long) = String.format(java.util.Locale.US, "%.1f s", ms / 1000.0)
}

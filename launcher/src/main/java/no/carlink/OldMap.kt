package no.carlink

import android.content.Context

/**
 * CarLinks eget kart (OpenStreetMap) er fjernet; Google Maps brukes i stedet (eier, 23. desember 2026).
 * Kartbildene og innstillingene det la igjen, ryddes bort én gang, i bakgrunnen.
 */
object OldMap {
    fun clean(ctx: Context) {
        val dir = java.io.File(ctx.filesDir, "osmdroid")
        val p = ctx.prefs()
        val keys = p.all.keys.filter { it.startsWith("osmdroid.") || it == "mapMode" || it == "carNightSignal" }
        if (keys.isEmpty() && !dir.exists()) return
        Thread {
            val kb = dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() } / 1024
            dir.deleteRecursively()
            p.edit().apply { keys.forEach { remove(it) } }.apply()
            AppLog.i("app", "old map removed: $kb kB of map pictures, ${keys.size} settings")
        }.start()
    }
}

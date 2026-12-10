package no.carlink

import android.app.ActivityManager
import android.util.Log

/**
 * Kjøres med root (app_process). To bruksmåter:
 *  - app-veksleren: argumentene er oppgavenumrene som skal lukkes, akkurat som Androids egen app-veksler gjør
 *    (appen forsvinner fra lista, og Android stopper den hvis den ikke holder på med noe). Skriver «REMOVED <nummer>».
 *  - «homes <pakke> <pakke>»: fjern vinduene til bilskjermens egne hjemmeskjermer. Appene er fortsatt på.
 */
object TaskCloser {
    @JvmStatic
    fun main(args: Array<String>) {
        runCatching {
            val am = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)
            val remove = am.javaClass.getMethod("removeTask", Int::class.javaPrimitiveType)
            if (args.firstOrNull() == "homes") {
                val pkgs = args.drop(1).toSet()
                val tasks = am.javaClass.getMethod("getTasks", Int::class.javaPrimitiveType).invoke(am, 50) as List<*>
                tasks.filterIsInstance<ActivityManager.RunningTaskInfo>().forEachIndexed { i, t ->
                    val base = t.baseActivity ?: return@forEachIndexed
                    if (base.packageName !in pkgs) return@forEachIndexed
                    // Androids egen app-veksler ligger i samme app: bruker du den akkurat nå, skal den få stå
                    if (i == 0 && "Recents" in (t.topActivity?.className ?: "")) return@forEachIndexed
                    @Suppress("DEPRECATION") val ok = runCatching { remove.invoke(am, t.id) == true }.getOrDefault(false)
                    println("${if (ok) "CLEARED" else "NOT-CLEARED"} ${base.flattenToShortString()}")
                }
            } else args.mapNotNull { it.toIntOrNull() }.forEach { id ->
                runCatching { if (remove.invoke(am, id) == true) println("REMOVED $id") else println("NOT-REMOVED $id") }
                    .onFailure { println("ERROR $id ${it.cause ?: it}") }
            }
        }.onFailure { Log.e("CarLinkTasks", "could not close", it); println("ERROR ${it.cause ?: it}") }
        System.exit(0)
    }
}

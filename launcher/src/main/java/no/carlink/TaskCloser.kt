package no.carlink

import android.util.Log

/**
 * Kjøres med root (app_process) når du lukker apper i app-veksleren: ber Android fjerne appens vindu, akkurat som
 * Androids egen app-veksler gjør (appen forsvinner fra lista, og Android stopper den hvis den ikke holder på med noe).
 * Argumentene er oppgavenumrene. Skriver «REMOVED <nummer>» for hver som ble fjernet.
 */
object TaskCloser {
    @JvmStatic
    fun main(args: Array<String>) {
        runCatching {
            val am = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)
            val remove = am.javaClass.getMethod("removeTask", Int::class.javaPrimitiveType)
            args.mapNotNull { it.toIntOrNull() }.forEach { id ->
                runCatching { if (remove.invoke(am, id) == true) println("REMOVED $id") else println("NOT-REMOVED $id") }
                    .onFailure { println("ERROR $id ${it.cause ?: it}") }
            }
        }.onFailure { Log.e("CarLinkTasks", "could not close", it); println("ERROR ${it.cause ?: it}") }
        System.exit(0)
    }
}

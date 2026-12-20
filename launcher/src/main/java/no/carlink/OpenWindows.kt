package no.carlink

import android.app.Dialog

/**
 * CarLinks små vinduer (menyer i CarLinks stil, spørsmål med Ja/Nei): husket her, så Hjem-knappen kan lukke dem
 * (eier, 20. desember 2026: «alle vinduer som vises lukkes når jeg trykker på Hjem»). Bare på skjermtråden.
 * Holdes svakt, så et vindu som er borte ikke blir liggende i minnet.
 */
object OpenWindows {
    private val dialogs = java.util.Collections.newSetFromMap(java.util.WeakHashMap<Dialog, Boolean>())

    fun <D : Dialog> track(d: D): D { dialogs.add(d); return d }

    fun anyShowing(): Boolean = dialogs.any { it.isShowing }

    /** Lukker alle som vises. Gir hvor mange. */
    fun closeAll(): Int {
        var n = 0
        dialogs.toList().forEach { if (it.isShowing) { runCatching { it.dismiss() }; n++ } }
        dialogs.clear()
        return n
    }
}

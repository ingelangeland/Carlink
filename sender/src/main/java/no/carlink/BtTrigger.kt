package no.carlink

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.IntentCompat

/**
 * Starter CarLink når telefonen kobles til en valgt Bluetooth-enhet (f.eks. bilens eget Bluetooth
 * eller skjermen), og ber den stoppe 2 minutter etter at alle valgte enheter er borte.
 * Android vekker appen for disse hendelsene – den ligger ikke og bruker strøm i mellomtiden.
 */
class BtTrigger : BroadcastReceiver() {

    // dev.name kan kaste SecurityException uten Bluetooth-tillatelsen: fanges av runCatching under
    @android.annotation.SuppressLint("MissingPermission")
    override fun onReceive(ctx: Context, intent: Intent) {
        val dev = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
        val p = ctx.prefs()
        if (!p.getBoolean("auto", false)) return
        if (dev.address !in triggers(ctx)) return
        when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                AppLog.init(ctx)
                ConnTimeline.start("car Bluetooth connected (${runCatching { dev.name }.getOrNull() ?: dev.address})")
                if (HotspotSignal.enabled(ctx)) HotspotSignal.send(ctx, true, "car Bluetooth")
                runCatching { start(ctx, dev.address) }
            }
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                // Bare når ingen av de valgte enhetene er tilkoblet lenger
                if (HotspotSignal.enabled(ctx) && !anyConnected(ctx, except = dev.address)) { AppLog.init(ctx); HotspotSignal.send(ctx, false, "car Bluetooth gone") }
                if (LinkService.senderRunning) runCatching { LinkService.triggerLost(ctx, dev.address) }
            }
        }
    }

    companion object {
        fun triggers(ctx: Context): Set<String> = ctx.prefs().getStringSet("triggers", emptySet()) ?: emptySet()

        fun start(ctx: Context, trigger: String) {
            val p = ctx.prefs()
            LinkService.startSender(ctx, p.getString("btAddr", null)?.ifBlank { null }, false, auto = true, trigger = trigger)
        }

        /** Ved åpning av appen: er en utløser allerede tilkoblet (f.eks. etter omstart)? Start i så fall. */
        @SuppressLint("MissingPermission")
        fun checkNow(ctx: Context) {
            if (!ctx.prefs().getBoolean("auto", false) || LinkService.senderRunning) return
            val t = triggers(ctx)
            val bonded = runCatching { ctx.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices }.getOrNull() ?: return
            bonded.firstOrNull { it.address in t && isConnected(it) }?.let { runCatching { start(ctx, it.address) } }
        }

        @SuppressLint("MissingPermission")
        private fun anyConnected(ctx: Context, except: String): Boolean {
            val t = triggers(ctx) - except
            if (t.isEmpty()) return false
            return runCatching { ctx.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices }.getOrNull().orEmpty()
                .any { it.address in t && isConnected(it) }
        }

        private fun isConnected(d: BluetoothDevice): Boolean =
            runCatching { d.javaClass.getMethod("isConnected").invoke(d) as Boolean }.getOrDefault(false)
    }
}

/** Appen er nettopp oppdatert: fortsett der den slapp (bare hvis bilens Bluetooth er tilkoblet). */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        AppLog.init(ctx)
        AppLog.i("update", "CarLink was just updated")
        BtTrigger.checkNow(ctx)
    }
}

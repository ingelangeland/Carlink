package no.carlink.navtest

import android.app.*
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle

/** Later som Google Maps: et varsel med navigasjon fra en tjeneste som lever videre når vinduet lukkes. */
class Main : Activity() {
    override fun onCreate(b: Bundle?) { super.onCreate(b); go(intent) }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); go(i) }
    private fun go(i: Intent) { i.getStringExtra("do")?.let { startForegroundService(Intent(this, Nav::class.java).putExtra("do", it)) } }
}

class Nav : Service() {
    private val h = android.os.Handler()
    override fun onBind(i: Intent?) = null
    private val nm get() = getSystemService(NotificationManager::class.java)
    private fun n(title: String?, text: String?, nav: Boolean, ongoing: Boolean) = Notification.Builder(this, "x").setSmallIcon(android.R.drawable.ic_menu_directions)
        .setContentTitle(title).setContentText(text).setOngoing(ongoing).apply { if (nav) { setCategory(Notification.CATEGORY_NAVIGATION); setSubText("5 min · 3 km · 7:33 PM ETA"); setLargeIcon(Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }) } }.build()

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        nm.createNotificationChannel(NotificationChannel("x", "Navigation", NotificationManager.IMPORTANCE_LOW))
        val route = n("300 m", "Head east", true, true)
        when (i?.getStringExtra("do")) {
            "nav" -> startForeground(1, route)
            "plain" -> startForeground(1, n("Google Maps", "Running in the background", false, true))
            "empty" -> startForeground(1, n(null, null, true, true))
            "detach" -> { startForeground(1, route); stopForeground(STOP_FOREGROUND_DETACH); nm.notify(1, n("You have arrived", "Rate the route", false, false)) }
            // vanlig kjøring: 60 oppdateringer på rad
            "burst" -> for (k in 1..60) h.postDelayed({ startForeground(1, n(if (k == 60) "300 m" else "${k * 10} m", "Head east", true, true)) }, k * 100L)
            // ny rute regnes ut / GPS borte: varselet uten merke og uten innhold i 3 s, så ruten igjen
            "blip" -> { startForeground(1, n("Rerouting", null, false, true)); h.postDelayed({ startForeground(1, n(null, null, true, true)) }, 1500); h.postDelayed({ startForeground(1, route) }, 3000) }
            "other" -> nm.notify(2, n("Downloading maps", "20 %", false, true))
            "stop" -> { startForeground(1, route); nm.cancelAll(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        }
        return START_NOT_STICKY
    }
}

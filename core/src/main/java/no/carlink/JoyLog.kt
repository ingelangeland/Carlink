package no.carlink

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import java.io.File

/** Joystick-opptak fra bilskjermen: lagres på telefonen og kan deles (f.eks. med Claude). */
object JoyLog {
    private const val NOTIF = 44

    private fun dir(ctx: Context) = File(ctx.filesDir, "joystick").apply { mkdirs() }
    private const val PHONE = "CarLink-phone-log"

    /** Siste rapport fra bilen (telefonens egen logg regnes ikke med). Hver rapport har sin egen fil. */
    private fun latest(ctx: Context) = dir(ctx).listFiles { f -> f.name.endsWith(".txt") && !f.name.startsWith(PHONE) }?.maxByOrNull { it.lastModified() }

    fun received(ctx: Context, name: String, text: String) {
        if (text.isBlank()) return
        // Logg fra skjermen: legg til telefonens egen logg, så begge sider av tilkoblingen er med i samme fil
        val full = if (name.startsWith("CarLink-log-")) text + "\n\n## Phone log (last days)\n" + AppLog.dumpAll(1_500_000) else text
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").trimStart('.').let { if (it.endsWith(".txt")) it else "$it.txt" }
        val f = File(dir(ctx), safe)
        runCatching {
            f.writeText(full)
            dir(ctx).listFiles()?.sortedByDescending { it.lastModified() }?.drop(8)?.forEach { it.delete() }
        }.onFailure { return }
        if (name.startsWith(PHONE)) return      // telefonens egen logg deles med en gang – ikke noe varsel
        val pi = PendingIntent.getActivity(ctx, safe.hashCode(), shareIntent(ctx, f), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("joy", "Joystick recording", NotificationManager.IMPORTANCE_DEFAULT))
            nm.notify(safe, NOTIF, NotificationCompat.Builder(ctx, "joy")
                .setSmallIcon(android.R.drawable.ic_menu_share)
                .setContentTitle("Report from the car")
                .setContentText("Tap to share $name with Claude")
                .setContentIntent(pi).setAutoCancel(true).build())
        }
    }

    /** «Log · 10 Dec 11:04» for siste rapport fra bilen, eller null. */
    fun latestInfo(ctx: Context): String? = latest(ctx)?.let { f ->
        val what = when { "diagnose" in f.name -> "Diagnose report"; "-log-" in f.name -> "Log"; else -> "Report" }
        "$what · " + java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale.ENGLISH).format(java.util.Date(f.lastModified()))
    }

    fun exists(ctx: Context) = latest(ctx) != null

    /** Del siste rapport fra bilen. */
    fun shareIntent(ctx: Context) = shareIntent(ctx, latest(ctx)!!)
    /** Del telefonens egen logg. */
    fun sharePhone(ctx: Context) = shareIntent(ctx, File(dir(ctx), "$PHONE.txt"))

    private fun shareIntent(ctx: Context, file: File): Intent {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri("", uri)
        return Intent.createChooser(send, "Share ${file.name}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

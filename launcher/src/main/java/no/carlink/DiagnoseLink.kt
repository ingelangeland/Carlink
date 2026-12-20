package no.carlink

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Samarbeid med «CarLink Diagnose» (egen app på bilskjermen):
 *  - CarLink kan installere/oppdatere og åpne den (Settings → Updates)
 *  - Diagnoseappen ber CarLink lagre loggen sin før den leses, og sender rapporten til telefonen
 *    gjennom CarLinks forbindelse. Bare apper signert med samme nøkkel får lov (egen tillatelse).
 * Ingenting her kjører i bakgrunnen.
 */
object DiagnoseLink {
    const val PKG = "no.carlink.diagnose"
    @Volatile var status = ""

    fun installedVersion(ctx: Context): Long? = runCatching {
        val p = ctx.packageManager.getPackageInfo(PKG, 0)
        if (android.os.Build.VERSION.SDK_INT >= 28) p.longVersionCode else @Suppress("DEPRECATION") p.versionCode.toLong()
    }.getOrNull()

    fun open(ctx: Context): Boolean {
        val i = ctx.packageManager.getLaunchIntentForPackage(PKG) ?: return false
        return runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
    }

    /** Laster ned diagnoseappen fra samme sted som CarLink og installerer den med root. Kjøres i en egen tråd. */
    fun installOrUpdate(ctx: Context): Boolean = runCatching {
        status = "Checking …"
        // Samme versjonslinje som CarLink (Settings → Updates → Version line)
        val base = UpdateLine.base(Updater.line(ctx))
        val j = JSONObject(get(base + "version.json").decodeToString())
        val latest = j.getLong("versionCode")
        val have = installedVersion(ctx)
        if (have != null) {
            val haveName = runCatching { ctx.packageManager.getPackageInfo(PKG, 0).versionName }.getOrNull()
            when (UpdateLine.offer(latest, j.optString("versionName"), have, haveName)) {
                UpdateLine.Offer.NONE -> { status = "Up to date"; return true }
                UpdateLine.Offer.TOO_OLD -> { status = "The chosen version line has no newer build yet"; return true }
                else -> {}
            }
        }
        status = "Downloading …"
        val f = File(ctx.cacheDir, "diagnose.apk")
        f.writeBytes(get(base + "CarLink-Diagnose.apk"))
        // Første installasjon: Android sjekker ingen signatur da (ved oppdatering gjør Android det selv),
        // så vi sjekker at filen er signert med CarLinks nøkkel før den installeres med root
        if (have == null) {
            val signer = signer(ctx, f)
            if (signer != CARLINK_CERT) {
                f.delete()
                status = "Not installed: the download isn't signed with CarLink's key"
                AppLog.w("update", "CarLink Diagnose not installed – unexpected signer ${signer ?: "(unreadable)"}")
                return false
            }
        }
        status = "Installing …"
        val out = Root.run("cp '${f.absolutePath}' /data/local/tmp/carlink-diagnose.apk && chmod 644 /data/local/tmp/carlink-diagnose.apk && " +
            "pm install -r /data/local/tmp/carlink-diagnose.apk; rm -f /data/local/tmp/carlink-diagnose.apk", 120).orEmpty()
        f.delete()
        val ok = out.contains("Success")
        status = if (ok) "Installed" else "Install failed: ${out.trim().lines().lastOrNull() ?: "no root"}"
        AppLog.i("update", "CarLink Diagnose: $status")
        ok
    }.getOrElse { status = "Failed: ${it.message ?: it.javaClass.simpleName}"; false }

    /** SHA-256 av sertifikatet CarLink-appene signeres med (den hemmelige nøkkelen, se signing/README.md). */
    private const val CARLINK_CERT = "530e00b3d825ea2bd53ab2f48d77489c838364656c29eb8d7399bb40361935ce"

    /** Hvem en nedlastet APK-fil er signert av nå (SHA-256 av sertifikatet), eller null hvis det ikke kan leses. */
    private fun signer(ctx: Context, f: File): String? = runCatching {
        if (android.os.Build.VERSION.SDK_INT < 28) return null
        val info = ctx.packageManager.getPackageArchiveInfo(f.absolutePath, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
        val cert = info?.signingInfo?.apkContentsSigners?.singleOrNull() ?: return null
        java.security.MessageDigest.getInstance("SHA-256").digest(cert.toByteArray()).joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun get(url: String): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "CarLink-updater")
        if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
        return c.inputStream.use { it.readBytes() }
    }
}

/** Tar imot fra diagnoseappen: «lagre nå» og «send rapporten til telefonen». */
class DiagnoseReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        when (i.action) {
            "no.carlink.action.SAVE_STATE" -> {
                runCatching { AppLog.saveNow() }
                runCatching { JoyMouseService.instance?.learn?.save() }
                resultData = "saved"
            }
            "no.carlink.action.SEND_REPORT" -> {
                val name = i.getStringExtra("name") ?: "CarLink-diagnose.txt"
                val text = i.getStringExtra("text").orEmpty()
                AppLog.i("app", "diagnose report sent ($name, ${text.length / 1024} kB)")
                val sent = Hub.send(JSONObject().put("t", "joylog").put("name", name).put("text", text))
                resultData = if (sent) "sent" else "offline"
            }
        }
    }
}

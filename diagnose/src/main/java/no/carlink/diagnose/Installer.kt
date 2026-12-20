package no.carlink.diagnose

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Oppdaterer diagnoseappen selv, og kan installere CarLink på nytt (de to kan redde hverandre).
 * Lastes ned fra samme sted som CarLink og installeres med root.
 */
object Installer {
    /**
     * Samme versjonslinje som denne diagnoseappen hører til (CarLink installerer den fra linja som er valgt der):
     * 2.x henter fra utgivelsen «siste-2», alt annet fra «siste» (se UpdateLine i CarLink).
     */
    @Volatile private var BASE = "https://github.com/ingelangeland/Carlink/releases/download/siste/"
    private fun line(ctx: Context) {
        val name = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty()
        BASE = "https://github.com/ingelangeland/Carlink/releases/download/" + (if (name.trim().substringBefore('.') == "2") "siste-2" else "siste") + "/"
    }

    fun version(ctx: Context, pkg: String): Long? = runCatching {
        val p = ctx.packageManager.getPackageInfo(pkg, 0)
        if (android.os.Build.VERSION.SDK_INT >= 28) p.longVersionCode else @Suppress("DEPRECATION") p.versionCode.toLong()
    }.getOrNull()

    fun latest(ctx: Context): Long? = runCatching { line(ctx); JSONObject(get(BASE + "version.json").decodeToString()).getLong("versionCode") }.getOrNull()

    /** Last ned [apk] og installer den. Gir en kort tekst om hvordan det gikk. */
    fun install(ctx: Context, apk: String, status: (String) -> Unit): String = runCatching {
        line(ctx)
        status("Downloading $apk …")
        val f = File(ctx.cacheDir, "install.apk")
        f.writeBytes(get(BASE + apk))
        // Første installasjon (appen finnes ikke): sjekk at filen er signert med CarLinks nøkkel.
        // Ved oppdatering sjekker Android signaturen selv.
        val pkg = runCatching { ctx.packageManager.getPackageArchiveInfo(f.absolutePath, 0)?.packageName }.getOrNull()
        if (pkg != null && version(ctx, pkg) == null && signer(ctx, f) != CARLINK_CERT) {
            f.delete(); return@runCatching "Not installed: the download isn't signed with CarLink's key"
        }
        status("Installing …")
        val tmp = "/data/local/tmp/carlink-install.apk"
        val out = Sh.run("cp '${f.absolutePath}' $tmp && chmod 644 $tmp && pm install -r $tmp; rm -f $tmp", 150)
        f.delete()
        if (out.contains("Success")) "Installed" else "Install failed: ${out.trim().lines().lastOrNull() ?: "?"}"
    }.getOrElse { "Failed: ${it.message ?: it.javaClass.simpleName}" }

    /** SHA-256 av sertifikatet CarLink-appene signeres med (den hemmelige nøkkelen). */
    private const val CARLINK_CERT = "530e00b3d825ea2bd53ab2f48d77489c838364656c29eb8d7399bb40361935ce"

    private fun signer(ctx: Context, f: File): String? = runCatching {
        if (android.os.Build.VERSION.SDK_INT < 28) return null
        val info = ctx.packageManager.getPackageArchiveInfo(f.absolutePath, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
        val cert = info?.signingInfo?.apkContentsSigners?.singleOrNull() ?: return null
        java.security.MessageDigest.getInstance("SHA-256").digest(cert.toByteArray()).joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun get(url: String): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "CarLink-diagnose")
        if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
        return c.inputStream.use { it.readBytes() }
    }
}

package no.carlink

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Appens eget ikon i varslene på bilskjermen (eier, 20. desember 2026: «slik som Finn, i stedet for bare en bokstav»). 3.2.0.
 *
 * Telefonen sender ikonet (det fargede fra telefonens hjemmeskjerm, 96×96, PNG) som en egen melding «appicon» første gang en app
 * gir et varsel i en tilkobling – før selve varselet, så det står klart. Skjermen lagrer det i `files/appicons/` og viser det;
 * uten ikon vises bokstaven som før. En ny meldingstype og en ny mappe: 2.x overser begge (TESTING.md §1).
 */
object AppIcons {
    const val PX = 96
    /** Et ikon på 96×96 er noen få kB; større enn dette tas ikke imot. */
    const val MAX_BYTES = 48_000
    private val PKG = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")

    /** Et vanlig Android-pakkenavn (brukes som filnavn: ingen skråstreker, ingen «..»). */
    fun validPkg(p: String) = p.length in 3..150 && PKG.matches(p)

    // ---------------------------------------------------------------- telefonen

    private val sent = HashSet<String>()

    /** Send appens ikon til skjermen, én gang per app per tilkobling. */
    fun sendOnce(ctx: Context, pkg: String) {
        if (!validPkg(pkg)) return
        synchronized(sent) { if (!sent.add(pkg)) return }
        val png = runCatching {
            val d = ctx.packageManager.getApplicationIcon(pkg)
            val b = Bitmap.createBitmap(PX, PX, Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, PX, PX); d.draw(Canvas(b))
            ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it); b.recycle() }.toByteArray()
        }.logFail("phone: app icon for $pkg").getOrNull() ?: return
        if (png.size > MAX_BYTES) return
        Hub.send(JSONObject().put("t", "appicon").put("p", pkg).put("png", Base64.encodeToString(png, Base64.NO_WRAP)))
    }

    /** Tilkoblingen er slutt: neste gang sendes ikonene på nytt (skjermen kan ha blitt nullstilt). */
    fun ended() = synchronized(sent) { sent.clear() }

    // ---------------------------------------------------------------- skjermen

    private val mem = HashMap<String, Bitmap?>()

    private fun file(ctx: Context, pkg: String) = File(ctx.filesDir, "appicons/$pkg.png")

    /** Et ikon fra telefonen: sjekk det, lagre det og ha det klart. */
    fun received(ctx: Context, o: JSONObject) {
        val pkg = o.optString("p")
        if (!validPkg(pkg)) return
        val bytes = runCatching { Base64.decode(o.optString("png"), Base64.NO_WRAP) }.getOrNull() ?: return
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) return
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return
        if (bmp.width > 256 || bmp.height > 256) { bmp.recycle(); return }
        runCatching { file(ctx, pkg).apply { parentFile?.mkdirs() }.writeBytes(bytes) }.logFail("phone: saving app icon")
        val first = synchronized(mem) { (mem[pkg] == null).also { mem[pkg] = bmp } }
        if (first) AppLog.i("phone", "app icon from the phone: $pkg")
    }

    /** Ikonet for appen, eller null (da vises bokstaven). Leser fra minnet, ellers fra fila (én gang). */
    fun get(ctx: Context, pkg: String): Bitmap? {
        if (!validPkg(pkg)) return null
        synchronized(mem) { if (mem.containsKey(pkg)) return mem[pkg] }
        val f = file(ctx, pkg)
        val b = if (f.exists()) runCatching { BitmapFactory.decodeFile(f.path) }.getOrNull() else null
        synchronized(mem) { if (b != null || !mem.containsKey(pkg)) mem[pkg] = b }
        return b
    }
}

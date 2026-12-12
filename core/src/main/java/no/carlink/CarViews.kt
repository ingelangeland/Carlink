package no.carlink

import android.content.Context
import android.graphics.BitmapFactory
import java.io.File

/**
 * Egne bilder av bilen til dørvarselet (fra siden og bakfra), sendt fra telefonen med «Del → Send to car».
 * De ligger bare på bilskjermen – aldri i appen på GitHub (bildene kan være andres, f.eks. pressebilder).
 */
object CarViews {
    const val SIDE = "side"; const val REAR = "rear"
    private fun dir(ctx: Context) = File(ctx.filesDir, "carviews")
    fun file(ctx: Context, which: String) = File(dir(ctx), "$which.png")
    fun has(ctx: Context) = file(ctx, SIDE).exists() && file(ctx, REAR).exists()

    /** Filnavnet avgjør hvilket bilde det er: «bak»/«rear»/«back» = bakfra, ellers fra siden. */
    fun which(name: String) = if (Regex("bak|rear|back", RegexOption.IGNORE_CASE).containsMatchIn(name)) REAR else SIDE

    /** Lagrer bildet hvis det er et ordentlig bilde. Gir en kort beskrivelse til loggen. */
    fun save(ctx: Context, which: String, bytes: ByteArray): Boolean {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth < 50 || o.outHeight < 50 || (which != SIDE && which != REAR)) { AppLog.w("app", "car picture not saved (not a picture)"); return false }
        dir(ctx).mkdirs()
        val f = file(ctx, which)
        val tmp = File(f.path + ".tmp"); tmp.writeBytes(bytes); tmp.renameTo(f)
        AppLog.i("app", "car picture saved ($which, ${o.outWidth}×${o.outHeight})")
        return true
    }

    fun clear(ctx: Context) { dir(ctx).deleteRecursively(); AppLog.i("app", "car pictures deleted") }
}

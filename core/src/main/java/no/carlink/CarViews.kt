package no.carlink

import android.content.Context
import android.graphics.BitmapFactory
import java.io.File
import java.util.Calendar

/**
 * Egne bilder av bilen til dørvarselet, sendt fra telefonen med «Del → Send to car». De ligger bare på bilskjermen –
 * aldri i appen på GitHub (bildene kan være andres, f.eks. pressebilder).
 *
 * Filnavnet avgjør hva bildet er: «vinter»/«winter» eller «sommer»/«summer» = bilen skrått forfra, og med «bak» skrått bakfra.
 * Uten årstid: fra siden (og «bak» = rett bakfra). Sommerbildene brukes april–september, vinterbildene ellers.
 */
object CarViews {
    const val SIDE = "side"; const val REAR = "rear"
    const val WINTER_FRONT = "winter-front"; const val WINTER_REAR = "winter-rear"
    const val SUMMER_FRONT = "summer-front"; const val SUMMER_REAR = "summer-rear"
    private val ALL = listOf(SIDE, REAR, WINTER_FRONT, WINTER_REAR, SUMMER_FRONT, SUMMER_REAR)
    private val CODES = listOf("F", "R", "B", "FR", "FB", "RB", "FRB")
    private fun valid(which: String) = which in ALL || Regex("open-(winter|summer)-(F|R|B|FR|FB|RB|FRB)").matches(which)

    // ---- Bilder med det som er åpent (fordør F, bakdør R, bagasjeluke B), sett fra førersiden; speilvendes for høyre side

    private fun summerNow(month: Int = Calendar.getInstance().get(Calendar.MONTH)) = month in Calendar.APRIL..Calendar.SEPTEMBER

    fun hasOpen(ctx: Context) = dir(ctx).list().orEmpty().any { it.startsWith("open-") }

    /**
     * Bildet som viser [code] åpent: årstidens, ellers den andre årstidens. Finnes ikke akkurat det, det minste bildet som også
     * viser mer åpent (teksten sier hva som faktisk er åpent). null = ingen bilder passer.
     */
    fun openPicture(ctx: Context, code: String): String? {
        val seasons = if (summerNow()) listOf("summer", "winter") else listOf("winter", "summer")
        for (s in seasons) path(ctx, "open-$s-$code")?.let { return it }
        val bigger = CODES.filter { c -> c != code && code.all { it in c } }.sortedBy { it.length }
        for (s in seasons) for (c in bigger) path(ctx, "open-$s-$c")?.let { return it }
        return null
    }

    private fun dir(ctx: Context) = File(ctx.filesDir, "carviews")
    fun file(ctx: Context, which: String) = File(dir(ctx), "$which.img")
    private fun legacy(ctx: Context, which: String) = File(dir(ctx), "$which.png")
    private fun exists(ctx: Context, which: String) = file(ctx, which).exists() || legacy(ctx, which).exists()
    fun path(ctx: Context, which: String): String? = listOf(file(ctx, which), legacy(ctx, which)).firstOrNull { it.exists() }?.path

    /** Et par bilder: forfra/fra siden, og bakfra. [angled] = skrå bilder (årstidsbildene). */
    data class Pair(val front: String, val rear: String, val angled: Boolean)

    /** Bildene som skal brukes nå: årstidens, ellers den andre årstidens, ellers bildene fra siden. */
    fun current(ctx: Context, month: Int = Calendar.getInstance().get(Calendar.MONTH)): Pair? {
        val summer = month in Calendar.APRIL..Calendar.SEPTEMBER
        val sets = listOf(Pair(SUMMER_FRONT, SUMMER_REAR, true), Pair(WINTER_FRONT, WINTER_REAR, true)).let { if (summer) it else it.reversed() } +
            Pair(SIDE, REAR, false)
        return sets.firstOrNull { exists(ctx, it.front) && exists(ctx, it.rear) }
    }

    fun has(ctx: Context) = current(ctx) != null

    fun which(name: String): String {
        // Bilde med noe åpent: «fordor», «bakdor», «bagasje» eller «alt» i navnet
        val n = name.lowercase()
        val f = "fordor" in n || "fordør" in n; val r = "bakdor" in n || "bakdør" in n; val b = "bagasje" in n || "boot" in n || "trunk" in n
        if ("-alt" in n || f || r || b) {
            val season = if (Regex("sommer|summer").containsMatchIn(n)) "summer" else "winter"
            val code = if ("-alt" in n) "FRB" else (if (f) "F" else "") + (if (r) "R" else "") + (if (b) "B" else "")
            return "open-$season-$code"
        }
        val rear = Regex("bak|rear|back", RegexOption.IGNORE_CASE).containsMatchIn(name)
        return when {
            Regex("sommer|summer", RegexOption.IGNORE_CASE).containsMatchIn(name) -> if (rear) SUMMER_REAR else SUMMER_FRONT
            Regex("vinter|winter", RegexOption.IGNORE_CASE).containsMatchIn(name) -> if (rear) WINTER_REAR else WINTER_FRONT
            else -> if (rear) REAR else SIDE
        }
    }

    /** Til telefonen: hva bildet ble lagret som. */
    fun label(which: String) = if (which.startsWith("open-")) {
        val p = which.split('-'); val c = p.getOrElse(2) { "" }
        (if (p.getOrNull(1) == "summer") "summer" else "winter") + ", open: " +
            listOfNotNull("front door".takeIf { 'F' in c }, "rear door".takeIf { 'R' in c }, "boot".takeIf { 'B' in c }).joinToString(" + ")
    } else when (which) {
        SUMMER_FRONT -> "summer, from the front"; SUMMER_REAR -> "summer, from behind"
        WINTER_FRONT -> "winter, from the front"; WINTER_REAR -> "winter, from behind"
        REAR -> "from behind"; else -> "from the side"
    }

    /** Lagrer bildet (PNG eller WebP) hvis det er et ordentlig bilde. */
    fun save(ctx: Context, which: String, bytes: ByteArray): Boolean {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth < 50 || o.outHeight < 50 || !valid(which)) { AppLog.w("app", "car picture not saved (not a picture)"); return false }
        dir(ctx).mkdirs()
        legacy(ctx, which).delete()
        val f = file(ctx, which)
        val tmp = File(f.path + ".tmp"); tmp.writeBytes(bytes); tmp.renameTo(f)
        AppLog.i("app", "car picture saved (${label(which)}, ${o.outWidth}×${o.outHeight})")
        return true
    }

    fun clear(ctx: Context) { dir(ctx).deleteRecursively(); AppLog.i("app", "car pictures deleted") }
}

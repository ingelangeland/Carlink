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
    /** Oppstartsbildet (hele skjermen i 2 s når bilen slås på), «oppstart»/«startup» i navnet. */
    const val STARTUP = "startup"
    /** Utseendet Showroom: bilen under kategoriene i menyen («meny»/«menu» i navnet), og logoen på hjemmeskjermen («logo»). */
    const val MENU = "menu-car"; const val LOGO = "logo"
    private val ALL = listOf(SIDE, REAR, WINTER_FRONT, WINTER_REAR, SUMMER_FRONT, SUMMER_REAR, STARTUP, MENU, LOGO)
    private val CODES = listOf("F", "R", "B", "FR", "FB", "RB", "FRB")
    private fun valid(which: String) = which in ALL || Regex("open-(winter|summer)-(F|R|B|FR|FB|RB|FRB)(-right)?").matches(which) ||
        which.removePrefix("top-") in TOP_CODES

    // ---- Bilen sett ovenfra og bakfra, når det er åpne dører på begge sider (eier, 13. desember): ett bilde viser alt,
    //      så varselet ikke veksler mellom to bilder. Ett sett for hele året. LF/LR = venstre for/bak, RF/RR = høyre, B = bagasjeluke.

    private val TOP_TOKENS = listOf("LF", "LR", "RF", "RR", "B")
    /** De 18 kombinasjonene: minst én dør åpen på hver side, med eller uten bagasjeluka. */
    val TOP_CODES: List<String> = buildList {
        for (l in listOf("LF", "LR", "LF-LR")) for (r in listOf("RF", "RR", "RF-RR")) for (b in listOf("", "-B")) add("$l-$r$b")
    }

    fun hasTop(ctx: Context) = dir(ctx).list().orEmpty().any { it.startsWith("top-") }

    /**
     * Bildet ovenfra med akkurat dette åpent. Finnes ikke det, det minste som viser mer åpent (teksten sier hva som faktisk er åpent).
     * null = det er ikke åpent på begge sider, eller ingen bilder passer.
     */
    fun topPicture(ctx: Context, lf: Boolean, lr: Boolean, rf: Boolean, rr: Boolean, boot: Boolean): String? {
        if (!(lf || lr) || !(rf || rr)) return null
        val want = listOfNotNull("LF".takeIf { lf }, "LR".takeIf { lr }, "RF".takeIf { rf }, "RR".takeIf { rr }, "B".takeIf { boot })
        path(ctx, "top-" + want.joinToString("-"))?.let { return it }
        return TOP_CODES.map { it.split('-') }.filter { c -> c.size > want.size && want.all { it in c } }.sortedBy { it.size }
            .firstNotNullOfOrNull { path(ctx, "top-" + it.joinToString("-")) }
    }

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

    /**
     * Eget bilde av høyre side (eier, 20. desember 2026: høyre fordør viste rattet og førerens dørpanel når venstrebildet ble
     * speilvendt). Bare akkurat det som er åpent, årstidens først. null = ingen slik – da brukes det speilvendte venstrebildet som før.
     */
    fun openPictureRight(ctx: Context, code: String): String? {
        val seasons = if (summerNow()) listOf("summer", "winter") else listOf("winter", "summer")
        return seasons.firstNotNullOfOrNull { path(ctx, "open-$it-$code-right") }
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
        if ("oppstart" in n || "startup" in n || "splash" in n) return STARTUP
        if (Regex("(^|[-_ ])(meny|menu)([-_ .]|$)").containsMatchIn(n)) return MENU
        if (Regex("(^|[-_ ])logo([-_ .]|$)").containsMatchIn(n)) return LOGO
        // Ovenfra: «topp» i navnet og hva som er åpent, f.eks. carlink-topp-LF-RR-B.jpg
        if ("topp" in n || Regex("(^|[-_ ])top([-_ ])").containsMatchIn(n)) {
            val tokens = n.substringBeforeLast('.').split('-', '_', ' ').map { it.uppercase() }.toSet()
            return "top-" + TOP_TOKENS.filter { it in tokens }.joinToString("-")
        }
        val f = "fordor" in n || "fordør" in n; val r = "bakdor" in n || "bakdør" in n; val b = "bagasje" in n || "boot" in n || "trunk" in n
        if ("-alt" in n || f || r || b) {
            val season = if (Regex("sommer|summer").containsMatchIn(n)) "summer" else "winter"
            val code = if ("-alt" in n) "FRB" else (if (f) "F" else "") + (if (r) "R" else "") + (if (b) "B" else "")
            // «hoyre»/«høyre»/«right» i navnet: bildet av høyre side (brukes i stedet for å speilvende venstrebildet)
            val right = Regex("h[oø]yre|right").containsMatchIn(n)
            return "open-$season-$code" + if (right) "-right" else ""
        }
        val rear = Regex("bak|rear|back", RegexOption.IGNORE_CASE).containsMatchIn(name)
        return when {
            Regex("sommer|summer", RegexOption.IGNORE_CASE).containsMatchIn(name) -> if (rear) SUMMER_REAR else SUMMER_FRONT
            Regex("vinter|winter", RegexOption.IGNORE_CASE).containsMatchIn(name) -> if (rear) WINTER_REAR else WINTER_FRONT
            else -> if (rear) REAR else SIDE
        }
    }

    /** Til telefonen: hva bildet ble lagret som. */
    fun label(which: String) = if (which.startsWith("top-")) {
        val c = which.removePrefix("top-").split('-')
        "from above, open: " + listOfNotNull("left front door".takeIf { "LF" in c }, "left rear door".takeIf { "LR" in c },
            "right front door".takeIf { "RF" in c }, "right rear door".takeIf { "RR" in c }, "boot".takeIf { "B" in c }).joinToString(" + ")
    } else if (which.startsWith("open-")) {
        val p = which.split('-'); val c = p.getOrElse(2) { "" }
        (if (p.getOrNull(1) == "summer") "summer" else "winter") + ", open: " +
            listOfNotNull("front door".takeIf { 'F' in c }, "rear door".takeIf { 'R' in c }, "boot".takeIf { 'B' in c }).joinToString(" + ") +
            if (p.getOrNull(3) == "right") " (right side)" else ""
    } else when (which) {
        SUMMER_FRONT -> "summer, from the front"; SUMMER_REAR -> "summer, from behind"
        WINTER_FRONT -> "winter, from the front"; WINTER_REAR -> "winter, from behind"
        REAR -> "from behind"; STARTUP -> "start picture"
        MENU -> "the car in the menu"; LOGO -> "the logo"; else -> "from the side"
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
        changed.value++
        return true
    }

    /** Teller opp når bildene endres, så logoen på hjemmeskjermen kommer med en gang den er sendt. */
    val changed = kotlinx.coroutines.flow.MutableStateFlow(0)

    fun clear(ctx: Context) { dir(ctx).deleteRecursively(); changed.value++; AppLog.i("app", "car pictures deleted") }
}

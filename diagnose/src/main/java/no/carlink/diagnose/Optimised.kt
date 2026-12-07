package no.carlink.diagnose

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * «Fully optimised»: funksjoner som er optimalisert så langt det er fornuftig. Listen føres i
 * OPTIMIZED.md i CarLink-prosjektet på GitHub (begge Claude-samtalene oppdaterer den) og hentes
 * herfra når fanen åpnes; siste versjon huskes, så den vises også uten nett.
 * En funksjon står her til eierens opplevelse sier noe annet – da tas den ut og optimaliseres videre.
 */
class Optimised(ctx: Context) : Section(ctx, "Fully optimised") {
    private val url = "https://raw.githubusercontent.com/ingelangeland/Carlink/main/OPTIMIZED.md"
    private val cache get() = File(ctx.filesDir, "optimised.md")

    data class D(val items: List<Pair<String, String>>, val fetched: Boolean)

    override fun collect(): Any {
        val text = runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8_000; c.readTimeout = 10_000
            c.setRequestProperty("User-Agent", "CarLink-diagnose")
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            c.inputStream.bufferedReader().use { it.readText() }.also { cache.writeText(it) }
        }.getOrNull()
        val body = text ?: runCatching { cache.readText() }.getOrNull().orEmpty()
        return D(parse(body), text != null)
    }

    /** Punktene under «## Fully optimised»: «- **Navn** – forklaring». */
    private fun parse(md: String): List<Pair<String, String>> {
        val section = md.substringAfter("## Fully optimised", "").substringBefore("\n## ")
        return section.lines().map { it.trim() }.filter { it.startsWith("- ") && !it.contains("(nothing yet)") }.map { line ->
            val t = line.removePrefix("- ")
            val name = Regex("""\*\*(.+?)\*\*""").find(t)?.groupValues?.get(1) ?: t.substringBefore(" – ")
            val rest = t.replace(Regex("""\*\*(.+?)\*\*"""), "").trim().removePrefix("–").removePrefix("-").trim()
            name to rest
        }
    }

    override fun render(d: Any) {
        d as D
        if (!d.fetched) body.add(ctx.label("No internet – showing the last list I fetched", 14f, C.WARN), top = 8.dp)
        if (d.items.isEmpty()) {
            cardOf("Nothing yet", "When a CarLink function has been tuned as far as it makes sense – without losing stability, speed or smoothness on the screen – it is listed here. It stays here until you notice something that isn't right." to C.DIM)
            return
        }
        d.items.forEach { (name, why) -> cardOf(name, why.ifBlank { "Optimised" } to C.DIM) }
    }

    override fun report(d: Any): String {
        d as D
        return if (d.items.isEmpty()) "Nothing marked as fully optimised yet" else d.items.joinToString("\n") { "- ${it.first}: ${it.second}" }
    }
}

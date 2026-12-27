package no.carlink

import java.net.URI
import java.net.URLDecoder

/**
 * Korte delingslenker fra Google Maps på telefonen (maps.app.goo.gl/…). Google Maps på skjermen tar dem ikke selv: Googles tjenester gjør det, og de åpner Maps
 * i hele skjermen (27. desember 2026 17:10:33). CarLink finner derfor den egentlige adressen først. Rene regler uten nett, så de kan testes.
 */
object MapShareLink {
    const val MAX_HOPS = 5
    private const val MAX_LENGTH = 8000

    private fun uri(url: String) = runCatching { URI(url.trim()) }.getOrNull()

    /** Må lenken følges før Google Maps kan få den? */
    fun short(url: String): Boolean {
        val u = uri(url) ?: return false
        val path = u.rawPath.orEmpty()
        if (u.scheme?.lowercase() !in setOf("http", "https") || path.length < 2) return false
        return when (u.host?.lowercase()) { "maps.app.goo.gl" -> true; "goo.gl" -> path.startsWith("/maps/"); else -> false }
    }

    /** Alltid kryptert. */
    fun secure(url: String): String = url.trim().replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")

    sealed interface Next {
        /** Ferdig: denne kan Google Maps få. */
        data class Done(val url: String) : Next
        /** En kort lenke til: følg den også. */
        data class Follow(val url: String) : Next
        data object Dead : Next
    }

    /** Svaret pekte videre til [location]. Bare Googles egne kartadresser godtas, også inne i samtykkesiden (consent.google.com?continue=…). */
    fun next(location: String?): Next {
        if (location.isNullOrBlank() || location.length > MAX_LENGTH) return Next.Dead
        if (short(location)) return Next.Follow(secure(location))
        if (maps(location)) return Next.Done(secure(location))
        if (host(location)?.startsWith("consent.google.") == true) {
            val inner = Regex("[?&]continue=([^&#]+)").find(location)?.groupValues?.get(1)?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }
            if (inner != null && maps(inner)) return Next.Done(secure(inner))
            if (inner != null && short(inner)) return Next.Follow(secure(inner))
        }
        return Next.Dead
    }

    // Med regex, ikke URI: Google skriver tegn i adressene sine som URI ikke godtar
    private val PARTS = Regex("""^https?://([^/?#:@\\\s]+)(/[^?#\s]*)?""", RegexOption.IGNORE_CASE)
    private fun host(url: String) = PARTS.find(url.trim())?.groupValues?.get(1)?.lowercase()
    private val GOOGLE = Regex("""(www\.|maps\.)?google\.(com|[a-z]{2}|co\.[a-z]{2}|com\.[a-z]{2})""")
    private fun maps(url: String): Boolean {
        val h = host(url) ?: return false
        if (!GOOGLE.matches(h)) return false
        val path = PARTS.find(url.trim())?.groupValues?.get(2).orEmpty()
        return h.startsWith("maps.") || path == "/maps" || path.startsWith("/maps/")
    }
}

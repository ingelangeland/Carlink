package no.carlink

import java.net.URLDecoder

/**
 * Korte delingslenker fra Google Maps på telefonen (maps.app.goo.gl/…). Google Maps på skjermen tar dem ikke selv: Googles tjenester gjør det, og de åpner Maps
 * i hele skjermen (27. desember 2026 17:10:33). CarLink finner derfor den egentlige adressen først. Rene regler uten nett, så de kan testes.
 */
object MapShareLink {
    const val MAX_HOPS = 5
    private const val MAX_LENGTH = 8000

    // Det som kan stå i en kort lenke. Et punktum, en parentes eller et anførselstegn etter lenken i teksten hører ikke med: Google svarer da 400 (prøvd 27. desember)
    private val SHORT = Regex("""^https?://(maps\.app\.goo\.gl/[A-Za-z0-9_-]+|goo\.gl/maps/[A-Za-z0-9_-]+)/?(\?[A-Za-z0-9_=&%-]*)?""", RegexOption.IGNORE_CASE)

    /** Må lenken følges før Google Maps kan få den? */
    fun short(url: String): Boolean = clean(url) != null
    /** Bare lenken selv, alltid kryptert. null = ikke en kort lenke. */
    fun clean(url: String): String? = SHORT.find(url.trim())?.value?.let { secure(it) }

    /** Alltid kryptert. */
    fun secure(url: String): String = url.trim().replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")

    sealed interface Next {
        /** Ferdig: denne kan Google Maps få. */
        data class Done(val url: String) : Next
        /** En kort lenke til: følg den også. */
        data class Follow(val url: String) : Next
        /** [why] til loggen, aldri med adresse. */
        data class Dead(val why: String) : Next
    }

    /** Svaret pekte videre til [location]. Bare Googles egne kartadresser godtas, også inne i samtykkesiden (consent.google.com?continue=…). */
    fun next(location: String?): Next {
        if (location.isNullOrBlank()) return Next.Dead("no Location")
        if (location.length > MAX_LENGTH) return Next.Dead("Location too long (${location.length})")
        clean(location)?.let { return Next.Follow(it) }
        if (maps(location)) return Next.Done(secure(location))
        if (host(location)?.startsWith("consent.google.") == true) {
            val inner = Regex("[?&]continue=([^&#]+)").find(location)?.groupValues?.get(1)?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }
            if (inner != null && maps(inner)) return Next.Done(secure(inner))
            inner?.let { clean(it) }?.let { return Next.Follow(it) }
            return Next.Dead("consent page without a map address")
        }
        val h = host(location) ?: return Next.Dead("not a web address")
        return Next.Dead(if (GOOGLE.matches(h) || h.endsWith(".google.com")) "a Google page that is not a map" else "unknown host")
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

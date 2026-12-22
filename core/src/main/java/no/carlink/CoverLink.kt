package no.carlink

/** Lenken til et cover hos Google, i den størrelsen som trengs. YouTube Music sender 60×60 («=w60-h60-l90-rj», målt 22. desember 2026). */
object CoverLink {
    private val HOST = Regex("""^https://([a-z0-9-]+\.)*(googleusercontent\.com|ggpht\.com|ytimg\.com)/""")
    private val SIZE = Regex("""=w\d+-h\d+""")

    /** null = ikke en lenke CarLink henter bilder fra. */
    fun sized(url: String?, px: Int): String? = url?.takeIf { HOST.containsMatchIn(it) }?.replace(SIZE, "=w$px-h$px")
}

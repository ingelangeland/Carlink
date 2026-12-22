package no.carlink

/** Lenker til spillelister og album i YouTube Music. Rene regler uten Android, så de kan testes. */
object PlaylistLink {
    private val LINK = Regex("""https?://(?:music\.|www\.|m\.)?(?:youtube\.com|youtu\.be)/\S+""", RegexOption.IGNORE_CASE)
    private val LIST = Regex("""[?&]list=([A-Za-z0-9_-]{2,100})(?=[&#\s]|$)""")
    private val BROWSE = Regex("""/browse/VL([A-Za-z0-9_-]{2,100})""")

    /** Id-en til spillelista i en delt tekst, eller null hvis teksten ikke har noen (f.eks. et sted i Google Maps). */
    fun id(text: String): String? {
        val link = LINK.find(text)?.value ?: return null
        return (LIST.find(link) ?: BROWSE.find(link))?.groupValues?.get(1)
    }

    /** Delt fra YouTube (ikke YouTube Music): hører til på siden for videoer. */
    fun video(text: String): Boolean = LINK.find(text)?.value?.contains("://music.", ignoreCase = true) == false

    /** Navnet appen sendte med: tittelen, ellers teksten uten lenken. Tomt hvis ingen av dem sier noe. */
    fun name(title: String?, text: String): String =
        (title?.trim().takeUnless { it.isNullOrEmpty() || it.contains("://") } ?: text.replace(Regex("""https?://\S+"""), " ").trim().trim(':', '-').trim())
            .replace(Regex("\\s+"), " ").take(60)

    fun playUrl(id: String) = "https://music.youtube.com/watch?list=$id"
    fun pageUrl(id: String) = "https://www.youtube.com/playlist?list=$id"
}

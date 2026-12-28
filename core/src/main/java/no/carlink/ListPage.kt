package no.carlink

/** Sangene i en spilleliste, lest fra YouTube Musics egen nettside (uten innlogging). Rene regler uten Android, så de kan testes. */
object ListPage {
    /** [artist] er tom på album, der den bare står øverst på siden. */
    data class Entry(val title: String, val artist: String)

    /** Siden viser høyst så mange sanger. Er det så mange, kan lista være lengre. */
    const val FULL = 100
    private const val ITEM = "musicResponsiveListItemRenderer"
    private const val COLUMN = "\"musicResponsiveListItemFlexColumnRenderer\""
    private const val LONGEST = 60_000
    private val TEXT = Regex(""""text":\s*"((?:[^"\\]|\\.)*)"""")

    /** Bare sanger siden selv sier hører til lista [id]: på en privat eller ukjent liste viser den forslag i stedet. */
    fun songs(html: String, id: String): List<Entry> {
        val out = ArrayList<Entry>()
        var at = html.indexOf(ITEM)
        while (at >= 0) {
            val from = at + ITEM.length
            val next = html.indexOf(ITEM, from)
            entry(unescape(html, from, minOf(if (next < 0) html.length else next, from + LONGEST)), id)?.let { out += it }
            at = next
        }
        return out
    }

    private fun entry(s: String, id: String): Entry? {
        if (!s.contains("\"playlistId\":\"$id\"")) return null
        val columns = s.split(COLUMN).drop(1).map { c -> TEXT.findAll(c.substringBefore("\"displayPriority\"")).joinToString("") { unescape(it.groupValues[1]) } }
        val title = columns.firstOrNull()?.trim().orEmpty()
        return if (title.isEmpty()) null else Entry(title, columns.getOrNull(1)?.trim().orEmpty())
    }

    /** Ett lag med omskrevne tegn: \x22, \u00e5, \/ og \\. */
    private fun unescape(s: String, from: Int = 0, to: Int = s.length): String {
        val b = StringBuilder(to - from)
        var i = from
        while (i < to) {
            val c = s[i++]
            if (c != '\\' || i >= to) { b.append(c); continue }
            val e = s[i++]
            val n = when (e) { 'x' -> 2; 'u' -> 4; else -> 0 }
            val code = if (n > 0 && i + n <= to) s.substring(i, i + n).toIntOrNull(16) else null
            when {
                code != null -> { b.append(code.toChar()); i += n }
                e == 'n' || e == 't' || e == 'r' -> b.append(' ')
                else -> b.append(e)
            }
        }
        return b.toString()
    }
}

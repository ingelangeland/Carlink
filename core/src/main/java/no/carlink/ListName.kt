package no.carlink

/**
 * Hvilken spilleliste sangen som spilles hører til (PLAN 2.69). Regelen: aldri feil navn, heller ikke noe navn.
 *
 * YouTube Music oppgir ikke navnet, og når en liste er slutt, kommer radioen inn i køen på samme måte som resten av en lang liste (målt 28. desember 2026).
 * Derfor må hver sang være bevist: den står i lista på nettsiden ([ListPage]), og hver plass der brukes bare én gang. Gir siden ingenting (privat liste,
 * Liked music), er bare det køen selv viser ved starten sikkert. Kjøres bare når køen eller sangen endres. Ingen Android; alle kall fra samme tråd.
 */
class ListName {
    data class Song(val id: Long, val title: String, val artist: String) {
        fun same(o: Song) = title == o.title && artist == o.artist
    }

    /** Lista som er startet, til køen dens er funnet. [page] null = siden er ikke lest ennå. */
    private class Wanted(val list: String, val before: Set<Song>) {
        var page: List<ListPage.Entry>? = null; var plays = false
        /** Den nye køen slik den var først: senere kan radioen ha fylt på. */
        var first: List<Song> = emptyList()
    }
    private class Bound(val list: String, val page: List<ListPage.Entry>) {
        val used = BooleanArray(page.size)
        val proven = HashMap<Long, Song>()
        val other = HashSet<Long>()
        /** Lista er slutt: resten er radio. */
        var ended = false
    }

    private var wanted: Wanted? = null
    private var bound: Bound? = null
    private var queue: List<Song> = emptyList()
    /** CarLink eller musikkappen har startet på nytt: køen må først vise seg å være den samme. */
    private var unsure = false
    /** Hvorfor det ikke er noe navn, til loggen. */
    var why = "no list started from CarLink"; private set

    /** Trenger regelen å vite om køen? */
    val active get() = wanted != null || bound != null

    /** En liste er valgt i CarLink. [before]: køen akkurat nå. */
    fun start(list: String, before: List<Song>) { wanted = Wanted(list, before.toSet()); why = "another list is starting" }
    fun failed(list: String) { if (wanted?.list == list) { wanted = null; why = "the list did not start" } }
    /** Avspillingen er bekreftet. */
    fun plays(list: String) { wanted?.takeIf { it.list == list }?.plays = true }
    /** Sangene fra nettsiden. Tom = den ga ingenting. */
    fun page(list: String, songs: List<ListPage.Entry>) { wanted?.takeIf { it.list == list }?.page = songs }

    /** Musikkappen har en ny økt (den eller CarLink har startet på nytt). */
    fun newSession() { if (bound != null) unsure = true }

    /** Køen er endret. */
    fun queue(q: List<Song>) {
        wanted?.let { w -> w.first = if (q.isEmpty() || q.any { it in w.before }) emptyList() else if (w.first.any { it in q }) w.first else q }
        val b = bound
        if (b != null) when {
            unsure -> if (q.isNotEmpty()) { if (sameAsBefore(b, q)) unsure = false else drop("the queue is not the same after a restart") }
            q.isEmpty() -> drop("the queue was emptied")
            queue.isNotEmpty() && q.none { it in queue } -> drop("a new queue")
        }
        if (q.isEmpty() && unsure) return                  // ta vare på den gamle køen til den nye er her
        queue = q
        bound?.let { learn(it, q) }
    }

    private fun drop(reason: String) { bound = null; unsure = false; why = reason }

    /** Lista som [title] spilles fra, eller null. [on]: plassen musikkappen sier den spiller. */
    fun shows(title: String, artist: String, on: Long): String? {
        bind(title, artist, on)
        if (wanted != null) { why = "another list is starting"; return null }
        val b = bound ?: return null
        if (unsure) { why = "waiting for the queue after a restart"; return null }
        val now = Song(on, title, artist)
        val here = queue.firstOrNull { it.id == on && it.same(now) }
        // Sangen og plassen byttes ikke samtidig: et øyeblikk stemmer de ikke. Da må tittelen alene være nok
        val ok = if (here != null) on in b.proven else b.proven.values.any { it.same(now) } && queue.none { it.same(now) && it.id !in b.proven }
        if (!ok) why = if (b.ended) "the list has ended" else "the song is not known to be in the list"
        return if (ok) b.list else null
    }

    /** Er køen til den valgte lista funnet? */
    private fun bind(title: String, artist: String, on: Long) {
        val w = wanted ?: return
        val page = w.page ?: return
        if (!w.plays || w.first.isEmpty()) return
        val playing = queue.firstOrNull { it.id == on && it.title == title && it.artist == artist } ?: return
        wanted = null
        val b = Bound(w.list, page)
        if (page.isEmpty()) {
            // Kortere enn det musikkappen viser: hele lista. Ellers er bare den første sangen sikker
            for (s in if (w.first.size < WINDOW) w.first else w.first.take(1)) b.proven[s.id] = s
            b.ended = w.first.size < WINDOW
        } else {
            learn(b, w.first)
            val need = if (page.size < ListPage.FULL) (minOf(page.size, w.first.size) + 1) / 2 else minOf(3, w.first.size)
            if (b.proven.size < need) { drop("the queue does not look like the list"); return }
        }
        bound = b; unsure = false
        learn(b, queue)
        if (playing.id !in b.proven) why = "the song is not known to be in the list"
    }

    private fun learn(b: Bound, q: List<Song>) {
        for (s in q) {
            if (s.id in b.proven || s.id in b.other) continue
            val i = if (b.ended) -1 else b.page.indices.firstOrNull { !b.used[it] && matches(b.page[it], s) } ?: -1
            if (i >= 0) { b.used[i] = true; b.proven[s.id] = s } else b.other += s.id
        }
        // Hele lista er kjent, og køen slutter med flere ukjente på rad: det er radioen
        if (b.page.size < ListPage.FULL && q.size >= RADIO && q.takeLast(RADIO).all { it.id in b.other }) b.ended = true
    }

    /** Samme kø som før omstarten: minst to sanger på samme plass, eller resten av den gamle køen står først i den nye. */
    private fun sameAsBefore(b: Bound, q: List<Song>): Boolean {
        if (q.count { it in queue } >= 2) return true
        val n = queue.size
        val from = (0..n - 3).firstOrNull { p -> (n - p >= 5 || p == 0) && n - p <= q.size && (p until n).all { queue[it].same(q[it - p]) } } ?: return false
        // Nye nummer på plassene: flytt det som er kjent
        val was = queue
        val known = (from until n).filter { was[it].id in b.proven }.map { q[it - from] }
        val other = (from until n).filter { was[it].id !in b.proven }.map { q[it - from].id }
        b.proven.clear(); b.other.clear()
        known.forEach { b.proven[it.id] = it }; b.other += other
        return true
    }

    // ---- Lagres bare på skjermen

    /** Null = ingenting å ta vare på. */
    fun save(): String? {
        val b = bound ?: return null
        val s = StringBuilder().append(VERSION).append('\n').append(b.list).append('\t').append(if (b.ended) 1 else 0).append('\n')
        b.page.forEachIndexed { i, e -> s.append("P\t").append(if (b.used[i]) 1 else 0).append('\t').append(clean(e.title)).append('\t').append(clean(e.artist)).append('\n') }
        for (q in queue) s.append("Q\t").append(if (q.id in b.proven) 1 else 0).append('\t').append(q.id).append('\t').append(clean(q.title)).append('\t').append(clean(q.artist)).append('\n')
        return s.append(END).toString()
    }

    /** Ved oppstart. Ødelagt eller halvskrevet: som om ingenting var lagret. */
    fun restore(text: String) {
        val l = text.split('\n')
        if (l.size < 4 || l.first() != VERSION || l.last() != END) return
        runCatching {
            val rows = l.subList(2, l.size - 1).map { it.split('\t') }
            val pages = rows.filter { it[0] == "P" }; val songs = rows.filter { it[0] == "Q" }
            val (list, ended) = l[1].split('\t')
            val b = Bound(list, pages.map { ListPage.Entry(it[2], it[3]) })
            b.ended = ended == "1"
            pages.forEachIndexed { i, p -> b.used[i] = p[1] == "1" }
            val q = songs.map { Song(it[2].toLong(), it[3], it[4]) }
            q.forEachIndexed { i, s -> if (songs[i][1] == "1") b.proven[s.id] = s else b.other += s.id }
            if (q.isNotEmpty()) { bound = b; queue = q; unsure = true; why = "waiting for the queue after a restart" }
        }
    }

    companion object {
        /** Så mange sanger viser YouTube Music om gangen (målt 28. desember 2026). */
        const val WINDOW = 25
        /** Så mange ukjente på rad bakerst er radio, ikke én sang eieren har lagt til. Målt: 16 kom på en gang. */
        const val RADIO = 5
        private const val VERSION = "1"; private const val END = "end"
        private fun clean(s: String) = s.replace('\n', ' ').replace('\t', ' ').replace('\r', ' ')
        /** Gjestene står i tittelen på noen språk: «(feat. X)», «(med X)». */
        private val GUESTS = Regex("""\s*[(\[](?:feat|ft|featuring|med|with)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
        private val SPACE = Regex("\\s+")
        private val JOIN = Regex("""\s*[,&•·]\s*|\s+(?:og|and|feat\.?|ft\.?)\s+""")
        private fun plain(s: String) = s.replace(SPACE, " ").trim().lowercase()
        private fun title(s: String) = plain(s.replace(GUESTS, ""))
        private fun names(s: String) = plain(s).split(JOIN).filter { it.isNotEmpty() }

        /** Samme tittel, og minst én felles artist (album oppgir ingen). */
        fun matches(e: ListPage.Entry, s: Song): Boolean {
            if (title(e.title) != title(s.title)) return false
            val a = names(e.artist)
            return a.isEmpty() || names(s.artist).any { it in a }
        }
    }
}

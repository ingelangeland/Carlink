package no.carlink

import android.content.Context
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Ordene CarLink-tastaturet foreslår: ordlista for språket (hvis den finnes i appen), navnene i kontaktene dine og ord du har
 * skrevet selv (huskes på skjermen, vises først). Ingenting av dette skrives i loggen.
 *
 * Ordlista lastes i bakgrunnen; mens den lastes, gir oppslag bare tomt svar (tastaturet viser da bokstavene du tastet) i stedet
 * for å la skjermen vente.
 */
object KeyboardWords {
    /** Ferdig lastede ordbøker per språk. Brukes bare fra hovedtråden etter at de er lagt hit. */
    private val lex = ConcurrentHashMap<String, Lexicon>()
    private val loading = ConcurrentHashMap.newKeySet<String>()
    private val learned = HashMap<String, HashMap<String, Int>>()
    /** Kontaktlista som sist ble lagt inn, per språk (et språk som lastes senere, får dem også). */
    private val contactsSeen = HashMap<String, Any>()

    private fun file(ctx: Context, lang: String) = File(ctx.filesDir, "kb_words_${lang.lowercase()}.txt")

    /** Start lasting av ordboka for [lang] i bakgrunnen (gjør ingenting hvis den er lastet eller holder på). */
    fun preload(ctx: Context, lang: String) {
        if (lex.containsKey(lang) || !loading.add(lang)) return
        val app = ctx.applicationContext
        Thread {
            runCatching {
                val l = Lexicon()
                runCatching { app.assets.open("keyboard/words_${lang.lowercase()}.txt").bufferedReader().useLines { l.load(it) } }
                val fromFile = HashMap<String, Int>()
                runCatching { file(app, lang).takeIf { it.exists() }?.forEachLine { line ->
                    val sp = line.lastIndexOf(' '); if (sp > 0) line.substring(sp + 1).toIntOrNull()?.let { fromFile[line.substring(0, sp)] = it }
                } }
                val mine = synchronized(this) {
                    learned.getOrPut(lang) { HashMap() }.also { m -> fromFile.forEach { (w, n) -> if (n > (m[w] ?: 0)) m[w] = n } }.toMap()
                }
                mine.forEach { (w, n) -> l.add(w, rank(n)) }
                lex[lang] = l
            }
            loading.remove(lang)
        }.start()
    }

    /** Navnene i kontaktene (fra telefonen) – lagt til på nytt når lista endres. */
    private fun addContacts(lang: String, l: Lexicon) {
        val book = CarPhone.book.value ?: return
        if (contactsSeen[lang] === book) return
        contactsSeen[lang] = book
        (book.contacts + book.fav).forEach { p -> p.name.split(' ', '-').forEach { w -> if (w.length > 1) l.add(w, 50_000) } }
    }

    /** Ord du har skrevet selv kommer foran ordlista, og oftere brukte foran sjeldnere. */
    private fun rank(times: Int) = 200_000_000 + times * 1000

    fun lookup(ctx: Context, seq: String, lang: String): List<String> {
        val l = lex[lang] ?: run { preload(ctx, lang); return emptyList() }
        addContacts(lang, l)
        return l.lookup(seq)
    }

    /** Husk et ord du har skrevet (bare bokstaver, minst to). */
    fun learn(ctx: Context, word: String, lang: String) {
        val w = word.trim().lowercase().takeIf { it.length > 1 && it.all { c -> c.isLetter() } } ?: return
        val copy: Map<String, Int>; val n: Int
        synchronized(this) {
            val mine = learned.getOrPut(lang) { HashMap() }
            n = (mine[w] ?: 0) + 1
            mine[w] = n
            copy = HashMap(mine)
        }
        lex[lang]?.add(w, rank(n))
        val app = ctx.applicationContext
        Thread { runCatching { file(app, lang).writeText(copy.entries.sortedByDescending { it.value }.take(3000).joinToString("\n") { "${it.key} ${it.value}" }) } }.start()
    }
}

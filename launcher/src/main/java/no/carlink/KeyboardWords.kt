package no.carlink

import android.content.Context
import java.io.File

/**
 * Ordene CarLink-tastaturet foreslår: ordlista for språket (hvis den finnes i appen), navnene i kontaktene dine og ord du har
 * skrevet selv (huskes på skjermen, vises først). Ingenting av dette skrives i loggen.
 */
object KeyboardWords {
    private val lex = HashMap<String, Lexicon>()
    private val learned = HashMap<String, HashMap<String, Int>>()
    private var contactsSeen: Any? = null

    private fun file(ctx: Context, lang: String) = File(ctx.filesDir, "kb_words_${lang.lowercase()}.txt")

    @Synchronized private fun lexicon(ctx: Context, lang: String): Lexicon {
        val l = lex.getOrPut(lang) {
            Lexicon().apply {
                runCatching { ctx.assets.open("keyboard/words_${lang.lowercase()}.txt").bufferedReader().useLines { load(it) } }
                val mine = learned.getOrPut(lang) { HashMap() }
                runCatching { file(ctx, lang).takeIf { it.exists() }?.forEachLine { line ->
                    val sp = line.lastIndexOf(' '); if (sp > 0) line.substring(sp + 1).toIntOrNull()?.let { mine[line.substring(0, sp)] = it }
                } }
                mine.forEach { (w, n) -> add(w, rank(n)) }
            }
        }
        // Navnene i kontaktene (fra telefonen) – lagt til på nytt når lista endres
        val book = CarPhone.book.value
        if (book != null && book !== contactsSeen) {
            contactsSeen = book
            lex.values.forEach { lx -> (book.contacts + book.fav).forEach { p -> p.name.split(' ', '-').forEach { w -> if (w.length > 1) lx.add(w, 50_000) } } }
        }
        return l
    }

    /** Ord du har skrevet selv kommer foran ordlista, og oftere brukte foran sjeldnere. */
    private fun rank(times: Int) = 200_000_000 + times * 1000

    fun lookup(ctx: Context, seq: String, lang: String): List<String> = lexicon(ctx, lang).lookup(seq)

    @Synchronized fun learn(ctx: Context, word: String, lang: String) {
        val w = word.trim().lowercase().takeIf { it.length > 1 && it.all { c -> c.isLetter() } } ?: return
        val mine = learned.getOrPut(lang) { HashMap() }
        val n = (mine[w] ?: 0) + 1
        mine[w] = n
        lexicon(ctx, lang).add(w, rank(n))
        val app = ctx.applicationContext
        val copy = HashMap(mine)
        Thread { runCatching { file(app, lang).writeText(copy.entries.sortedByDescending { it.value }.take(3000).joinToString("\n") { "${it.key} ${it.value}" }) } }.start()
    }
}

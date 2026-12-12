package no.carlink

import java.util.TreeMap

/**
 * Ordboka til CarLink-tastaturet: ord ordnet etter T9-tastene sine (2–9), med hvor vanlige de er. Slår opp ord som passer nøyaktig
 * med det som er tastet, og deretter lengre ord som begynner slik (så «279» gir «bry», og så «bryne», «bryggen» …).
 */
class Lexicon {
    class Entry(val word: String, var freq: Int)

    private val bySeq = TreeMap<String, MutableList<Entry>>()

    val size get() = bySeq.values.sumOf { it.size }

    /** Tastene for et ord, eller null hvis det har tegn som ikke finnes på tastene. */
    fun seq(word: String): String? {
        val sb = StringBuilder(word.length)
        for (c in word) sb.append(T9.key(c)?.takeIf { it in '2'..'9' } ?: return null)
        return sb.toString()
    }

    /** Legg til (eller gjør vanligere) et ord. Samme ord med ulik stor/liten bokstav regnes som ett. */
    fun add(word: String, freq: Int) {
        val w = word.trim(); if (w.isEmpty() || w.length > 40) return
        val s = seq(w) ?: return
        val list = bySeq.getOrPut(s) { ArrayList(2) }
        val old = list.firstOrNull { it.word.equals(w, ignoreCase = true) }
        if (old != null) { if (freq > old.freq) old.freq = freq } else list += Entry(w, freq)
    }

    /** Ord som passer med [seq]: først de som har nøyaktig så mange bokstaver, så lengre ord som begynner slik. */
    fun lookup(seq: String, max: Int = 8): List<String> {
        if (seq.isEmpty()) return emptyList()
        val exact = bySeq[seq].orEmpty().sortedByDescending { it.freq }.map { it.word }
        if (exact.size >= max) return exact.take(max)
        val longer = bySeq.subMap(seq, false, seq + '￿', false).values.asSequence().flatten()
            .sortedByDescending { it.freq }.take(max - exact.size).map { it.word }.toList()
        return exact + longer
    }

    /** Linjer «ord frekvens» (som i ordlistene) inn i ordboka. */
    fun load(lines: Sequence<String>, scale: Int = 1) {
        for (line in lines) {
            val sp = line.lastIndexOf(' '); if (sp <= 0) continue
            val f = line.substring(sp + 1).trim().toIntOrNull() ?: continue
            add(line.substring(0, sp), (f / scale).coerceAtLeast(1))
        }
    }
}

package no.carlink

/**
 * T9-søk i kontaktene (tastaturet i telefonmenyen): hver tast 2–9 står for sine bokstaver, som på en gammel mobil.
 * Treffer starten av hvert ord i navnet (fornavn, etternavn …) og starten av nummeret (med eller uten +47).
 * Æ og Å ligger på 2 sammen med A, Ø på 6 sammen med O – slik som på norske mobiler.
 */
object T9 {
    private val letters = mapOf('2' to "abcæåä", '3' to "defé", '4' to "ghi", '5' to "jkl", '6' to "mnoøö", '7' to "pqrs", '8' to "tuvü", '9' to "wxyz")
    private val digitOf: Map<Char, Char> = buildMap { letters.forEach { (d, s) -> s.forEach { put(it, d) } } }

    /** Tasten for et tegn (tall er seg selv), eller null. */
    fun key(c: Char): Char? = if (c.isDigit()) c else digitOf[c.lowercaseChar()]

    /** Hvor det som er tastet treffer navnet (fra starten av et ord), eller null. */
    fun nameHit(name: String, typed: String): IntRange? {
        if (typed.isEmpty()) return null
        for (i in name.indices) {
            if (i > 0 && name[i - 1].isLetterOrDigit()) continue           // bare fra starten av et ord
            if (i + typed.length > name.length) return null
            var ok = true
            for (j in typed.indices) if (key(name[i + j]) != typed[j]) { ok = false; break }
            if (ok) return i until i + typed.length
        }
        return null
    }

    /** Hvor det som er tastet treffer starten av nummeret (mellomrom og bindestrek hoppes over), eller null. */
    fun numberHit(number: String, typed: String): IntRange? {
        if (typed.isEmpty() || typed.any { !it.isDigit() }) return null
        val idx = number.indices.filter { number[it].isDigit() }
        val digits = idx.map { number[it] }.joinToString("")
        // Uten landskode: +47 900 … og 0047 900 … kan også tastes som 900 …
        val starts = buildList {
            add(0)
            if (number.trimStart().startsWith("+") && digits.startsWith("47")) add(2)
            if (digits.startsWith("0047")) add(4)
        }
        for (s in starts) if (digits.startsWith(typed, s) && s + typed.length <= idx.size) return idx[s]..idx[s + typed.length - 1]
        return null
    }

    fun matches(name: String, number: String, typed: String) = typed.isEmpty() || nameHit(name, typed) != null || numberHit(number, typed) != null
}

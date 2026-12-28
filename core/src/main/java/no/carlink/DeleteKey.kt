package no.carlink

/**
 * Hva Delete på CarLink-tastaturet gjør. Mens du skriver, har musas lag tastene, og Android kaster tastetrykk til en app uten fokus: 20 trykk på Delete
 * ble borte i Chrome (bilen 28. desember 17:52:44). Derfor slettes det gjennom tilkoblingen til feltet, og tastetrykket er bare reserve.
 */
object DeleteKey {
    enum class Do { WORD, LETTER, MARKED, TEXT, KEY }

    /** [word] = et T9-ord er i arbeid, [letter] = en bokstav fra ABC er åpen, [marked] = noe er markert i feltet. */
    fun what(word: Boolean, letter: Boolean, marked: Boolean, inputType: Int) = when {
        word -> Do.WORD
        letter -> Do.LETTER
        marked -> Do.MARKED
        inputType != 0 -> Do.TEXT
        else -> Do.KEY                  // ikke et tekstfelt: der finnes ingen tekst å slette gjennom tilkoblingen
    }

    /** Ett helt tegn foran markøren ([delete] sier om feltet svarte). Svarte det ikke, sendes tastetrykket. Aldri begge. */
    fun text(delete: () -> Boolean, key: () -> Unit) { if (!delete()) key() }
}

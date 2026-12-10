package no.carlink

/** Leser av bilskjermens egen logg om bilen står i revers. */
object ReverseLog {
    /** Linjene som sier noe om revers (brukes også til å søke i loggen). */
    const val GREP = "onHandleReverseAndAvm:100 arg1=|ntg.reverse.ST|setTopActivity:.*sReverse:"
    private val avm = Regex("onHandleReverseAndAvm:100 arg1=(\\d+)")
    private val top = Regex("setTopActivity:.*sReverse:(\\d+)")

    /** true = inn i revers, false = ut av revers, null = linjen sier ikke noe om det. */
    fun line(l: String): Boolean? = when {
        "ntg.reverse.START" in l -> true
        "ntg.reverse.STOP" in l -> false   // linjen kan ha «sReverse:1» (det gamle) etter seg
        else -> (avm.find(l) ?: top.find(l))?.let { it.groupValues[1] != "0" }
    }

    /** Siste melding i loggen gjelder. null = loggen sier ingenting. */
    fun last(log: String): Boolean? = log.lineSequence().mapNotNull { line(it) }.lastOrNull()
}

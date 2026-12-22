package no.carlink

import kotlin.math.abs

/**
 * Er meldingen i varselet den samme som en SMS telefonen har lagret? RCS («chat») og MMS lagres ikke blant SMS-ene; da må teksten
 * tas fra varselet (eier, 22. desember 2026: SMS kom ikke på skjermen). [num] er bare sifre uten landskode, tom = ukjent.
 */
object SmsMatch {
    data class M(val num: String, val text: String, val at: Long)

    private const val SAME_TEXT_MS = 10 * 60_000L
    /** Teksten kan være skjult i varselet (koder fra banken): samme avsender på nesten samme tid er samme melding. */
    private const val SAME_TIME_MS = 15_000L

    fun same(a: M, b: M): Boolean {
        if (a.num.isNotEmpty() && b.num.isNotEmpty() && a.num != b.num) return false
        val apart = abs(a.at - b.at)
        return apart <= SAME_TIME_MS || (apart <= SAME_TEXT_MS && a.text.trim() == b.text.trim())
    }

    private val REPORT = Regex("^(levert|delivered)\\b|\\bmelding(en)?( din)? (er |ble |har blitt |er blitt )?(levert|mottatt|lest)\\b|\\b(leverings|lese|mottaks)(rapport|varsel|status|kvittering|bekreftelse)|" +
        "\\bmessage (was |has been |is )?(delivered|received|read)\\b|\\b(delivery|read) (report|receipt|status|notification)|\\b(mottatt|lest) av\\b|\\b(received|read) by\\b", RegexOption.IGNORE_CASE)
    private const val REPORT_MAX = 160

    /**
     * Leveringsvarsel for en melding du har sendt: skal ikke på skjermen (eier, 22. desember 2026). En ekte melding vises som en samtale
     * med avsender ([talk]) og slipper gjennom, om ikke hele teksten bare er «Levert». [sent] er tekstene du nettopp har sendt: varselet kan gjenta dem.
     */
    fun isReport(title: String, text: String, talk: Boolean, sent: List<String> = emptyList()): Boolean {
        val t = text.trim()
        if (talk) return t.trimEnd('.', '!').lowercase() in setOf("levert", "delivered", "meldingen er levert", "melding levert", "message delivered")
        if (REPORT.containsMatchIn(title.trim())) return true
        return (t.length <= REPORT_MAX && REPORT.containsMatchIn(t)) || (t.isNotEmpty() && sent.any { it.trim() == t })
    }

    /** Uten landskode og tegn, så samme nummer blir én samtale. */
    fun norm(addr: String): String {
        val d = addr.filter { it.isDigit() }
        return when { d.startsWith("0047") && d.length > 8 -> d.drop(4); addr.trim().startsWith("+47") && d.length > 8 -> d.drop(2); d.isEmpty() -> addr; else -> d }
    }

    /** Ser avsenderen i varselet ut som et telefonnummer (ukjent avsender)? */
    fun isNumber(s: String): Boolean = s.count { it.isDigit() } >= 4 && s.all { it.isDigit() || it in " +-()\u00A0\u202A\u202C" }
}

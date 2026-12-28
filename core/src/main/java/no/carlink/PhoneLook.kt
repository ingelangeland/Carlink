package no.carlink

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Målene og fargene til telefon, meldinger, varsler og samtale i Showroom og «Classic, new menu» (kombo 3 B, eier 27. desember 2026, PLAN 2.62).
 * Alt er på 1920 × 720, regnet fra skjermkanten. Ren regel uten Android, testet i PhoneLookTest. Den originale Classic bruker ikke noe av dette.
 */
object PhoneLook {
    // ---- fargene: lyset rundt, stripene og knappene. Coveret påvirker dem ikke
    const val PHONE = 0xFF5FE07A.toInt()
    const val RING = 0xFF32D26E.toInt()
    const val MESSAGES = 0xFF4AA8FF.toInt()
    const val TALK = 0xFF2FA8C8.toInt()
    const val MISSED = 0xFFFF8F84.toInt()
    const val OTHER = 0xFF2FD6C4.toInt()

    /** Et varsel fra telefonappen er et tapt anrop: samtalen selv har sitt eget vindu. */
    fun fromPhoneApp(pkg: String) = pkg.split('.').any { it == "dialer" || it == "telecom" || it == "incallui" || it == "phone" }
    fun color(pkg: String, message: Boolean) = if (message) MESSAGES else if (fromPhoneApp(pkg)) MISSED else OTHER

    // ---- teksten
    /** Største tekst: færre og høyere rader, og bredere kort øverst. */
    fun big(text: Float) = text > 1.2f
    /** «Full screen» har 15 % større tekst. */
    fun size(text: Float, full: Boolean) = if (full) text * 1.15f else text

    // ---- vinduene
    /** [l]–[b] = flaten. [left]–[right] = der innholdet står. [end] = så langt ned lista går. */
    class Sheet(val l: Int, val t: Int, val r: Int, val b: Int, val radius: Int, val left: Int, val right: Int, val end: Int) {
        val wide get() = r - l
        val tall get() = b - t
        val inner get() = right - left
    }
    private val popUp = Sheet(370, 26, 1550, 694, 44, 400, 1520, 694)
    private val whole = Sheet(0, 0, 1920, 720, 32, 56, 1864, 704)
    fun sheet(full: Boolean) = if (full) whole else popUp

    enum class Rows { FAVOURITES, RECENT, CONTACTS, TALKS, NOTIFS }
    /** Første rad begynner her. */
    fun top(k: Rows, text: Float) = when (k) { Rows.RECENT -> if (big(text)) 152f else 148f; Rows.CONTACTS -> 150f; else -> 116f }
    /** Fra en rad til den neste. */
    fun step(k: Rows, text: Float, full: Boolean) = when (k) {
        Rows.FAVOURITES -> if (full) 143f else 115f
        Rows.RECENT -> if (big(text)) 108f else 90.5f
        Rows.CONTACTS -> 120f
        Rows.TALKS -> 114f
        Rows.NOTIFS -> if (big(text)) 115f else 95.5f
    }
    /** Så mange hele rader vises uten å rulle. */
    fun rows(k: Rows, text: Float, full: Boolean) = ((sheet(full).end - top(k, text)) / step(k, text, full)).toInt()
    /** Favoritter i bredden. Uten siste anrop ved siden av har de hele bredden. */
    fun across(full: Boolean, alone: Boolean) = (if (full) 3 else 2) + if (alone) 1 else 0

    // ---- kortene øverst
    enum class Card(val wide: Int, val widest: Int, val low: Int) { NOTIF(770, 930, 158), RING(790, 1010, 162), TALK(650, 760, 162) }
    /** Så mye luft det er mellom et kort og pilboksen eller skiltet. */
    const val APART = 12
    private const val SIDE = 16
    private const val LEAST = 560

    /**
     * Plassen til kortet. Midt på skjermen, 22 ned; høyere og smalere når teksten er størst eller pilboksen begynner over 160. Det dekker aldri
     * pilboksen eller skiltet: står ett av dem i veien, flyttes kortet til siden, så kort som mulig, og er det ikke plass, blir det smalere.
     */
    fun place(k: Card, text: Float, arrow: SnapLogic.Box? = null, sign: SnapLogic.Box? = null): SnapLogic.Box {
        val high = big(text) || arrow != null && arrow.t < 160
        val t = if (high) 16f else 22f; val b = if (high) 146f else k.low.toFloat()
        val w = (if (big(text)) k.widest else k.wide).toFloat()
        val inWay = listOfNotNull(arrow, sign).filter { it.t < b && it.b > t }
        // Det som er ledig mellom dem, fra venstre mot høyre
        val free = ArrayList<Pair<Float, Float>>(3); var from = SIDE.toFloat()
        for (o in inWay.sortedBy { it.l }) { if (o.l - APART > from) free += from to o.l - APART; from = max(from, o.r + APART) }
        if (1920f - SIDE > from) free += from to 1920f - SIDE
        val middle = (1920 - w) / 2
        val l = free.filter { it.second - it.first >= w }.map { middle.coerceIn(it.first, it.second - w) }.minByOrNull { abs(it - middle) }
        if (l != null) return SnapLogic.Box(l, t, l + w, b)
        val most = free.maxByOrNull { it.second - it.first } ?: (middle to middle + w)
        val narrow = max(LEAST.toFloat(), min(w, most.second - most.first))
        return SnapLogic.Box(most.first, t, most.first + narrow, b)
    }

    /** Svingen i Google Maps på kartsiden står øverst til venstre. Den dempes ikke mens det navigeres. */
    val TURN = SnapLogic.Box(12f, 12f, 364f, 176f)
}

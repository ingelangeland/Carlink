package no.carlink

import kotlin.math.max
import kotlin.math.min

/**
 * Plasseringen i pilboksen på hjemmeskjermen (eier, 23. desember 2026: forslag 1, pila ved siden av avstanden).
 * Boksen var høyere enn plassen med stor skrift, så nederste linje ble kuttet. Reglene her:
 *  - pil og avstand på samme linje øverst, i en høyde som bare avhenger av plassen – ikke av veiteksten, så de står stille
 *  - tid, kilometer og ankomst vises alltid med hele linjer, delt bare ved « · »
 *  - veiteksten får de hele linjene som er igjen (høyst tre). Ingen linje kuttes i høyden
 * Alle mål er i piksler. Ingen Android her, så reglene kan prøves i tester.
 */
object NavFit {
    /** Måler tekst: bredden av én linje, og høyden av én hel linje. */
    interface Ruler {
        fun width(text: String, px: Float, bold: Boolean): Float
        fun line(px: Float, bold: Boolean): Int
    }

    class Plan(
        val width: Int, val padH: Int, val padV: Int,
        /** Høyden på linjen med pil og avstand og bredden på pila. */
        val row: Int, val arrow: Int,
        /** Hvor pila begynner, målt fra kanten av boksen. Uten avstand står den midt i boksen (eier, 27. desember 2026). */
        val arrowX: Int,
        /** Hvor avstanden begynner, målt fra innsiden av kanten. */
        val titleX: Int, val titlePx: Float, val titleLines: Int,
        val roadGap: Int, val roadPx: Float, val roadLine: Int, val roadLines: Int,
        val tripGap: Int, val tripPx: Float, val trip: List<String>, val tripHeight: Int,
        /** Avstanden ned til boksen. Den samme for kort og lang veitekst. */
        val top: Int,
    ) {
        val inner get() = width - 2 * padH
        /** Høyden på boksen når veiteksten er [road] piksler høy (0 = ingen veitekst). */
        fun height(road: Int) = 2 * padV + row + (if (road > 0) roadGap + road else 0) + tripHeight
    }

    /**
     * [room] × [column] er plassen, [dp] piksler per dp og [sp] piksler per sp.
     */
    fun plan(column: Int, room: Int, dp: Float, sp: Float, arrow: Boolean, title: String, road: Boolean, trip: String, r: Ruler): Plan {
        fun d(v: Int) = (v * dp + 0.5f).toInt()
        val padV = d(14); val padH = min(d(22), column / 8)
        val width = min(column, d(330)).coerceAtLeast(0)
        val inner = width - 2 * padH
        val roadPx = 18 * sp; val roadLine = r.line(roadPx, false); val roadGap = d(6)

        // Resten av turen: hele deler på hver linje. Skriften blir mindre bare hvis én del alene er for bred
        var tripPx = 16 * sp
        // Litt for bred: litt mindre skrift i stedet for en linje til
        val whole = r.width(trip.trim(), tripPx, true)
        if (whole > inner && whole * 0.92f <= inner) tripPx = shrink(trip.trim(), tripPx, inner, r)
        var lines = if (trip.isBlank()) emptyList() else split(trip.trim(), inner) { r.width(it, tripPx, true) }
        val smallest = tripPx * 0.7f
        for (l in lines) tripPx = max(smallest, shrink(l, tripPx, inner, r))
        val tripLine = r.line(tripPx, true)
        // Nesten ingen plass: heller færre hele linjer enn en kuttet
        lines = lines.take(max(0, (room - 2 * padV - d(8) - d(30)) / max(1, tripLine)))
        val tripGap = if (lines.isEmpty()) 0 else d(8)
        val tripHeight = if (lines.isEmpty()) 0 else tripGap + lines.size * tripLine

        // Pil og avstand: store, men alltid plass til to linjer veitekst hvis det går – også når teksten nå er kort
        val fixed = 2 * padV + tripHeight
        val row = min(d(92), room - fixed - roadGap - 2 * roadLine).coerceAtLeast(d(50)).coerceAtMost(max(0, room - fixed))
        val roadLines = ((room - fixed - row - roadGap) / roadLine).coerceIn(0, 3)

        val arrowW = if (arrow) min(row, inner / 2 - d(14)).coerceAtLeast(0) else 0
        val titleX = if (arrow) arrowW + d(14) else 0
        // Høyden, størrelsen og boksen er de samme med og uten avstand, så bare pila flytter seg når metrene kommer
        val arrowX = if (arrow && title.isBlank()) (width - arrowW) / 2 else padH
        val (titlePx, titleLines) = title(title.trim(), inner - titleX, row, 52 * sp, 26 * sp, r)
        val tallest = fixed + row + if (roadLines > 0) roadGap + roadLines * roadLine else 0
        return Plan(width, padH, padV, row, arrowW, arrowX, titleX, titlePx, titleLines, roadGap, roadPx, roadLine, if (road) roadLines else 0,
            tripGap, tripPx, lines, tripHeight, max(0, (room - tallest) / 2))
    }

    /** Én linje så stor som mulig. Er det en setning («Continue to the route»), mindre skrift på flere hele linjer. */
    private fun title(text: String, width: Int, height: Int, big: Float, small: Float, r: Ruler): Pair<Float, Int> {
        fun fits(px: Float) = r.line(px, true) <= height
        var px = shrink(text, min(big, height * 0.72f), width, r)
        // En avstand («1.2 km») står alltid på én linje, også når det er trangt
        if ((px >= small || text.length <= SHORT) && fits(px)) return px to 1
        // Målt ord for ord. Bryter skjermen teksten på en annen måte, slutter den med «…» – fortsatt hele linjer
        px = big * 0.7f
        while (px > small * 0.6f) {
            val n = wrap(text, width) { r.width(it, px, true) }
            if (n != null && n * r.line(px, true) <= height) return px to n
            px -= max(1f, small * 0.04f)
        }
        px = min(small * 0.6f, height * 0.72f)
        return px to max(1, height / max(1, r.line(px, true)))
    }

    /** Skriften gjort så liten at [text] får plass på én linje. Måles på nytt: Android runder av bredden på hvert tegn. */
    private fun shrink(text: String, from: Float, width: Int, r: Ruler): Float {
        var px = from
        repeat(8) {
            val w = r.width(text, px, true)
            if (w <= width || width <= 0) return px
            px *= width / w * 0.99f
        }
        return px
    }

    /** Antall linjer når teksten brytes ved mellomrom, eller null når ett ord alene er for bredt. */
    private fun wrap(text: String, width: Int, w: (String) -> Float): Int? {
        var n = 1; var line = ""
        for (word in text.split(' ')) {
            if (w(word) > width) return null
            val next = if (line.isEmpty()) word else "$line $word"
            if (w(next) > width) { n++; line = word } else line = next
        }
        return n
    }

    /** Så korte tekster er avstander, ikke setninger. */
    private const val SHORT = 10
    private val DOT = Regex("\\s+[·•]\\s+")

    /** Deler «5 hr 34 min · 354 km · 7:33 PM ETA» ved prikkene når den er for bred: så mye som mulig på hver linje. */
    fun split(trip: String, width: Int, w: (String) -> Float): List<String> {
        val flat = trip.replace('\n', ' ')
        if (w(flat) <= width) return listOf(flat)
        val out = mutableListOf<String>()
        for (part in flat.split(DOT)) {
            val joined = out.lastOrNull()?.let { "$it · $part" }
            if (joined != null && w(joined) <= width) out[out.size - 1] = joined else out += part
        }
        return out
    }

}

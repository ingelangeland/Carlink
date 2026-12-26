package no.carlink

/**
 * Hjemmeskjermen i Showroom: hvor mye coveret dempes, hvor det trengs et mørkt felt bak ikoner og tekst, når logoen står i stedet for
 * coveret, og hvor telefonstatusen står ved siden av skiltet (UTSEENDE-SHOWROOM.md). Bare regning – ingenting fra Android.
 */
object CoverRules {
    /** Svart over det uskarpe coveret (0–1). 0 % er akkurat som i Classic, som alltid har en firedel. */
    fun overBack(percent: Int) = 0.25f + 0.5f * share(percent)
    /** Svart over det skarpe coveret til høyre (0–1). */
    fun overCover(percent: Int) = 0.4f * share(percent)
    private fun share(percent: Int) = percent.coerceIn(0, 100) / 100f

    /** Det bakgrunnen skal vise når musikken endrer seg. KEEP = behold det gamle coveret litt til. */
    enum class Back { COVER, KEEP, NONE }

    /**
     * Musikkappen sender ofte den nye tittelen litt før coveret: da beholdes det gamle ([shown]) til ventetiden er over ([waited]).
     * Uten sang, eller når sangen ikke får noe cover, er det NONE: logoen på gulvet i Showroom, stemningsbildet i Classic.
     */
    fun back(cover: Boolean, song: Boolean, shown: Boolean, waited: Boolean) = when {
        cover -> Back.COVER
        song && shown && !waited -> Back.KEEP
        else -> Back.NONE
    }

    /** Hvor sterkt det mørke feltet skal være (0–1) der bakgrunnen er [light] lys. Mørkt nok fra før = ikke noe felt. */
    fun field(light: Float) = ((light - 0.25f) / 0.2f).coerceIn(0f, 1f)

    /**
     * Skiltet øverst til venstre: avstanden fra skiltet til telefonstatusen. [today] = avstanden i Classic, [free] = ledig plass mellom skiltet og
     * hurtigknappene når statusen er trukket fra. En tredel av plassen, høyst [more] mer enn i dag, og aldri mindre enn i dag.
     */
    fun statusGap(free: Int, today: Int, more: Int) = (free / 3).coerceIn(today, today + more)
}

/**
 * Hvor lyst det er bak et punkt på hjemmeskjermen, regnet ut fra coveret slik ArtBackground legger det: uskarpt over hele skjermen, skarpt til
 * høyre, og toningen fra venstre, ovenfra og nedenfra. [lum] gir lysheten (0–1) i coveret for et punkt (0–1, 0–1). Alle mål er andeler av bredden
 * [sharp] (det skarpe coveret) og høyden, og [ratio] = høyde / bredde.
 */
class CoverLight(private val ratio: Float, private val sharp: Float, private val lum: (Float, Float) -> Float) {
    /** ([x], [y]) = andel av skjermen, [dim] = Album cover dimming i prosent. */
    fun at(x: Float, y: Float, dim: Int): Float {
        // Uskarpt: beskåret til skjermens form, forstørret 1,15, og jevnet ut
        val u = 0.5f + (x - 0.5f) / 1.15f; val v = 0.5f + (y - 0.5f) * ratio / 1.15f
        var sum = 0f
        for (i in -1..1) for (j in -1..1) sum += lum((u + i * 0.03f).coerceIn(0f, 1f), (v + j * 0.03f).coerceIn(0f, 1f))
        val back = sum / 9 * (1 - CoverRules.overBack(dim))
        // Skarpt: tones inn fra venstre over 38 % av bredden, og ut mot bunnen
        val sx = (x - (1 - sharp)) / sharp
        val m = if (sx <= 0f) 0f else (sx / 0.38f).coerceAtMost(1f) * line(y, 0.82f, 1f, 1f, 0.2f)
        val here = if (m > 0f) lum(sx.coerceIn(0f, 1f), y.coerceIn(0f, 1f)) * (1 - CoverRules.overCover(dim)) else 0f
        val side = if (x < 0.36f) line(x, 0f, 0.36f, 0.70f, 0.50f) else if (x < 0.5f) line(x, 0.36f, 0.5f, 0.50f, 0.10f) else line(x, 0.5f, 1f, 0.10f, 0f)
        val edge = if (y < 0.22f) line(y, 0f, 0.22f, 0.60f, 0f) else line(y, 0.62f, 1f, 0f, 0.95f)
        val left = (1 - side) * (1 - edge)
        return (back * (1 - m) + here * m) * left + TINT * (1 - left)
    }

    /** Det lyseste av noen punkter langs en flate. */
    fun brightest(l: Float, t: Float, r: Float, b: Float, dim: Int): Float {
        var top = 0f
        for (i in 0..4) for (j in 0..2) top = maxOf(top, at(l + (r - l) * i / 4, t + (b - t) * j / 2, dim))
        return top
    }

    /** Toningen er i coverets egen mørke farge, ikke svart. */
    private companion object { const val TINT = 0.1f }

    private fun line(x: Float, x0: Float, x1: Float, y0: Float, y1: Float) = y0 + (y1 - y0) * ((x - x0) / (x1 - x0)).coerceIn(0f, 1f)
}

package no.carlink

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Sveip i kalenderen, uten Android – testet i MonthSwipeTest. En rulleknapp i bilen er et loddrett sveip der musa står (JoyMouseService.scrollAtDot).
 * Ett sveip er høyst én måned, og det avgjøres i det fingeren har gått langt nok: da er det ikke lenger et trykk på det den begynte på.
 */
class MonthSwipe {
    private var x0 = 0f; private var y0 = 0f
    private var spent = true
    /** Forrige skift, når forrige sveip kom, og hvor mange skift samme vei på rad. */
    private var last = 0; private var lastAt = 0L; private var seenAt = 0L; private var row = 0

    fun down(x: Float, y: Float) { x0 = x; y0 = y; spent = false }

    /**
     * Fingeren er i ([x], [y]) når klokka er [now], og siden er [tall] høy. null = kan fortsatt være et trykk. Ellers et sveip: 1 = neste måned
     * (fingeren går opp, «rull ned»), -1 = forrige, 0 = ikke noe skifte (skrått, for tett på det forrige, eller allerede gjort).
     */
    fun move(x: Float, y: Float, now: Long, tall: Int): Int? {
        if (spent) return 0
        val dx = x - x0; val dy = y - y0
        if (hypot(dx, dy) < FAR * tall) return null
        spent = true
        if (abs(dy) < STEEP * abs(dx)) return 0
        val by = if (dy < 0) 1 else -1
        // Den andre veien gjelder med en gang: slik rettes det når den gikk én for langt. Også et sveip som avvises, holder rekken i live
        if (by != last || now - seenAt >= PAUSE_MS) row = 0
        seenAt = now
        if (row > 0 && now - lastAt < (if (row < QUICK) QUICK_MS else CALM_MS)) return 0
        last = by; lastAt = now; row++
        return by
    }

    companion object {
        /** Så langt er et sveip, som del av høyden (36 av 720). Rulleknappens korteste, helt øverst eller nederst på skjermen, er 0,07. */
        const val FAR = 0.05f
        /** Så mye mer loddrett enn vannrett. */
        const val STEEP = 2f
        /** Raske trykk kommer fra ScrollQueue som et sveip hvert 0,23 s. De første skiftene på rad godtas så tett, så ingen av dem går tapt. */
        const val QUICK = 6
        const val QUICK_MS = 200L
        /** Deretter er knappen trolig holdt: annethvert sveip slipper gjennom, så det går an å slippe på den riktige måneden. */
        const val CALM_MS = 450L
        /** Så lenge uten sveip er en ny rekke. Et hold gir sveip hvert 0,23–0,32 s, så rekken varer hele holdet; rolige trykk begynner alltid på nytt. */
        const val PAUSE_MS = 350L
    }
}

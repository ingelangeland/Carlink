package no.carlink

/**
 * Månedsskiftet i kalenderen, uten Android – testet i MonthSlideTest: den nye måneden glir inn fra siden pila peker mot, mens den gamle går ut på den
 * andre. Et nytt skift begynner på nytt med en gang, uansett hvor langt det forrige har kommet.
 */
class MonthSlide {
    /** 1 = neste (inn fra høyre), -1 = forrige. */
    private var way = 0
    private var t = 1f
    val running get() = t < 1f

    /** Fra måneden [old] til [new] (dagen de begynner). Gir false når det er den samme. */
    fun start(old: Int, new: Int): Boolean { way = new.compareTo(old); t = if (way == 0) 1f else 0f; return running }
    /** Det har gått [ms] siden forrige bilde. Et sent bilde hopper ikke langt: da tar glidet heller litt lengre tid. */
    fun step(ms: Long) { t = (t + ms.coerceIn(8, 32) / MS.toFloat()).coerceAtMost(1f) }
    fun stop() { t = 1f }

    /** Hvor langt den har kommet, 0–1: raskt av gårde og rolig stopp, uten sprett. */
    private val far get() = 1 - (1 - t) * (1 - t) * (1 - t)
    /** Der den nye og den gamle står, i bredder fra plassen sin. */
    val new get() = way * (1 - far)
    val old get() = -way * far

    companion object {
        /** Kortere enn 0,23 s, som er det tetteste rulleknappen gir: glidet er ferdig før neste måned kommer. */
        const val MS = 200L
    }
}

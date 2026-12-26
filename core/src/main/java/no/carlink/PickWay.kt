package no.carlink

/**
 * Hvordan et flervalg i menyen velges i Showroom (forslag C, eier 25. desember 2026). Står ved hvert valg i SettingsPanel; gjettes aldri fra teksten.
 */
enum class PickWay {
    /** To muligheter (⇄): ett trykk på raden bytter. */
    SWAP,
    /** Flere uten rekkefølge (›): eget nivå med valgene ved siden av eller under hverandre. */
    LINES,
    /** I rekkefølge, fra minst til mest: eget nivå med én bred slider. */
    SLIDER,
    /** Som [SLIDER], men skrevet fra mest til minst: vises snudd, så mest alltid er til høyre. */
    SLIDER_TURNED;

    val slider get() = this == SLIDER || this == SLIDER_TURNED
}

/**
 * Valgene for én innstilling: hva et trykk velger, og når menyen går tilbake av seg selv. [way] = typen, [count] = antall muligheter, [selected] = den som gjelder
 * (−1 = ingen av dem). Tider i ms.
 */
class PickState(val way: PickWay, val count: Int, selected: Int) {
    companion object {
        /** Linjer: så vidt tid til å se haken flytte seg. */
        const val LINES_MS = 400L
        /** Slider: så lenge uten et nytt valg, så flere lysnivåer kan prøves på rad. */
        const val SLIDER_MS = 2000L
        /** Ett trykk på raden: den andre av to. */
        fun other(selected: Int) = if (selected == 0) 1 else 0
    }

    var selected = selected; private set
    /** Når menyen skal gå tilbake. Null = den venter på et trykk. */
    var closesAt: Long? = null; private set

    /** Muligheten som står på plass [place] (fra venstre, eller ovenfra). */
    fun at(place: Int) = if (way == PickWay.SLIDER_TURNED) count - 1 - place else place
    /** Plassen til den som er valgt, eller −1. */
    val place get() = if (selected < 0) -1 else at(selected)

    /** Trykk på plass [place]. Gir muligheten som skal lagres, eller null når den alt er valgt. Klokken for lukking begynner på nytt uansett. */
    fun press(place: Int, now: Long): Int? {
        closesAt = now + if (way.slider) SLIDER_MS else LINES_MS
        val i = at(place)
        if (i == selected) return null
        selected = i
        return i
    }

    /** Brukeren går videre selv (Tilbake, Meny, Hjem, et annet sted i menyen): ingenting mer skjer. Det som alt er valgt, står. */
    fun leave() { closesAt = null }

    fun due(now: Long) = closesAt?.let { now >= it } ?: false
}

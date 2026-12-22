package no.carlink

/**
 * Hvor mørk skjermen skal være rundt solnedgang og soloppgang: 0 = dagnivå, 1 = nattnivå. Rene regler uten Android, så de kan testes.
 *
 * Kvelden går fra [before] minutter før solnedgang til [glide] minutter etter. Morgenen går fra [glide] minutter før soloppgang til
 * [after] minutter etter. Regnes alltid ut fra klokka, så det stemmer også når bilen slås på midt i overgangen.
 */
class Twilight(private val before: Int, private val after: Int, private val glide: Int) {
    /** [dawn]: det er morgenen som bestemmer nå. */
    data class Now(val dark: Double, val dawn: Boolean)

    /** Sola er nede: minutter siden den gikk ned og til den står opp. */
    fun sunDown(sinceSunset: Int, untilSunrise: Int): Now {
        val evening = (sinceSunset + before).toDouble() / (before + glide)
        val morning = (untilSunrise + after).toDouble() / (after + glide)
        return Now(minOf(evening, morning).coerceIn(0.0, 1.0), morning < evening)
    }

    /** Sola er oppe: minutter til den går ned og siden den sto opp. null = lenger enn [before] / [after], altså uten betydning. */
    fun sunUp(untilSunset: Int?, sinceSunrise: Int?): Now {
        val evening = if (untilSunset == null) 0.0 else (before - untilSunset).toDouble() / (before + glide)
        val morning = if (sinceSunrise == null) 0.0 else (after - sinceSunrise).toDouble() / (after + glide)
        return Now(maxOf(evening, morning).coerceIn(0.0, 1.0), morning > evening)
    }
}

package no.carlink

/** Formen på overgangen mellom dag og natt (Settings → Screen → Brightness). Kvelden og morgenen velges hver for seg (PLAN 2.34). */
object LightCurve {
    /** Navn som sier hva som skjer. */
    val names = listOf("Steady", "Slow, then fast", "Fast, then slow", "Soft at both ends")

    /** Hvor langt overgangen har kommet (0–1) → hvor langt lyset har endret seg (0–1). */
    fun shape(curve: Int, x: Double) = when (curve) {
        1 -> x * x                              // endrer seg lite først, mest mot slutten
        2 -> 1 - (1 - x) * (1 - x)              // endrer seg mest med en gang
        3 -> x * x * (3 - 2 * x)                // rolig – raskest i midten – rolig
        else -> x                               // jevnt
    }

    /**
     * Kurven om morgenen. [chosen] = valgt av eieren, null til det er gjort. Da gjelder det gamle: kvelden baklengs i tid («Slow, then fast» blir
     * «Fast, then slow»), eller den samme som kvelden når [same] var slått på.
     */
    fun morning(chosen: Int?, evening: Int, same: Boolean) = chosen?.coerceIn(names.indices)
        ?: if (same) evening else when (evening) { 1 -> 2; 2 -> 1; else -> evening }

    /** Hvor mørkt det skal være når klokka sier [x] (0 = dag, 1 = natt). Om morgenen går x fra 1 mot 0, og formen regnes fra natt. */
    fun dark(x: Double, dawn: Boolean, evening: Int, morning: Int) = if (dawn) 1 - shape(morning, 1 - x) else shape(evening, x)
}

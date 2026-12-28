package no.carlink

/**
 * Knappene på kart/musikk-siden, på 1920 × 720 (eier, 28. desember 2026, PLAN 2.68, løsning 3): de står på nøyaktig samme sted i alle visningene, så musa
 * kan stå stille mens det trykkes flere ganger. I bare kart vises bare Music, i bare musikk bare Map.
 */
object PageKeys {
    class Spot(val x: Int, val y: Int, val w: Int, val h: Int)
    private fun round(midX: Int, d: Int) = Spot(midX - d / 2, 540 - d / 2, d, d)

    val map = Spot(1484, 612, 104, 92)
    val music = Spot(1588, 612, 104, 92)
    val play = round(1588, 110)
    val prev = round(1451, 92)
    val next = round(1725, 92)
    val songs = Spot(1536, 48, 140, 72)
    val favorites = Spot(1692, 48, 176, 72)
    /** Songs- og Favorites-listene: under de to øverste knappene, og over Map og Music. */
    const val LIST_TOP = 132
    const val LIST_END = 600

    fun hasMap(v: MusicView) = v.moreMap() != v
    fun hasMusic(v: MusicView) = v.moreMusic() != v
}

/**
 * Knappen som nettopp ga siste steget (Map fram til bare kart), er borte, og under den ligger Google Maps. Stedet tar derfor imot trykk uten å gjøre noe til
 * [REST_MS] etter det siste trykket der. Bare etter et trykk på knappen selv, aldri når siden åpnes i den visningen.
 */
class SpentKey {
    private var last = NEVER
    /** Trykket på knappen ga dette steget. [left]: den kan fortsatt gjøre mer. */
    fun stepped(left: Boolean, now: Long) { last = if (left) NEVER else now }
    /** Visningen er endret på en annen måte. */
    fun clear() { last = NEVER }
    fun rests(now: Long) = last != NEVER && now - last < REST_MS
    /** Et trykk på stedet mens det hviler. */
    fun again(now: Long) { if (rests(now)) last = now }
    /** Så lenge er det igjen. */
    fun left(now: Long) = if (rests(now)) REST_MS - (now - last) else 0L

    companion object { const val REST_MS = 1_000L; private const val NEVER = -1L }
}

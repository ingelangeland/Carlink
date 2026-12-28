package no.carlink

/** Hvor en liste skal stå rullet når den er bygget på nytt, uten Android – testet i ListPlaceTest. */
object ListPlace {
    /**
     * Lista sto rullet til [y] med radene [old], og har nå radene [new]. [oldTops] og [newTops] er der hver rad begynner. Raden øverst på skjermen blir
     * stående der den sto, også når noe er kommet til eller borte over den. Er den selv borte, gjelder den neste som er igjen. Øverst er øverst.
     */
    fun keep(old: List<Any>, oldTops: IntArray, new: List<Any>, newTops: IntArray, y: Int): Int {
        if (y <= 0) return 0
        val at = HashMap<Any, Int>(new.size * 2); for (i in new.indices.reversed()) at[new[i]] = i
        val first = old.indices.lastOrNull { oldTops[it] <= y } ?: return y
        for (i in first until old.size) at[old[i]]?.let { return maxOf(0, newTops[it] + if (i == first) y - oldTops[i] else 0) }
        return y
    }
}

package no.carlink

import kotlin.math.abs

/** Er to små utgaver av bilder (samme størrelse, ARGB) det samme motivet? Samme cover i ny oppløsning skal ikke gi en ny overgang. */
object SamePicture {
    /** Største gjennomsnittlige forskjell per farge (0–255): skalering og JPEG gir 1–3, et annet cover mye mer. */
    private const val LIMIT = 5

    fun same(a: IntArray?, b: IntArray?): Boolean {
        if (a == null || b == null || a.isEmpty() || a.size != b.size) return false
        var sum = 0L
        for (i in a.indices) for (shift in intArrayOf(0, 8, 16)) sum += abs((a[i] shr shift and 0xFF) - (b[i] shr shift and 0xFF))
        return sum <= LIMIT * 3L * a.size
    }
}

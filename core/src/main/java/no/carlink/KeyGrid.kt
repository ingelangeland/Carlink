package no.carlink

/**
 * Hvilken tast et sted på CarLink-tastaturet hører til. Magneten er av der, og 28. desember måtte prikken stå helt inne på tasten: et trykk i
 * mellomrommet ga ingenting. Nå er hele flaten delt mellom tastene, og [margin] utenfor ytterkanten hører også til den nærmeste.
 * [line] skiller forslagsraden fra tastene, midt i mellomrommet: ingen av dem tar trykk fra den andre.
 */
class KeyGrid(private val keys: List<SnapLogic.Box>, private val margin: Float, private val line: Float) {
    companion object {
        /** Andel av skjermens bredde og høyde (før 28. desember: 0,50 og 0,58). */
        const val WIDTH = 0.62f
        const val HEIGHT = 0.64f
        /** Det tonede feltet over forslagsraden. Trykk der går til appen. */
        const val TOP_DP = 34
        const val MARGIN_DP = 24

        fun nearest(boxes: List<SnapLogic.Box>, x: Float, y: Float, margin: Float): Int {
            var best = -1; var d = margin
            for (i in boxes.indices) { val n = boxes[i].distance(x, y); if (n < d || n == d && best < 0) { best = i; d = n } }
            return best
        }
        /** Stedet som skal trykkes: det samme når det er inne på tasten, ellers like innenfor kanten. */
        fun inside(b: SnapLogic.Box, x: Float, y: Float): Pair<Float, Float> =
            if (b.distance(x, y) == 0f && x < b.r && y < b.b) x to y else x.coerceIn(b.l + 3f, b.r - 3f) to y.coerceIn(b.t + 3f, b.b - 3f)
    }
    /** Er stedet på forslagsraden? Bare når det er forslag der; ellers hører den til øverste rad. */
    fun onWords(y: Float, words: Boolean) = words && y < line
    private val from = (keys.minOfOrNull { it.l } ?: 0f) - margin
    private val to = (keys.maxOfOrNull { it.r } ?: 0f) + margin
    fun key(x: Float, y: Float, words: Boolean) = if (onWords(y, words) || x < from || x > to) -1 else nearest(keys, x, y, Float.MAX_VALUE)
}

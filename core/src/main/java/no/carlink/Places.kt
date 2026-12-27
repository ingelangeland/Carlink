package no.carlink

import kotlin.math.abs

/** En av CarLinks egne sider: plassene til knappene, lest rett fra visningene. [window] = Androids nummer på vinduet den er i. */
class PagePlaces(val window: Int, val buttons: List<SnapLogic.Box>)

/**
 * Plassene musa kan treffe, satt sammen av vinduene på skjermen.
 *
 * Android 9 husker plassene i et mellomlager hos den som spør, og tømmer det sikkert bare når et vindu kommer, går eller får fokus. Skiftes en side
 * inne i vinduet, kunne musa derfor ha plassene fra siden før i 20 s (bil-økt 4, 26. desember 2026). CarLinks egen side leses derfor rett fra
 * visningene; alle andre vinduer leses som før.
 */
object Places {
    /** Et vindu, det øverste først. [read] = knappene Android kjenner i det; null = det skal hoppes over (prikken, dempingen). */
    class Window(val id: Int, val area: SnapLogic.Box, val read: () -> List<SnapLogic.Box>?)
    /** [mine] = de av [boxes] som er på CarLinks egen side. [over] = vinduene som ligger over den; null = siden er ikke på skjermen. */
    class Found(val boxes: List<SnapLogic.Box>, val mine: List<SnapLogic.Box>, val over: List<SnapLogic.Box>?, private val area: SnapLogic.Box? = null) {
        /** Er (x, y) på CarLinks egen side, uten noe annet vindu over den enn Androids linjer i kanten? Da gjelder magneten «lys, ikke dra». */
        fun clear(x: Float, y: Float) = area != null && over != null && !free(listOf(area), x, y) &&
            over.all { it.b - it.t <= BAR && it.r - it.l >= area.r - area.l } && free(over, x, y)
    }
    /** Høyere enn dette er det ikke statuslinja (77 punkter på bilskjermen) eller navigasjonslinja. */
    private const val BAR = 100f

    private const val MANY = 400

    /** [own] = nummeret på vinduet med CarLinks egen side. [page] = det som står der nå, eller null: da gjelder det Android sier. */
    fun find(windows: Sequence<Window>, own: Int?, page: PagePlaces?): Found {
        val all = ArrayList<SnapLogic.Box>(256); val covers = ArrayList<SnapLogic.Box>(8)
        var mine: List<SnapLogic.Box> = emptyList(); var over: List<SnapLogic.Box>? = null; var area: SnapLogic.Box? = null
        for (w in windows) {
            val b = (if (page != null && page.window == w.id) page.buttons else w.read()) ?: continue
            val seen = b.filter { free(covers, it) }          // ikke skjult av et vindu over
            if (w.id == own) { mine = seen; over = covers.toList(); area = w.area }
            all += seen
            covers += w.area
            if (all.size > MANY) break
        }
        return Found(all, mine, over, area)
    }

    /** Er midten av [b] fri for vinduene i [covers]? */
    fun free(covers: List<SnapLogic.Box>, b: SnapLogic.Box) = free(covers, ((b.l + b.r).toInt() shr 1).toFloat(), ((b.t + b.b).toInt() shr 1).toFloat())
    fun free(covers: List<SnapLogic.Box>, x: Float, y: Float) = covers.none { x >= it.l && x < it.r && y >= it.t && y < it.b }

    /** Hvor mange av [list] som ikke finnes i [real]. */
    fun wrong(list: List<SnapLogic.Box>, real: List<SnapLogic.Box>) = list.count { stands(it, real) == null }
    fun stands(b: SnapLogic.Box, real: List<SnapLogic.Box>, slack: Float = 3f) =
        real.firstOrNull { abs(it.l - b.l) <= slack && abs(it.t - b.t) <= slack && abs(it.r - b.r) <= slack && abs(it.b - b.b) <= slack }
}

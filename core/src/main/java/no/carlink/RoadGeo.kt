package no.carlink

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * Ren geometri for vegdata fra Statens vegvesen (NVDB): veglinjer, avstand, retning og «hvilken veg
 * kjører jeg på». Ingen Android her, så alt kan testes automatisk på GitHub.
 *
 * NVDB gir linjene som WKT i WGS84 med rekkefølgen «breddegrad lengdegrad høyde».
 */
object RoadGeo {
    data class Pt(val lat: Double, val lon: Double)

    enum class Kind { SPEED, TUNNEL }

    /** Én strekning fra vegdatabasen: fartsgrense (km/h) eller tunnelløp (navn), med linjen. */
    class Line(val kind: Kind, val value: Int, val name: String, val pts: List<Pt>) {
        val minLat = pts.minOf { it.lat }; val maxLat = pts.maxOf { it.lat }
        val minLon = pts.minOf { it.lon }; val maxLon = pts.maxOf { it.lon }
    }

    /** Beste treff: strekningen, avstanden dit (m), retningen på vegen der, og avviket fra kjøreretningen. */
    data class Match(val line: Line, val dist: Double, val roadBearing: Double, val headingDiff: Double) {
        /** Poeng: lavere er bedre. Retningsavvik teller halvparten så mye som meter. */
        val score get() = dist + headingDiff * 0.5
    }

    // ---------------------------------------------------------------- WKT

    // Laget én gang: før ble mønsteret laget på nytt for hvert punkt (tusenvis per område som lastes ned)
    private val PART = Regex("""\(([^()]*)\)""")
    private val SPACES = Regex("\\s+")

    /** «LINESTRING Z (lat lon h, …)» eller «MULTILINESTRING Z ((…),(…))» → linjer (minst to punkter). */
    fun parseWkt(wkt: String): List<List<Pt>> {
        val start = wkt.indexOf('(')
        if (start < 0) return emptyList()
        val body = wkt.substring(start)
        val parts = if (wkt.trimStart().uppercase().startsWith("MULTILINESTRING"))
            PART.findAll(body).map { it.groupValues[1] }.toList()
        else listOf(body.trim().removePrefix("(").removeSuffix(")"))
        return parts.mapNotNull { part ->
            val pts = part.split(',').mapNotNull { c ->
                val n = c.trim().split(SPACES)
                val lat = n.getOrNull(0)?.toDoubleOrNull(); val lon = n.getOrNull(1)?.toDoubleOrNull()
                if (lat == null || lon == null) null else Pt(lat, lon)
            }
            pts.takeIf { it.size >= 2 }
        }
    }

    // ---------------------------------------------------------------- avstand og retning

    private const val M_PER_DEG_LAT = 110_574.0
    private const val M_PER_DEG_LON_EQ = 111_320.0

    /** Kompassretning fra a til b i grader (0 = nord, 90 = øst). */
    fun bearing(a: Pt, b: Pt): Double {
        val dx = (b.lon - a.lon) * M_PER_DEG_LON_EQ * cos(a.lat * PI / 180)
        val dy = (b.lat - a.lat) * M_PER_DEG_LAT
        return (atan2(dx, dy) * 180 / PI + 360) % 360
    }

    /** Minste vinkel mellom to retninger (0–180). */
    fun angleDiff(a: Double, b: Double): Double { val d = abs(a - b) % 360; return if (d > 180) 360 - d else d }

    /** Avvik mellom kjøreretning og en veg som kan kjøres begge veier (0–90). */
    fun roadDiff(heading: Double, road: Double): Double { val d = angleDiff(heading, road); return if (d > 90) 180 - d else d }

    /** Avstand i meter mellom to punkter (flat tilnærming – nøyaktig nok innenfor noen km). */
    fun distance(a: Pt, b: Pt): Double {
        val dx = (b.lon - a.lon) * M_PER_DEG_LON_EQ * cos((a.lat + b.lat) / 2 * PI / 180)
        val dy = (b.lat - a.lat) * M_PER_DEG_LAT
        return sqrt(dx * dx + dy * dy)
    }

    /** Punktet [meters] meter fra [p] i retning [bearingDeg]. */
    fun destination(p: Pt, bearingDeg: Double, meters: Double): Pt {
        val r = bearingDeg * PI / 180
        val dLat = meters * cos(r) / M_PER_DEG_LAT
        val dLon = meters * kotlin.math.sin(r) / (M_PER_DEG_LON_EQ * cos(p.lat * PI / 180))
        return Pt(p.lat + dLat, p.lon + dLon)
    }

    /** Avstand fra p til strekningen a–b (m) og vegens retning der. */
    fun toSegment(p: Pt, a: Pt, b: Pt): Pair<Double, Double> {
        val k = M_PER_DEG_LON_EQ * cos(p.lat * PI / 180)
        val ax = (a.lon - p.lon) * k; val ay = (a.lat - p.lat) * M_PER_DEG_LAT
        val bx = (b.lon - p.lon) * k; val by = (b.lat - p.lat) * M_PER_DEG_LAT
        val dx = bx - ax; val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0)
        val cx = ax + t * dx; val cy = ay + t * dy
        return sqrt(cx * cx + cy * cy) to bearing(a, b)
    }

    // ---------------------------------------------------------------- forenkling

    /**
     * Tar bort punkter som ikke endrer vegen mer enn [tol] meter (Douglas–Peucker). Svingene beholdes.
     * (NVDBs egen forenkling, «geometritoleranse», må ikke brukes: med breddegrader regnes den i grader, og
     * hver veg ble en rett strek fra start til slutt – da fant ikke skiltet vegen du kjørte på.)
     */
    fun simplify(pts: List<Pt>, tol: Double = 1.0): List<Pt> {
        if (pts.size < 3) return pts
        val keep = BooleanArray(pts.size); keep[0] = true; keep[pts.size - 1] = true
        val stack = ArrayDeque<IntArray>(); stack.add(intArrayOf(0, pts.size - 1))
        while (stack.isNotEmpty()) {
            val (a, b) = stack.removeLast()
            var far = -1; var farD = tol
            for (i in a + 1 until b) { val d = toSegment(pts[i], pts[a], pts[b]).first; if (d > farD) { farD = d; far = i } }
            if (far > 0) { keep[far] = true; stack.add(intArrayOf(a, far)); stack.add(intArrayOf(far, b)) }
        }
        return pts.filterIndexed { i, _ -> keep[i] }
    }

    /** Bare de delene av linjen som er innenfor ruten (en fartsgrense kan være mange kilometer lang). */
    fun clip(pts: List<Pt>, minLat: Double, minLon: Double, maxLat: Double, maxLon: Double): List<List<Pt>> {
        val out = ArrayList<List<Pt>>(); var run = ArrayList<Pt>()
        for (i in 0 until pts.size - 1) {
            val a = pts[i]; val b = pts[i + 1]
            val hit = maxOf(a.lat, b.lat) >= minLat && minOf(a.lat, b.lat) <= maxLat && maxOf(a.lon, b.lon) >= minLon && minOf(a.lon, b.lon) <= maxLon
            if (hit) { if (run.isEmpty()) run.add(a); run.add(b) }
            else if (run.isNotEmpty()) { out.add(run); run = ArrayList() }
        }
        if (run.isNotEmpty()) out.add(run)
        return out
    }

    // ---------------------------------------------------------------- kartmatching

    /**
     * Strekningene nærmest [p] som passer med kjøreretningen, best først.
     * [heading] = null (står stille / ukjent retning): bare avstanden teller.
     */
    fun candidates(lines: List<Line>, p: Pt, heading: Double?, maxDist: Double = 30.0, maxAngle: Double = 40.0): List<Match> {
        val padLat = maxDist / M_PER_DEG_LAT
        val padLon = maxDist / (M_PER_DEG_LON_EQ * cos(p.lat * PI / 180))
        val out = ArrayList<Match>()
        for (l in lines) {
            if (p.lat < l.minLat - padLat || p.lat > l.maxLat + padLat || p.lon < l.minLon - padLon || p.lon > l.maxLon + padLon) continue
            var best: Match? = null
            for (i in 0 until l.pts.size - 1) {
                val (d, brg) = toSegment(p, l.pts[i], l.pts[i + 1])
                if (d > maxDist) continue
                val diff = if (heading == null) 0.0 else roadDiff(heading, brg)
                if (diff > maxAngle) continue
                val m = Match(l, d, brg, diff)
                if (best == null || m.score < best.score) best = m
            }
            if (best != null) out += best
        }
        out.sortBy { it.score }
        return out
    }

    /** Korteste avstand fra [p] til linjen (m), høyst [cap]. Linjer langt unna avvises på rammen først – billig. */
    fun distToLine(l: Line, p: Pt, cap: Double = TRACK_CAP_M): Double {
        val padLat = cap / M_PER_DEG_LAT
        val k = M_PER_DEG_LON_EQ * cos(p.lat * PI / 180)
        val padLon = cap / k
        if (p.lat < l.minLat - padLat || p.lat > l.maxLat + padLat || p.lon < l.minLon - padLon || p.lon > l.maxLon + padLon) return cap
        var best2 = cap * cap
        for (i in 0 until l.pts.size - 1) {
            val a = l.pts[i]; val b = l.pts[i + 1]
            val ax = (a.lon - p.lon) * k; val ay = (a.lat - p.lat) * M_PER_DEG_LAT
            val dx = (b.lon - p.lon) * k - ax; val dy = (b.lat - p.lat) * M_PER_DEG_LAT - ay
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0)
            val cx = ax + t * dx; val cy = ay + t * dy
            val d2 = cx * cx + cy * cy
            if (d2 < best2) best2 = d2
        }
        return sqrt(best2)
    }

    const val TRACK_CAP_M = 60.0

    /**
     * Som Google Maps (eier, 19. desember): velg vegen som passer hele sporet de siste sekundene, ikke bare siste punkt.
     * [track] = de siste posisjonene (uten den nye). Avstanden for hvert treff blir halvt siste punkt, halvt snittet av sporet,
     * så en GPS-hopp mot en parallell veg ikke vinner. Bare når det er flere veger å velge mellom.
     */
    fun withTrack(c: List<Match>, track: List<Pt>): List<Match> {
        if (c.size < 2 || track.size < 2) return c
        return c.map { m ->
            var sum = 0.0
            for (p in track) sum += distToLine(m.line, p)
            m.copy(dist = (m.dist + sum / track.size) / 2)
        }.sortedBy { it.score }
    }

    fun match(lines: List<Line>, p: Pt, heading: Double?, maxDist: Double = 30.0, maxAngle: Double = 40.0): Match? =
        candidates(lines, p, heading, maxDist, maxAngle).firstOrNull()
}

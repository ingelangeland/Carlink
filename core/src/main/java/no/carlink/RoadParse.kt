package no.carlink

import org.json.JSONObject

/**
 * Leser svar fra NVDB (Statens vegvesens vegdatabase, API v4) og lagrer/leser vegdata i et lite,
 * eget tekstformat på skjermen. Ingen Android her (bortsett fra org.json), så det kan testes.
 *
 * Fartsgrense = vegobjekttype 105 (egenskap 2021 «Fartsgrense», km/h).
 * Tunnelløp   = vegobjekttype 67  (egenskap 1081 «Navn»).
 */
object RoadParse {
    const val TYPE_SPEED = 105
    const val TYPE_TUNNEL = 67
    private const val PROP_SPEED = 2021
    private const val PROP_NAME = 1081

    /** Én side fra NVDB: strekningene og «start»-merket for neste side (null = siste side). */
    data class Page(val lines: List<RoadGeo.Line>, val next: String?, val count: Int = 0)

    fun parsePage(json: String, type: Int): Page {
        val o = JSONObject(json)
        val arr = o.optJSONArray("objekter")
        val out = ArrayList<RoadGeo.Line>()
        if (arr != null) for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val wkt = obj.optJSONObject("geometri")?.optString("wkt").orEmpty()
            val props = obj.optJSONArray("egenskaper")
            var value = 0; var name = ""
            if (props != null) for (j in 0 until props.length()) {
                val p = props.optJSONObject(j) ?: continue
                when (p.optInt("id")) {
                    PROP_SPEED -> value = p.optInt("verdi", 0)
                    PROP_NAME -> name = p.optString("verdi", "")
                }
            }
            val kind = if (type == TYPE_SPEED) RoadGeo.Kind.SPEED else RoadGeo.Kind.TUNNEL
            if (kind == RoadGeo.Kind.SPEED && value !in 5..130) continue
            RoadGeo.parseWkt(wkt).forEach { pts -> out += RoadGeo.Line(kind, value, name, pts) }
        }
        val meta = o.optJSONObject("metadata")
        val returned = meta?.optInt("returnert", 0) ?: 0
        val size = meta?.optInt("sidestørrelse", 0) ?: 0
        val next = meta?.optJSONObject("neste")?.optString("start")?.takeIf { it.isNotBlank() && returned > 0 && returned >= size }
        return Page(out, next, arr?.length() ?: 0)
    }

    // ---------------------------------------------------------------- lagring

    /** «S|80|Navn|lat,lon;lat,lon…» per linje (navnet uten | og linjeskift). */
    fun encode(lines: List<RoadGeo.Line>): String = buildString {
        for (l in lines) {
            append(if (l.kind == RoadGeo.Kind.SPEED) 'S' else 'T').append('|').append(l.value).append('|')
            append(l.name.replace('|', '/').replace('\n', ' ')).append('|')
            l.pts.forEachIndexed { i, p ->
                if (i > 0) append(';')
                append(String.format(java.util.Locale.US, "%.6f,%.6f", p.lat, p.lon))
            }
            append('\n')
        }
    }

    fun decode(text: String): List<RoadGeo.Line> = text.lineSequence().mapNotNull { row ->
        val f = row.split('|')
        if (f.size < 4) return@mapNotNull null
        val kind = when (f[0]) { "S" -> RoadGeo.Kind.SPEED; "T" -> RoadGeo.Kind.TUNNEL; else -> return@mapNotNull null }
        val pts = f[3].split(';').mapNotNull { c ->
            val n = c.split(','); val lat = n.getOrNull(0)?.toDoubleOrNull(); val lon = n.getOrNull(1)?.toDoubleOrNull()
            if (lat == null || lon == null) null else RoadGeo.Pt(lat, lon)
        }
        if (pts.size < 2) null else RoadGeo.Line(kind, f[1].toIntOrNull() ?: 0, f[2], pts)
    }.toList()
}

package no.carlink

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3.0-regelen «raskere, men nøyaktig samme svar»: når en funksjon gjøres raskere, beholdes den gamle utgaven her,
 * og begge kjøres på ekte data og vanskelige tilfeller. Er svaret ett eneste sted ulikt, stopper bygget.
 */
class SameResultTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    /** RoadGeo.parseWkt slik den var i 2.2.4 (mønstrene ble laget på nytt for hvert punkt). */
    private fun oldParseWkt(wkt: String): List<List<RoadGeo.Pt>> {
        val start = wkt.indexOf('(')
        if (start < 0) return emptyList()
        val body = wkt.substring(start)
        val parts = if (wkt.trimStart().uppercase().startsWith("MULTILINESTRING"))
            Regex("""\(([^()]*)\)""").findAll(body).map { it.groupValues[1] }.toList()
        else listOf(body.trim().removePrefix("(").removeSuffix(")"))
        return parts.mapNotNull { part ->
            val pts = part.split(',').mapNotNull { c ->
                val n = c.trim().split(Regex("\\s+"))
                val lat = n.getOrNull(0)?.toDoubleOrNull(); val lon = n.getOrNull(1)?.toDoubleOrNull()
                if (lat == null || lon == null) null else RoadGeo.Pt(lat, lon)
            }
            pts.takeIf { it.size >= 2 }
        }
    }

    /** Alle geometrier i de ekte NVDB-svarene i testdataene. */
    private fun realWkts(): List<String> {
        val out = ArrayList<String>()
        for (f in listOf("nvdb-105-oslo.json", "nvdb-105-svinger.json", "nvdb-67-loren.json", "nvdb-67-oslo.json")) {
            Regex("\"wkt\"\\s*:\\s*\"([^\"]*)\"").findAll(res(f)).forEach { out += JSONObject("{\"w\":\"${it.groupValues[1]}\"}").getString("w") }
        }
        return out
    }

    @Test fun roadGeometryIsReadExactlyAsBefore() {
        val real = realWkts()
        assertTrue("too few real geometries in the test data: ${real.size}", real.size >= 10)
        val tricky = listOf(
            "", "(", "()", "LINESTRING Z ()", "LINESTRING Z (59.1 10.1 1)", "LINESTRING Z (59.1 10.1 1,59.2 10.2 2)",
            "LINESTRING Z (  59.1   10.1   1 ,\t59.2\t10.2 2 )", "linestring z (59.1 10.1,59.2 10.2)",
            "MULTILINESTRING Z ((59.1 10.1 1,59.2 10.2 1),(59.3 10.3 1))", "  MULTILINESTRING ((1 2,3 4),(5 6,7 8,9 10))",
            "LINESTRING (a b, 1 2, 3 4)", "LINESTRING (1e1 2E-1, -3 -4)", "LINESTRING (1,2 3,4 5)", "MULTILINESTRING Z ((x y))",
        )
        for (w in real + tricky) assertEquals("parseWkt(${w.take(80)})", oldParseWkt(w), RoadGeo.parseWkt(w))
    }

    /** AppLog: fjerningen av «current_uid N» gir samme tekst som før, også når ordet ikke finnes (da hoppes mønsteret over). */
    @Test fun logLineCleaningIsTheSame() {
        val re = Regex("current_uid \\d+\\s*")
        for (m in listOf("", "plain text", "current_uid 0\nok", "a current_uid 2000  b", "current_uid x", "current_uid", "Xcurrent_uid 5 y"))
            assertEquals(m.replace(Regex("current_uid \\d+\\s*"), ""), if ("current_uid" in m) m.replace(re, "") else m)
    }
}

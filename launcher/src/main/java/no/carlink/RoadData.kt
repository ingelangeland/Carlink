package no.carlink

import android.content.Context
import android.os.SystemClock
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Vegdata (fartsgrenser og tunneler) fra Statens vegvesens vegdatabase NVDB, delt i ruter på ca.
 * 2,2 × 2,2 km. Rutene rundt bilen og litt foran lastes ned etter hvert som du kjører (via telefonens
 * nett), lagres på skjermen og brukes uten nett i 30 dager før de hentes på nytt.
 * Bare de nærmeste rutene ligger i minnet. Data: © Statens vegvesen, NLOD.
 */
object RoadData {
    private const val API = "https://nvdbapiles.atlas.vegvesen.no/vegobjekter/api/v4/vegobjekter/"
    private const val TILE_LAT = 0.02
    private const val TILE_LON = 0.04
    private const val MAX_AGE_MS = 30L * 86_400_000L
    private const val MEMORY_TILES = 48
    /** Versjon på det som er lagret. v1 (t.o.m. 1.0.192) hadde svingete veger som rette streker og hentes på nytt. */
    private const val HEAD = "v2 "

    private class Tile(val lines: List<RoadGeo.Line>, val fetchedAt: Long)

    private val memory = object : LinkedHashMap<String, Tile>(16, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Tile>) = size > MEMORY_TILES
    }
    private val failedAt = ConcurrentHashMap<String, Long>()
    private val queued = ConcurrentHashMap.newKeySet<String>()
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "carlink-roads").apply { priority = Thread.MIN_PRIORITY; isDaemon = true } }
    @Volatile var lastDownload = ""; private set

    private fun dir(ctx: Context) = File(ctx.filesDir, "roads").apply { mkdirs() }
    private fun key(ty: Int, tx: Int) = "${ty}_$tx"
    private fun tileOf(p: RoadGeo.Pt) = Math.floor(p.lat / TILE_LAT).toInt() to Math.floor(p.lon / TILE_LON).toInt()

    /** Strekningene i ruten der [p] ligger og de åtte rundt. Ruter som ikke er hentet ennå, bestilles. */
    fun around(ctx: Context, p: RoadGeo.Pt, ahead: RoadGeo.Pt?): List<RoadGeo.Line> {
        val (ty, tx) = tileOf(p)
        val out = ArrayList<RoadGeo.Line>()
        // Rekkefølge for nedlasting: ruten bilen er i, så ruten ca. 1,5 km foran, så de rundt
        tile(ctx, ty, tx)?.let { out += it.lines }
        ahead?.let { a -> val (ay, ax) = tileOf(a); tile(ctx, ay, ax) }
        for (dy in -1..1) for (dx in -1..1) if (dy != 0 || dx != 0) tile(ctx, ty + dy, tx + dx)?.let { out += it.lines }
        ahead?.let { a ->
            val (ay, ax) = tileOf(a); for (dy in -1..1) for (dx in -1..1) tile(ctx, ay + dy, ax + dx)
            // Og tre ganger så langt fram, så vegen alltid er klar i god tid (mengden data betyr ikke noe – eier, 11. desember)
            val (fy, fx) = tileOf(RoadGeo.destination(p, RoadGeo.bearing(p, a), 4500.0)); tile(ctx, fy, fx)
        }
        return out
    }

    /** Hent rutene rundt [p] på forhånd (f.eks. enden av en tunnel). */
    fun prefetch(ctx: Context, p: RoadGeo.Pt) {
        val (ty, tx) = tileOf(p)
        for (dy in -1..1) for (dx in -1..1) tile(ctx, ty + dy, tx + dx)
    }

    /** Har vi vegdata for ruten der [p] ligger? */
    fun has(p: RoadGeo.Pt): Boolean { val (ty, tx) = tileOf(p); return synchronized(memory) { memory.containsKey(key(ty, tx)) } }

    private fun tile(ctx: Context, ty: Int, tx: Int): Tile? {
        val k = key(ty, tx)
        synchronized(memory) { memory[k] }?.let { t ->
            if (System.currentTimeMillis() - t.fetchedAt > MAX_AGE_MS) fetch(ctx, ty, tx)
            return t
        }
        // Fra lagringen på skjermen
        val f = File(dir(ctx), "t_$k.txt")
        if (f.exists()) {
            val t = runCatching {
                val text = f.readText()
                val head = text.substringBefore('\n')
                // Gammel utgave: bruk den til den nye er hentet (tidspunkt 0 = for gammel)
                Tile(RoadParse.decode(text.substringAfter('\n')), if (head.startsWith(HEAD)) head.removePrefix(HEAD).toLong() else 0L)
            }.getOrNull()
            if (t != null) {
                synchronized(memory) { memory[k] = t }
                if (System.currentTimeMillis() - t.fetchedAt > MAX_AGE_MS) fetch(ctx, ty, tx)
                return t
            }
        }
        fetch(ctx, ty, tx)
        return null
    }

    private fun fetch(ctx: Context, ty: Int, tx: Int) {
        val k = key(ty, tx)
        if (!queued.add(k)) return
        val failed = failedAt[k]
        if (failed != null && SystemClock.elapsedRealtime() - failed < 120_000) { queued.remove(k); return }
        val app = ctx.applicationContext
        worker.execute {
            try {
                val t0 = SystemClock.elapsedRealtime()
                val bbox = String.format(java.util.Locale.US, "%.4f,%.4f,%.4f,%.4f",
                    tx * TILE_LON, ty * TILE_LAT, (tx + 1) * TILE_LON, (ty + 1) * TILE_LAT)
                // Fartsgrensene: bare delen i og like rundt ruten. Tunnelene: hele (endene brukes til å hente neste område)
                val pLat = 0.003; val pLon = 0.006
                val lines = download(RoadParse.TYPE_SPEED, bbox).flatMap { l ->
                    RoadGeo.clip(l.pts, ty * TILE_LAT - pLat, tx * TILE_LON - pLon, (ty + 1) * TILE_LAT + pLat, (tx + 1) * TILE_LON + pLon)
                        .map { RoadGeo.Line(l.kind, l.value, l.name, RoadGeo.simplify(it)) }
                } + download(RoadParse.TYPE_TUNNEL, bbox).map { l -> RoadGeo.Line(l.kind, l.value, l.name, RoadGeo.simplify(l.pts)) }
                val now = System.currentTimeMillis()
                val text = "$HEAD$now\n" + RoadParse.encode(lines)
                File(dir(app), "t_$k.txt").writeText(text)
                synchronized(memory) { memory[k] = Tile(lines, now) }
                failedAt.remove(k)
                val tunnels = lines.count { it.kind == RoadGeo.Kind.TUNNEL }
                lastDownload = "area $k: ${lines.size - tunnels} speed limits, $tunnels tunnels"
                AppLog.i("road", "downloaded $lastDownload (${text.length / 1024} kB, ${SystemClock.elapsedRealtime() - t0} ms)")
            } catch (e: Exception) {
                failedAt[k] = SystemClock.elapsedRealtime()
                AppLog.w("road", "download of area $k failed: ${e.message ?: e.javaClass.simpleName} – tries again in 2 min")
            } finally { queued.remove(k) }
        }
    }

    private fun download(type: Int, bbox: String): List<RoadGeo.Line> {
        val out = ArrayList<RoadGeo.Line>()
        var start: String? = null
        for (page in 0 until 10) {
            val url = API + type + "?srid=4326&kartutsnitt=" + bbox + "&inkluder=geometri,egenskaper&inkluder_egenskaper=basis" +
                "&antall=1000" + (start?.let { "&start=" + java.net.URLEncoder.encode(it, "UTF-8") } ?: "")
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 30_000
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("X-Client", "CarLink")
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            val p = RoadParse.parsePage(c.inputStream.bufferedReader().use { it.readText() }, type)
            out += p.lines
            start = p.next ?: break
        }
        return out
    }

    /** Til visning: hvor mange områder som er lagret og hvor mye plass de tar. */
    fun summary(ctx: Context): String {
        val files = dir(ctx).listFiles { f -> f.name.startsWith("t_") }.orEmpty()
        val kb = files.sumOf { it.length() } / 1024
        return "${files.size} areas saved (${if (kb > 1024) "${kb / 1024} MB" else "$kb kB"})" +
            (lastDownload.takeIf { it.isNotBlank() }?.let { " · last: $it" } ?: "")
    }

    fun clear(ctx: Context) {
        synchronized(memory) { memory.clear() }
        dir(ctx).listFiles()?.forEach { it.delete() }
        AppLog.i("road", "road data cleared by user")
    }
}

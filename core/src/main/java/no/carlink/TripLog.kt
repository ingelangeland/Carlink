package no.carlink

import java.io.File
import java.util.Locale

/**
 * Tall til turoppsummeringen som ikke står i loggen: forsinkelsen på hver melding fra bilen, og trykkene med musa.
 * Bare telling i minnet; [TripLog] henter og nullstiller når loggen skrives.
 */
object TripCounts {
    /** 0–199 ms hver for seg, deretter 200–699 ms i trinn på 10 ms, og sist 700 ms eller mer. */
    private val lags = IntArray(251)
    private var worst = 0L
    private var offset: Long? = null
    private var skipUntil = 0L
    private var taps = 0
    private var misses = 0

    /** Én melding fra bilen kom fram [ms] etter at den ble skrevet. Like etter at klokken er stilt, er tallet ikke til å stole på. */
    @Synchronized fun lag(ms: Long, at: Long, wall: Long) {
        val off = wall - at; val before = offset; offset = off
        if (before != null && Math.abs(off - before) > 300) skipUntil = at + 2000
        if (at < skipUntil || ms < 0) return
        lags[slot(ms)]++
        if (ms > worst) worst = ms
    }

    /** Et avgjort trykk med musa. [miss] = du trykket på nytt like ved, eller Tilbake med en gang. */
    @Synchronized fun tap(miss: Boolean) { taps++; if (miss) misses++ }

    class Taken(val lags: IntArray, val worst: Long, val taps: Int, val misses: Int)

    /** Tallene siden sist, eller null når det ikke er noe nytt. */
    @Synchronized fun take(): Taken? {
        if (taps == 0 && lags.all { it == 0 }) return null
        val t = Taken(lags.copyOf(), worst, taps, misses)
        lags.fill(0); worst = 0; taps = 0; misses = 0
        return t
    }

    fun slot(ms: Long) = when { ms < 200 -> ms.toInt(); ms < 700 -> 200 + ((ms - 200) / 10).toInt(); else -> 250 }
    fun ofSlot(i: Int) = if (i < 200) i.toLong() else 200L + (i - 200) * 10
    val SLOTS get() = lags.size
}

/**
 * Oppsummering per tur (PLAN 2.15): leser CarLinks egne logglinjer på vei til fila og skriver høyst 8 linjer «trip: …» når turen er over.
 * Tallene er de samme som står i loggen; finnes et tall ikke, står det ikke der. Aldri steder, navn, numre eller tekst fra meldinger.
 *
 * Bilen stopper CarLink brått når den slås av, og starter den igjen like etter. Tellerne lagres derfor høyst én gang i minuttet (bare når
 * loggen likevel skrives – ingen egen tidtaker), når bilen slås av og ved krasj. Oppsummeringen skrives når CarLink starter igjen.
 * Varigheter bruker [Line.at] (elapsedRealtime), for klokken på skjermen er ofte feil ved start. Bare på loggtråden.
 */
class TripLog(private val file: File?, private val boot: Int) {
    /** [at] = elapsedRealtime, [wall] = skjermens klokke. */
    class Line(val at: Long, val wall: Long, val text: String)

    companion object {
        const val SAVE_MS = 60_000L
        /** Så lenge kan det være siden siste livstegn når CarLink startet på nytt midt i turen. */
        const val SAME_TRIP_MS = 300_000L
        /** … og så fort må hjemmeskjermen åpnes etter omstarten. Startet CarLink fordi bilen ble slått av, kommer den først ved neste tur. */
        const val HOME_MS = 60_000L
        /** Kommer det vanlige linjer så lenge etter «car off» fra musikken, var det bare telefonen som falt ut. */
        const val STILL_ON_MS = 15_000L
        private val OFF_FOR = Regex("no signals from the car for (\\d+) s")
        private val AFTER_OFF = Regex(" came up (\\d+) s after the car was switched off")
        private val VERSION = Regex(" · (\\S+ \\(\\d+\\)) · ")
        private val JERKY = Regex("jerky screen: (\\d+) of (\\d+) pictures slow \\(>34 ms\\), (\\d+) over 200 ms, worst (\\d+) ms")
        private val APP_MB = Regex("app (\\d+) MB")
        private val LIMIT = Regex("speed limit (\\d+|unknown)")
        private val GEAR = Regex("\\((\\d+) ms after gear ")
        private val MARK = Regex("something is wrong at (\\d\\d:\\d\\d:\\d\\d)")
    }

    /** Det som lagres. */
    private class Trip {
        val n = LinkedHashMap<String, Long>()          // tellere og tider
        var version = ""
        val back = ArrayList<Long>(); val marks = ArrayList<String>()
        val lags = IntArray(TripCounts.SLOTS)
        operator fun get(k: String) = n[k]
        operator fun set(k: String, v: Long) { n[k] = v }
        fun add(k: String, v: Long = 1) { n[k] = (n[k] ?: 0) + v }
        fun max(k: String, v: Long) { n[k] = maxOf(n[k] ?: v, v) }

        fun text() = buildString {
            append("version=").append(version).append('\n')
            n.forEach { (k, v) -> append(k).append('=').append(v).append('\n') }
            append("back=").append(back.joinToString(",")).append('\n')
            append("marks=").append(marks.joinToString(",")).append('\n')
            append("lags=").append(lags.indices.filter { lags[it] > 0 }.joinToString(",") { "$it:${lags[it]}" }).append('\n')
            append("done=1\n")                          // mangler den, ble fila ikke skrevet ferdig
        }
        companion object {
            fun of(s: String): Trip? {
                val m = s.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
                if (m["done"] != "1") return null
                val t = Trip()
                for ((k, v) in m) when (k) {
                    "version" -> t.version = v
                    "back" -> v.split(',').mapNotNullTo(t.back) { it.toLongOrNull() }
                    "marks" -> v.split(',').filterTo(t.marks) { it.isNotEmpty() }
                    "lags" -> v.split(',').filter { ':' in it }.forEach { t.lags[it.substringBefore(':').toInt()] = it.substringAfter(':').toInt() }
                    "done" -> Unit
                    else -> t.n[k] = v.toLong()
                }
                return t.takeIf { "start" in it.n && "last" in it.n }
            }
        }
    }

    private var trip: Trip? = null
    private var version = ""
    private var loaded = false
    private var savedAt = 0L
    private var dirty = false
    /** Når denne kjøringen av CarLink startet, og turen slik den var da (til det er klart om den fortsetter). */
    private var processAt: Long? = null
    private var beforeRestart: String? = null

    /** Én linje på vei til loggen. Gir oppsummeringen når en tur ble avsluttet, ellers en tom liste. */
    fun feed(l: Line): List<String> {
        val out = ArrayList<String>()
        if (!loaded) {
            loaded = true
            trip = runCatching { file?.takeIf { it.exists() }?.readText()?.let { Trip.of(it) } }.getOrNull()
            // Skjermen selv har startet på nytt: tidene kan ikke sammenlignes lenger, så turen sluttet ved siste livstegn
            trip?.let { t -> if (t["boot"] != boot.toLong() || t["last"]!! > l.at) out += finish(t, t["end"]) }
        }
        counts(l)
        val s = l.text
        if (s.startsWith("app: ---")) started(l, out)
        else {
            ended(l, out)
            if (s.startsWith("app: car on –") || s.startsWith("app: car switched on") || s.startsWith("startup: ") && s.endsWith("home screen opening")) begin(l, out)
            trip?.let { t -> if (t["end"] == null) { read(t, l); t["last"] = l.at; t["offset"] = l.wall - l.at; dirty = true } }
        }
        val crash = s.startsWith("CRASH ERROR")
        if (dirty && (crash || l.at - savedAt >= SAVE_MS)) save(l.at)
        return out
    }

    private fun counts(l: Line) {
        val c = TripCounts.take() ?: return
        val t = trip?.takeIf { it["end"] == null } ?: return
        for (i in c.lags.indices) t.lags[i] += c.lags[i]
        if (c.lags.any { it > 0 }) t.max("lagWorst", c.worst)
        if (c.taps > 0) { t.add("taps", c.taps.toLong()); t.add("misses", c.misses.toLong()) }
        dirty = true
    }

    /** CarLink startet. Var bilen slått av, er turen over; ellers avgjør det neste om den fortsetter. */
    private fun started(l: Line, out: MutableList<String>) {
        version = VERSION.findAll(l.text).lastOrNull()?.groupValues?.get(1) ?: ""
        processAt = l.at; beforeRestart = null
        val t = trip ?: return
        if (t["end"] != null || l.at - t["last"]!! > SAME_TRIP_MS) { out += finish(t, t["end"]); return }
        beforeRestart = t.text()
        t.n.remove("dropped"); unknownFrom(t, l.at)                       // skiltet begynner på nytt
    }

    /** Tegnene på at bilen ble slått av. */
    private fun ended(l: Line, out: MutableList<String>) {
        val s = l.text
        val quiet = if (s.startsWith("app: no signals")) OFF_FOR.find(s)?.groupValues?.get(1)?.toLong() else null
        val after = if (s.startsWith("app: ")) AFTER_OFF.find(s)?.groupValues?.get(1)?.toLong() else null
        val t = trip ?: return
        if (beforeRestart != null && (quiet != null || s.startsWith("app: car off"))) { notTheSame(out); return }
        when {
            quiet != null || s.startsWith("app: car off –") -> {
                val end = t["end"] ?: maxOf(t["start"]!!, l.at - (quiet ?: 0) * 1000)
                out += finish(t, end)
            }
            after != null -> { if (t["end"] == null) t["end"] = maxOf(t["start"]!!, l.at - after * 1000); t["sure"] = 1; save(l.at) }
            s.startsWith("music: car off") -> if (t["end"] == null) { t["end"] = l.at; save(l.at) }
            t["end"] != null -> {
                val since = l.at - t["end"]!!
                // Bare telefonen falt ut, eller bilen ble slått av og på igjen før den rakk å stoppe CarLink: turen fortsetter
                // «car switched on» = skjermspareren var framme, så da var bilen virkelig av
                val on = s.startsWith("app: car switched on") || s.startsWith("app: car on –")
                if (if (on) since < HOME_MS else t["sure"] == null && (since >= STILL_ON_MS || s.startsWith("link: Connected to phone"))) {
                    t.n.remove("end"); t.n.remove("sure"); dirty = true
                }
            }
        }
    }

    /** CarLink kom fram på skjermen, eller bilen ble slått på. */
    private fun begin(l: Line, out: MutableList<String>) {
        val p = processAt
        if (beforeRestart != null) {
            if (p != null && l.at - p <= HOME_MS) { trip!!.add("restarts"); beforeRestart = null; newVersion(trip!!) }
            else notTheSame(out)
        }
        trip?.let { t -> val e = t["end"]; if (e != null) out += finish(t, e) }
        if (trip != null) return
        trip = Trip().apply {
            version = this@TripLog.version
            this["boot"] = boot.toLong(); this["start"] = if (p != null && l.at - p <= 5000) p else l.at
            this["last"] = l.at; this["unknownFrom"] = this["start"]!!; this["offset"] = l.wall - l.at
        }
        save(l.at)
    }

    /** Omstarten hørte ikke til turen: den sluttet ved siste livstegn før den. */
    private fun notTheSame(out: MutableList<String>) {
        trip = beforeRestart?.let { Trip.of(it) }; beforeRestart = null
        trip?.let { out += finish(it, null) }
    }

    /** Først og sist brukte versjon i turen: «3.11.0 (375) → 3.12.0 (430)». */
    private fun newVersion(t: Trip) {
        val first = t.version.substringBefore(" → ")
        t.version = if (first.isEmpty() || first == version) version else "$first → $version"
    }

    private fun unknownFrom(t: Trip, at: Long) { if (t["unknownFrom"] == null) t["unknownFrom"] = at }

    private fun read(t: Trip, l: Line) {
        val s = l.text; val since = l.at - t["start"]!!
        when (s.substringBefore(' ')) {
            "timeline:" -> if (s.startsWith("timeline: SUMMARY") && t["phone"] == null) t["phone"] = since
            // Når bilen slås av, faller også forbindelsen: bare de som kom tilbake telles
            "link:" -> if (s.startsWith("link: connection ended")) t["dropped"] = 1
                else if (s.startsWith("link: Connected to phone") && t.n.remove("dropped") != null) t.add("lost")
            "music:" -> if (t["music"] == null && " is playing (after " in s) t["music"] = since
            "perf" -> when {
                "jerky screen:" in s -> JERKY.find(s)?.destructured?.let { (slow, all, stop, worst) ->
                    t.add("jerky"); t.add("slow", slow.toLong()); t.add("pictures", all.toLong()); t.add("over200", stop.toLong()); t.max("worst", worst.toLong())
                }
                "screen froze" in s -> t.add("froze")
            }
            "memory:", "memory" -> APP_MB.find(s)?.let { t.max("memory", it.groupValues[1].toLong()); t.add("memoryN") }
            "road:" -> LIMIT.find(s)?.takeIf { s.startsWith("road: speed limit ") }?.let {
                val limit = it.groupValues[1].toLongOrNull()
                if (limit == null) unknownFrom(t, l.at)
                else {
                    // Samme grense igjen (etter en omstart eller «unknown») er ikke et bytte
                    if (t["limit"] == null) t["signs"] = 0 else if (t["limit"] != limit) t.add("signs")
                    t["limit"] = limit
                    t["unknownFrom"]?.let { u -> t.add("unknown", l.at - u); t.n.remove("unknownFrom") }
                }
            }
            "app:" -> when {
                s == "app: reversing" -> t.add("reverse")
                s.startsWith("app: after reversing: ") -> GEAR.find(s)?.let { if (t.back.size < 200) t.back += it.groupValues[1].toLong() }
            }
            "app" -> if (s.startsWith("app WARN: SAFETY:")) t.add("safety")
            "mark:" -> MARK.find(s)?.let { t.add("marksN"); if (t.marks.size < 10) t.marks += it.groupValues[1] }
            "CRASH" -> t.add("crashes")
        }
    }

    /** [end] = null: slutten ble ikke sett (strømmen forsvant e.l.), og siste lagrede livstegn brukes. */
    private fun finish(t: Trip, end: Long?): List<String> {
        trip = null; dirty = false; want = true
        val start = t["start"]!!; val e = end ?: t["last"]!!
        fun clock(at: Long, f: String) = java.text.SimpleDateFormat(f, Locale.US).format(java.util.Date(at + (t["offset"] ?: 0)))
        val out = ArrayList<String>()
        fun line(vararg p: String?) { p.filterNotNull().takeIf { it.isNotEmpty() }?.let { out += "trip: " + it.joinToString(" · ") } }
        fun many(n: Long, one: String) = if (n == 1L) "1 $one" else "$n ${one}s"
        fun times(n: Long) = many(n, "time")
        val restarts = t["restarts"] ?: 0; val crashes = t["crashes"] ?: 0
        line("${clock(start, "yyyy-MM-dd HH:mm:ss")} to ${clock(e, "HH:mm:ss")}, ${span(e - start)}" + if (end == null) " (the end was not seen, up to ${SAVE_MS / 1000} s may be missing)" else "",
            t.version.ifEmpty { null }, "CarLink restarted ${times(restarts)}", "crashed ${times(crashes)}")
        val lost = (t["lost"] ?: 0)
        line(t["phone"]?.let { "phone connected after ${sec(it)}" }, if (lost > 0) "connection lost ${times(lost)}" else null, t["music"]?.let { "music playing after ${sec(it)}" })
        val n = t.lags.sum()
        line(if (n > 0) "car signals to the mouse: median ${median(t.lags)} ms, worst ${t["lagWorst"]} ms ($n signals)" else null, t["taps"]?.let { "${many(it, "tap")}, ${t["misses"].let { m -> if (m == 1L) "1 miss" else "$m misses" }}" })
        line("jerky minutes: ${t["jerky"] ?: 0}" + if (t["jerky"] != null) " (${t["slow"]} of ${t["pictures"]} pictures slow, ${t["over200"]} over 200 ms, worst ${t["worst"]} ms)" else "",
            "screen froze ${times(t["froze"] ?: 0)}", t["memory"]?.let { "most memory $it MB (${many(t["memoryN"] ?: 0, "reading")})" })
        t["signs"]?.let { s -> line("speed sign: ${many(s, "change")}, unknown for ${span((t["unknown"] ?: 0) + (t["unknownFrom"]?.let { (e - it).coerceAtLeast(0) } ?: 0))}") }
        val rev = t["reverse"] ?: 0; val safety = t["safety"] ?: 0
        if (rev > 0 || safety > 0) line("reversing: ${times(rev)}", if (t.back.isEmpty()) null else "back ${t.back.sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 }} ms after the gear (median of ${t.back.size})", "SAFETY ${times(safety)}")
        t["marksN"]?.let { line("«Something is wrong»: ${times(it)} (${t.marks.joinToString()}${if (it > t.marks.size) " …" else ""})") }
        return out
    }

    private fun median(h: IntArray): Long { var left = (h.sum() + 1) / 2; for (i in h.indices) { left -= h[i]; if (left <= 0) return TripCounts.ofSlot(i) }; return 0 }
    private fun sec(ms: Long) = String.format(Locale.US, "%.1f s", ms / 1000.0)
    private fun span(ms: Long) = (ms / 1000).let { if (it < 60) "$it s" else if (it < 3600) "${it / 60} min ${it % 60} s" else "${it / 3600} h ${it / 60 % 60} min" }

    private var want = false
    private fun save(at: Long) { savedAt = at; dirty = false; want = true }

    /**
     * Linjene (og oppsummeringen) er nå i loggfila: først da skrives eller slettes tellerne, så ingenting går tapt om strømmen går imellom.
     * Til en egen fil først, så den gamle aldri ødelegges midt i skrivingen.
     */
    fun written() {
        if (!want) return
        want = false
        val f = file ?: return; val t = trip
        if (t == null) { f.delete(); return }
        val tmp = File(f.path + ".new"); tmp.writeText(t.text()); if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }
}

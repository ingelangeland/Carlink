package no.carlink

/**
 * Det skjermen selv skrev rundt et trykk på «Noe er feil» (PLAN 2.13 og 2.14): de siste 3 minuttene av systemloggen, som en kort blokk i
 * CarLinks egen logg. 28. desember 2026 kl. 17:52 stoppet Delete, og bare systemloggen viste hvorfor («no window focus»).
 *
 * Personvern: teksten fra systemloggen kopieres aldri, heller ikke fra feil og advarsler (der står titler, nettadresser og steder).
 * Kjente linjer blir til faste ord her, med bare appnavn, feilklasse og korte tall fra linjen. Andre feil og advarsler telles per tagg.
 * Bokstavtaster navngis aldri. Rene funksjoner, testet i MarkLinesTest. Lesingen gjøres av MarkReader i skjerm-appen.
 */
object MarkLines {
    const val MAX_LINES = 80
    const val MAX_BYTES = 8000
    const val WINDOW_S = 180L
    /** Vinduet «Noe er feil» skal være oppe og ferdig tonet inn før lesingen starter. */
    const val WAIT_MS = 2000L
    /** Trykk nærmere enn dette deler én lesing. */
    const val SHARE_MS = 30_000L

    /** Antall linjer og ikke klokkeslett, for skjermens klokke hopper ved start. 13 000 linjer i minuttet er det meste som er sett. */
    const val READ_LINES = 40_000
    private const val KEEP_LINES = 6000

    /** Bare støy: a2dp-lyden som ikke får koblet til (3 av 4 linjer), Androids egen telling, og bilens rammer (CarLink logger knappene selv). */
    val NOISE = listOf("GM", "chatty", "XCarBusLexusCar")
    /** Taggene der også vanlige meldinger leses, ikke bare feil og advarsler. */
    val INFO = listOf("ActivityManager", "WindowManager", "InputDispatcher", "Choreographer", "lowmemorykiller")
    /** Alt den kjenner igjen: skal aldri dempes ([LogQuiet.NEVER]). */
    val TAGS = INFO + listOf("InputMethodManagerService", "AndroidRuntime", "DEBUG")

    private const val END = "MARKLINES-END"

    /** Skriptet (kjøres med root): én lesing med lav prioritet. «times» skriver til slutt hvor mye prosessortid den brukte. */
    fun script(): String = "nice -n 10 logcat -d -b main,system,crash -v time -t $READ_LINES " + NOISE.joinToString(" ") { "$it:S" } + " " +
        INFO.joinToString(" ") { "$it:I" } + " '*:W' | nice -n 10 tail -n $KEEP_LINES\necho $END\ntimes"

    /** Skal dette trykket ha sin egen lesing? [last] = når forrige lesing ble bestilt. */
    fun shares(last: Long, now: Long) = now - last in 0 until SHARE_MS

    /** Blokken til loggen, eller null når systemloggen ikke lot seg lese. */
    fun block(out: String?, tookMs: Long): String? {
        if (out == null || END !in out) return null
        val raw = out.substringBefore(END).lines()
        val found = pick(raw)
        val cpu = SystemLines.cpuMs(out.substringAfter(END))
        val others = tags(found.others)
        val kept = ArrayDeque<String>()
        var bytes = HEAD_BYTES + others.length
        for (l in found.lines.asReversed()) {                    // de nyeste beholdes: nærmest trykket
            bytes += INDENT.length + l.toByteArray().size + 1
            if (kept.size >= MAX_LINES - 2 || bytes > MAX_BYTES) break
            kept.addFirst(l)
        }
        val left = found.lines.size - kept.size
        val head = "the screen's own log, the last ${found.seconds} s: ${kept.size} lines" + (if (left > 0) " ($left older left out)" else "") +
            " · ${found.looked} of ${raw.count { it.isNotBlank() }} lines looked at · reading took $tookMs ms" + (cpu?.let { ", processor $it ms" } ?: "")
        return (listOf(head) + kept.map { INDENT + it } + listOfNotNull(others.ifEmpty { null }?.let { INDENT + it })).joinToString("\n")
    }
    private const val INDENT = "    "
    private const val HEAD_BYTES = 250

    /** [others] = feil og advarsler uten egne ord, talt per nivå og tagg. [seconds] = hvor langt tilbake den rakk. */
    class Found(val lines: List<String>, val others: Map<String, Int>, val looked: Int, val seconds: Long)

    private val LINE = Regex("""^(\d\d)-(\d\d) (\d\d):(\d\d):(\d\d)\.(\d{3}) ([VDIWEF])/(.*?) *\( *\d+\): (.*)$""")
    private class Hit(val at: String, val words: String)

    /** Går bakover fra den nyeste linjen til den har dekket [WINDOW_S]. En klokke som er stilt tilbake, teller ikke som tid. */
    fun pick(raw: List<String>): Found {
        val hits = ArrayList<Hit>()                              // nyeste først
        val others = HashMap<String, Int>()
        var next = -1L; var span = 0L; var looked = 0
        for (i in raw.indices.reversed()) {
            val m = LINE.find(raw[i].trimEnd()) ?: continue
            val g = m.groupValues
            val t = ((((g[1].toLong() * 31 + g[2].toLong()) * 24 + g[3].toLong()) * 60 + g[4].toLong()) * 60 + g[5].toLong()) * 1000 + g[6].toLong()
            val back = if (next < 0) 0 else next - t
            if (back > 0 && span + back > WINDOW_S * 1000) break
            if (back > 0) span += back
            val clock = "${g[3]}:${g[4]}:${g[5]}.${g[6]}"
            if (back < -CLOCK_MS) hits += Hit("--", "the screen's clock went back ${-back / 1000} s here")
            next = t; looked++
            val level = g[7]; val tag = g[8].substringBefore('['); val msg = g[9]
            val w = words(tag, msg)
            if (w != null) { if (w.isNotEmpty()) hits += Hit(clock, w) }
            else if (level in "WEF" && tag !in NOISE) (level + "/" + (if (TAG.matches(tag)) tag else "?")).let { others[it] = (others[it] ?: 0) + 1 }
        }
        // Like linjer rett etter hverandre slås sammen: «17:52:44.694 … (x8, until 17:52:52.359)»
        val lines = ArrayList<String>()
        var i = hits.size - 1
        while (i >= 0) {
            var j = i
            while (j > 0 && hits[j - 1].words == hits[i].words) j--
            lines += "${hits[i].at} ${hits[i].words}" + (if (j < i) " (x${i - j + 1}, until ${hits[j].at})" else "")
            i = j - 1
        }
        return Found(lines, others, looked, span / 1000)
    }
    private const val CLOCK_MS = 2000L

    /** «other warnings and errors: E/YT.mlplayer 20, W/chromium 18, …», de vanligste først. */
    private fun tags(m: Map<String, Int>): String {
        if (m.isEmpty()) return ""
        val s = StringBuilder("other warnings and errors:")
        val sorted = m.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        for ((n, e) in sorted.withIndex()) {
            val part = (if (n == 0) " " else ", ") + e.key + " " + e.value
            if (s.length + part.length > TAGS_MAX) { s.append(" … and ${sorted.size - n} more"); break }
            s.append(part)
        }
        return s.toString()
    }
    private const val TAGS_MAX = 900
    /** Et tagg-navn er kode, ikke innhold. Alt som ikke ser slik ut (mellomrom, kolon, lange tall), skrives som «?». */
    private val TAG = Regex("""^(?!.*\d{4})[A-Za-z][A-Za-z0-9_.-]{0,39}$""")

    /** Faste ord for en kjent linje, tom tekst for en som er kjent og uten interesse, null for alt annet. */
    fun words(tag: String, msg: String): String? = when (tag) {
        "ViewRootImpl" -> when {
            msg.startsWith("Dropping event due to no window focus") -> "${key(msg)} thrown away: the window had no focus"
            msg.startsWith("Cancelling event due to no window focus") -> ""      // følger alltid med linjen over
            else -> null
        }
        "InputMethodManagerService" -> if (msg.startsWith("Ignoring showSoftInput")) "keyboard refused: asked for by an app that is not in front" else null
        "InputDispatcher" -> when {
            msg.startsWith("Application is not responding") -> "an app does not answer touches"
            msg.startsWith("Dropping event because") -> "a touch or key was thrown away"
            "Channel is unrecoverably broken" in msg || "Consumer closed input channel" in msg -> "a window disappeared without closing"
            else -> null
        }
        "Choreographer" -> SKIPPED.find(msg)?.let { "an app skipped ${it.groupValues[1]} pictures" }
        "WindowManager" -> when {
            msg.startsWith("WIN DEATH: ") -> "window lost: ${WINDOW.find(msg)?.groupValues?.get(1) ?: "?"}"
            msg.startsWith("App freeze timeout expired") -> "the screen waited too long for an app"
            else -> null
        }
        "lowmemorykiller" -> LOW_MEMORY.find(msg)?.let { "closed to free memory: ${it.groupValues[1]}" }
        "AndroidRuntime" -> CRASH_APP.find(msg)?.let { "CRASHED: ${it.groupValues[1]}" }
            ?: CRASH_WHY.find(msg)?.let { "crash reason: ${it.groupValues[1]}" }
            ?: ""                                                // resten av krasjen (steder i koden, meldingen) kopieres ikke
        "DEBUG" -> NATIVE.find(msg)?.let { "CRASHED (native): ${it.groupValues[1]}" } ?: ""
        "ActivityManager" -> activity(msg)
        else -> null
    }

    private fun activity(msg: String): String? {
        if (msg.startsWith("START u")) return OPENED.find(msg)?.let { "opened ${it.groupValues[1]}" }
        for ((re, w) in ACTIVITY) re.find(msg)?.let { return w + it.groupValues[1] }
        return null
    }

    /** Bare taster som ikke røper hva som skrives. */
    private fun key(msg: String): String = KEY.find(msg)?.groupValues?.get(1)?.let { KEYS[it] } ?: "a key"
    private val KEY = Regex("""keyCode=KEYCODE_([A-Z0-9_]+)[,} ]""")
    private val KEYS = mapOf("DEL" to "Delete", "ENTER" to "Enter", "BACK" to "Back", "HOME" to "Home", "TAB" to "Tab")

    /** Et appnavn: små bokstaver først og minst ett punktum («com.android.chrome»), eventuelt med prosess. */
    private const val APP = """[a-z][a-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)+(?::[A-Za-z_]{1,30}\d{0,2})?"""
    private const val PART = """$APP(?:/[A-Za-z0-9_.$]{1,120})?"""
    private val OPENED = Regex("""^START u\d+ \{.*(?<= |\{)cmp=($PART)(?: \(has extras\))?\} from """)
    private val ACTIVITY = listOf(
        Regex("""^Displayed ($PART: \+[0-9smh]{2,12})(?= |$)""") to "shown ",
        Regex("""^Process ($APP) \(pid \d+\) has died""") to "ended: ",
        Regex("""^Killing \d+:($APP)/""") to "closed by Android: ",
        Regex("""^Force stopping ($APP) appid=""") to "force-stopped: ",
        Regex("""^ANR in ($APP)(?= |$)""") to "NOT RESPONDING: ",
    )
    private val WINDOW = Regex("""^WIN DEATH: Window\{[0-9a-f]+ u\d+ ($PART)\}$""")
    private val SKIPPED = Regex("""^Skipped (\d{1,5}) frames!""")
    private val LOW_MEMORY = Regex("""^Kill(?:ing)? '($APP)'""")
    private val CRASH_APP = Regex("""^Process: ($APP), PID: \d+$""")
    private val CRASH_WHY = Regex("""^(?:Caused by: )?((?:[a-z][a-z0-9_]*\.)+[A-Z][A-Za-z0-9]*(?:\$[A-Z][A-Za-z0-9]*)?)(?=: |$)""")
    private val NATIVE = Regex("""^pid: \d+, tid: \d+, name: .*  >>> ($APP) <<<$""")
}

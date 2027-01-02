package no.carlink

/**
 * Farten på prosessoren, lest fra Androids egne filer (bare lesing): farten nå, grensen systemet har satt, og kjernene som er på.
 * Blir prosessoren for varm, senker systemet grensen eller slår av kjerner. Lav fart i ro er normalt og er ingen begrensning.
 * Diagnose bruker ikke core og har sin egen kopi: endres regelen her, endres den der også.
 */
data class CpuSpeed(val nowKhz: Long, val ownKhz: Long, val limitKhz: Long?, val limitOfKhz: Long?, val coresOn: Int?, val cores: Int?) {
    val coresOff get() = coresOn != null && cores != null && coresOn < cores
    val limited get() = coresOff || (limitKhz != null && limitOfKhz != null && limitKhz < limitOfKhz)
    fun text() = "${ghz(nowKhz)} of ${ghz(ownKhz)} GHz" + if (limited) " · limited" else ""

    companion object {
        private const val DIR = "/sys/devices/system/cpu"
        /** Finnes ikke denne, kan farten neppe leses. */
        const val FILE = "$DIR/cpu0/cpufreq/scaling_cur_freq"
        /** Ett program leser alle filene. En fil som mangler (kjernen er av), blir bare borte. */
        const val COMMAND = "grep -sH . $DIR/online $DIR/present $DIR/cpu[0-9]*/cpufreq/scaling_cur_freq $DIR/cpu[0-9]*/cpufreq/scaling_max_freq $DIR/cpu[0-9]*/cpufreq/cpuinfo_max_freq 2>/dev/null"
        private val FREQ = Regex("cpu(\\d+)/cpufreq/(\\w+)$")
        private val SPAN = Regex("(\\d{1,3})(?:-(\\d{1,3}))?")

        /** null når farten nå eller prosessorens egen høyeste fart ikke kan leses. */
        fun of(lines: List<String>): CpuSpeed? {
            val now = HashMap<Int, Long>(); val limit = HashMap<Int, Long>(); val own = HashMap<Int, Long>()
            var on: Int? = null; var all: Int? = null
            for (l in lines) {
                val file = l.substringBefore(':'); val text = l.substringAfter(':', "").trim()
                when (file) { "$DIR/online" -> { on = count(text); continue }; "$DIR/present" -> { all = count(text); continue } }
                val m = FREQ.find(file) ?: continue
                val khz = text.toLongOrNull()?.takeIf { it in 50_000L..20_000_000L } ?: continue
                val core = m.groupValues[1].toIntOrNull() ?: continue
                when (m.groupValues[2]) { "scaling_cur_freq" -> now[core] = khz; "scaling_max_freq" -> limit[core] = khz; "cpuinfo_max_freq" -> own[core] = khz }
            }
            // Kjernen som er mest begrenset, mot sin egen høyeste fart (kjernene kan ha ulik)
            val low = limit.keys.filter { it in own }.minByOrNull { limit.getValue(it).toDouble() / own.getValue(it) }
            return CpuSpeed(now.values.maxOrNull() ?: return null, own.values.maxOrNull() ?: return null, low?.let { limit[it] }, low?.let { own[it] }, on, all)
        }

        /** «0-3,6» = 5. null når det ikke kan leses. */
        fun count(s: String): Int? {
            var n = 0
            for (part in s.split(',')) {
                val (a, b) = SPAN.matchEntire(part.trim())?.destructured ?: return null
                val last = if (b.isEmpty()) a.toInt() else b.toInt()
                if (last < a.toInt()) return null
                n += last - a.toInt() + 1
            }
            return n
        }
        fun ghz(khz: Long): String = String.format(java.util.Locale.ROOT, "%.1f", khz / 1e6)
    }
}

/** Det System-ruten så mens den var åpen, til én linje i loggen når den lukkes. */
class SystemSeen(private val openedMs: Long) {
    private var temp: Pair<String, Double>? = null
    private var limit: CpuSpeed? = null
    private var coresOn: Int? = null
    private var cores: Int? = null
    fun temperature(zone: String, celsius: Double) { if (celsius > (temp?.second ?: -1.0)) temp = zone to celsius }
    fun speed(s: CpuSpeed) {
        if (part(s) < (limit?.let(::part) ?: 2.0)) limit = s
        if (s.coresOn != null && s.cores != null && s.coresOn < (coresOn ?: Int.MAX_VALUE)) { coresOn = s.coresOn; cores = s.cores }
    }
    private fun part(s: CpuSpeed) = if (s.limitKhz == null || s.limitOfKhz == null) 2.0 else s.limitKhz.toDouble() / s.limitOfKhz

    /** null når ingenting ble målt. */
    fun line(nowMs: Long): String? {
        val parts = listOfNotNull(
            temp?.let { (zone, c) -> "temperature highest ${c.toInt()} °C ($zone)" },
            limit?.let { "speed limit lowest ${CpuSpeed.ghz(it.limitKhz!!)} of ${CpuSpeed.ghz(it.limitOfKhz!!)} GHz" },
            coresOn?.let { "cores $it of $cores" })
        return if (parts.isEmpty()) null else "system: ${(nowMs - openedMs) / 1000} s open, " + parts.joinToString(", ")
    }
}

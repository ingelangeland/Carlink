package no.carlink.diagnose

/**
 * Regnestykkene bak Battery-fanen – ren logikk uten Android, så den kan testes.
 * Bilen er en hybrid: 12 V-batteriet drar ikke i gang motoren, og står bilen i READY lades det. Derfor er det
 * den første målingen etter at bilen har stått (før ladingen starter) som sier noe om batteriet.
 */
object BatteryLogic {
    /** [t] i sekunder siden 1970, [v] i tidels volt. */
    data class Reading(val t: Long, val v: Int)

    /** Én gang bilen har vært på. [parkedMin] = hvor lenge den sto først (null = ikke kjent). */
    data class Start(val t: Long, val end: Long, val parkedMin: Long?, val first: Int, val low: Int, val high: Int, val readings: List<Reading>) {
        /** Var batteriet i ro før denne starten, og rakk vi å måle før ladingen startet? */
        val resting get() = parkedMin != null && parkedMin >= REST_MIN && first < CHARGING
    }

    enum class Level { GOOD, WATCH, WEAK, UNKNOWN }
    data class Verdict(val level: Level, val title: String, val why: String)

    data class Result(
        val readings: List<Reading>, val starts: List<Start>, val rests: List<Start>, val restMedian: Double?, val chargeMedian: Double?,
        val trend: Double?, val lowest30: Reading?, val verdict: Verdict, val charging: Verdict)

    const val CHARGING = 132        // fra 13,2 V lades batteriet
    const val REST_MIN = 180L       // minst 3 timer parkert for at batteriet er i ro
    const val NEEDED = 3            // så mange hvilemålinger før vi sier noe
    const val GOOD_FROM = 125
    const val WATCH_FROM = 122
    private const val GAP = 180L    // lenger enn 3 minutter uten måling: bilen har vært av
    private const val DAY = 86_400L

    fun parse(lines: List<String>): List<Reading> = lines.mapNotNull { l ->
        val f = l.trim().split(' ')
        val t = f.getOrNull(0)?.toLongOrNull(); val v = f.getOrNull(1)?.toIntOrNull()
        if (f.size != 2 || t == null || v == null || v !in 50..200 || t < 1_700_000_000L) null else Reading(t, v)
    }.sortedBy { it.t }.distinctBy { it.t / 5 }

    fun starts(r: List<Reading>): List<Start> {
        if (r.isEmpty()) return emptyList()
        val groups = ArrayList<MutableList<Reading>>()
        r.forEachIndexed { i, x -> if (i == 0 || x.t - r[i - 1].t > GAP) groups += mutableListOf(x) else groups.last() += x }
        return groups.mapIndexed { i, g ->
            Start(g.first().t, g.last().t, if (i == 0) null else (g.first().t - groups[i - 1].last().t) / 60, g.first().v, g.minOf { it.v }, g.maxOf { it.v }, g)
        }
    }

    fun median(x: List<Int>): Double? = if (x.isEmpty()) null else x.sorted().let { s -> if (s.size % 2 == 1) s[s.size / 2].toDouble() else (s[s.size / 2 - 1] + s[s.size / 2]) / 2.0 }

    fun analyse(readings: List<Reading>, now: Long): Result {
        val starts = starts(readings)
        val rests = starts.filter { it.resting && now - it.t < 400 * DAY }
        val recent = rests.filter { now - it.t < 30 * DAY }.takeLast(8)
        val rest = median(recent.map { it.first })
        // Utvikling: de siste mot de eldste siste 90 dager
        val quarter = rests.filter { now - it.t < 90 * DAY }
        val trend = if (quarter.size < 8) null else median(quarter.takeLast(4).map { it.first })!! - median(quarter.take(4).map { it.first })!!
        val charge = median(readings.filter { now - it.t < 14 * DAY && it.v >= CHARGING }.map { it.v })
        val low30 = readings.filter { now - it.t < 30 * DAY }.minByOrNull { it.v }
        return Result(readings, starts, rests, rest, charge, trend, low30, verdict(recent.size, rest, trend), charging(charge))
    }

    fun verdict(n: Int, rest: Double?, trend: Double?): Verdict = when {
        rest == null || n < NEEDED -> Verdict(Level.UNKNOWN, "Not enough measurements yet",
            "$n of $NEEDED so far. One is counted each time the car has been parked at least 3 hours and is switched on without going straight to READY.")
        rest < WATCH_FROM -> Verdict(Level.WEAK, "Looks weak", "Rests at ${volts(rest)} after parking – about half full or less. Charge it or have it tested.")
        rest < GOOD_FROM -> Verdict(Level.WATCH, "Keep an eye on it", "Rests at ${volts(rest)} after parking – not fully charged. Short trips and cold weather can also cause this.")
        trend != null && trend <= -3 -> Verdict(Level.WATCH, "Good, but going down", "Rests at ${volts(rest)} after parking, ${volts(-trend)} lower than about three months ago.")
        else -> Verdict(Level.GOOD, "Looks good", "Rests at ${volts(rest)} after parking – well charged.")
    }

    fun charging(c: Double?): Verdict = when {
        c == null -> Verdict(Level.UNKNOWN, "Not measured yet", "Shown after a drive.")
        c < 134 -> Verdict(Level.WATCH, "A little low", "Normal while driving is 13.4–14.8 V.")
        c > 148 -> Verdict(Level.WATCH, "A little high", "Normal while driving is 13.4–14.8 V.")
        else -> Verdict(Level.GOOD, "Normal", "Normal while driving is 13.4–14.8 V.")
    }

    fun volts(tenths: Double): String = String.format(java.util.Locale.US, "%.1f V", tenths / 10)

    /** Per døgn: (start på døgnet, laveste, midt, høyeste). [offset] = tidssonens forskyvning i sekunder. */
    fun perDay(r: List<Reading>, offset: Long): List<Pair<Long, Triple<Int, Double, Int>>> =
        r.groupBy { Math.floorDiv(it.t + offset, DAY) }.toSortedMap().map { (d, x) -> d * DAY - offset to Triple(x.minOf { it.v }, x.map { it.v }.average(), x.maxOf { it.v }) }
}

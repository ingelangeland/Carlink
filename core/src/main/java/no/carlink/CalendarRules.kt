package no.carlink

import java.util.TimeZone

/**
 * Regningen bak kalenderen på bilskjermen: dager, ukenummer, helligdager, turnusen, og hvilken dag en avtale hører til. En dag er et helt tall (dager
 * siden 1. januar 1970), så verken sommertid, årsskifte eller skuddår kan flytte den. Ingen Android-kode, så alt kan prøves på PC.
 */
object CalendarRules {
    const val DAY_MS = 86_400_000L

    /** [month] 1–12. [weekday] 0 = mandag. */
    data class Date(val year: Int, val month: Int, val day: Int, val weekday: Int)

    /** Dagen med nummer, etter den gregorianske kalenderen (år som begynner i mars, så skuddagen kommer sist). */
    fun day(year: Int, month: Int, day: Int): Int {
        val y = if (month <= 2) year - 1 else year
        val era = Math.floorDiv(y, 400); val inEra = y - era * 400
        val inYear = (153 * ((month + 9) % 12) + 2) / 5 + day - 1
        return era * 146_097 + inEra * 365 + inEra / 4 - inEra / 100 + inYear - 719_468
    }

    fun date(n: Int): Date {
        val z = n + 719_468
        val era = Math.floorDiv(z, 146_097); val inEra = z - era * 146_097
        val y = (inEra - inEra / 1460 + inEra / 36_524 - inEra / 146_096) / 365
        val inYear = inEra - (365 * y + y / 4 - y / 100)
        val m = (5 * inYear + 2) / 153
        val month = if (m < 10) m + 3 else m - 9
        return Date(y + era * 400 + (if (month <= 2) 1 else 0), month, inYear - (153 * m + 2) / 5 + 1, Math.floorMod(n + 3, 7))
    }

    /** ISO: uka tilhører året torsdagen ligger i. */
    fun week(n: Int): Int {
        val thursday = n - date(n).weekday + 3
        return (thursday - day(date(thursday).year, 1, 1)) / 7 + 1
    }

    /** Dagen et tidspunkt hører til i sonen skjermen har. */
    fun dayOf(ms: Long, zone: TimeZone): Int = Math.floorDiv(ms + zone.getOffset(ms), DAY_MS).toInt()
    /** Klokkeslettet, «09:05». */
    fun clock(ms: Long, zone: TimeZone): String {
        val min = (Math.floorMod(ms + zone.getOffset(ms), DAY_MS) / 60_000).toInt()
        return two(min / 60) + ":" + two(min % 60)
    }
    private fun two(n: Int) = if (n < 10) "0$n" else "$n"

    // ---------------------------------------------------------------- helligdager

    fun easter(year: Int): Int {
        val a = year % 19; val b = year / 100; val c = year % 100; val d = b / 4; val e = b % 4
        val g = (b - (b + 8) / 25 + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val l = (32 + 2 * e + 2 * (c / 4) - h - c % 4) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val s = h + l - 7 * m + 114
        return day(year, s / 31, s % 31 + 1)
    }

    /** De norske helligdagene, eller null. Faller to på samme dag, står begge. */
    fun holiday(n: Int): String? {
        val d = date(n); val e = easter(d.year); var out: String? = null
        fun at(day: Int, name: String) { if (day == n) out = out?.let { "$it and $name" } ?: name }
        at(day(d.year, 1, 1), "New Year's Day")
        at(e - 3, "Maundy Thursday"); at(e - 2, "Good Friday"); at(e, "Easter Sunday"); at(e + 1, "Easter Monday")
        at(day(d.year, 5, 1), "Labour Day"); at(day(d.year, 5, 17), "Constitution Day")
        at(e + 39, "Ascension Day"); at(e + 49, "Whit Sunday"); at(e + 50, "Whit Monday")
        at(day(d.year, 12, 25), "Christmas Day"); at(day(d.year, 12, 26), "Boxing Day")
        return out
    }

    // ---------------------------------------------------------------- navn

    val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    val WEEKDAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    /** «Tue 11 May» */
    fun short(n: Int) = date(n).let { "${WEEKDAYS[it.weekday].take(3)} ${it.day} ${MONTHS[it.month - 1].take(3)}" }
    /** «Tuesday 11 May» */
    fun long(n: Int) = date(n).let { "${WEEKDAYS[it.weekday]} ${it.day} ${MONTHS[it.month - 1]}" }

    /** Måneden [by] måneder fra den [n] ligger i, som dagen den begynner. */
    fun month(n: Int, by: Int = 0): Int { val d = date(n); val m = d.year * 12 + d.month - 1 + by; return day(Math.floorDiv(m, 12), Math.floorMod(m, 12) + 1, 1) }
    /** Den første av de 42 rutene: mandagen i uka måneden begynner. */
    fun grid(month: Int) = month - date(month).weekday
}

/** Turnusen fra Turnus-appen: [on] dager på, [off] dager fri, regnet fra [start]. Dag 1 er reisedagen ut, siste dag på er reisedagen hjem. */
data class Rotation(val on: Int, val off: Int, val start: Int) {
    val length get() = on + off

    /** Dagen i turnusen, fra 0. */
    data class Day(val index: Int, val working: Boolean, val out: Boolean, val home: Boolean)
    fun at(n: Int): Day { val i = Math.floorMod(n - start, length); return Day(i, i < on, i == 0, i == on - 1) }

    /** Dager til neste reise fra [n]: hjem når du er på jobb (0 = i dag), ut når du er hjemme. */
    fun left(n: Int): Int { val d = at(n); return if (d.working) on - 1 - d.index else length - d.index }

    fun text(): String = CalendarRules.date(start).let { "$on,$off,${it.year}-${pad(it.month)}-${pad(it.day)}" }
    private fun pad(n: Int) = n.toString().padStart(2, '0')

    companion object {
        private val DATE = Regex("(\\d{4})-(\\d{2})-(\\d{2})")
        /** De samme grensene som i Turnus-appen. Alt annet gir null: da beholdes det som gjaldt. */
        fun of(on: Int, off: Int, start: String?): Rotation? {
            if (on !in 1..120 || off !in 1..200) return null
            val (y, m, d) = DATE.matchEntire(start ?: return null)?.destructured?.toList()?.map { it.toInt() } ?: return null
            if (m !in 1..12 || d !in 1..31) return null
            val n = CalendarRules.day(y, m, d)
            return if (CalendarRules.date(n).let { it.month == m && it.day == d }) Rotation(on, off, n) else null
        }
        fun read(text: String?): Rotation? = text?.split(',')?.takeIf { it.size == 3 }?.let { of(it[0].toIntOrNull() ?: 0, it[1].toIntOrNull() ?: 0, it[2]) }
    }
}

/** En avtale fra telefonen. [from] og [to] er tidspunkter, eller første og siste dag når den varer hele dagen (da er den lik i alle tidssoner). */
data class Appointment(val title: String, val place: String, val from: Long, val to: Long, val allDay: Boolean)

/** En avtale slik den står på én dag. [starts] = false på dagene etter den første. */
data class Entry(val time: String, val title: String, val place: String, val starts: Boolean)

/** Avtalene telefonen har sendt, for dagene [first] til og med [last]. [access] = false: telefonen har ikke lov til å lese kalenderen. */
data class Appointments(val first: Int, val last: Int, val list: List<Appointment>, val access: Boolean = true) {
    companion object { const val ALL_DAY = "All day" }

    /** Avtalene dag for dag: hele dagen først, ellers etter klokka. */
    fun days(zone: TimeZone): Map<Int, List<Entry>> {
        class Row(val at: Long, val entry: Entry)
        val out = HashMap<Int, ArrayList<Row>>()
        for (a in list) {
            if (a.allDay) {
                for (n in maxOf(a.from, first.toLong())..minOf(a.to, last.toLong())) out.getOrPut(n.toInt()) { ArrayList() } += Row(-1, Entry(ALL_DAY, a.title, a.place, n == a.from))
                continue
            }
            val start = CalendarRules.dayOf(a.from, zone)
            // Slutter den ved midnatt, hører den ikke til dagen etter
            val end = if (a.to > a.from) CalendarRules.dayOf(a.to - 1, zone) else start
            for (n in maxOf(start, first)..minOf(end, last)) {
                val row = when (n) {
                    start -> Row(a.from, Entry(CalendarRules.clock(a.from, zone), a.title, a.place, true))
                    // Den siste dagen: når den slutter. Varer den helt til midnatt, dekker den hele dagen
                    end -> CalendarRules.clock(a.to, zone).let { if (it == "00:00") Row(-1, Entry(ALL_DAY, a.title, a.place, false)) else Row(0, Entry("– $it", a.title, a.place, false)) }
                    else -> Row(-1, Entry(ALL_DAY, a.title, a.place, false))
                }
                out.getOrPut(n) { ArrayList() } += row
            }
        }
        return out.mapValues { (_, l) -> l.sortedBy { it.at }.map { it.entry } }
    }
}

/**
 * Hva telefonen leser: fra begynnelsen av forrige måned til og med et år fram. [MOST] avtaler er mer enn noen har på et år; blir det likevel flere, gjelder
 * det som er sendt bare så langt det rekker.
 */
object CalendarSpan {
    const val MOST = 600
    const val AHEAD = 366
    fun first(today: Int) = CalendarRules.month(today, -1)
    fun last(today: Int) = today + AHEAD
}

/** Når endringer i kalenderen skal sendes: en synkronisering gir mange beskjeder på rad, og de samles til én. */
class CalendarPace {
    companion object { const val QUIET_MS = 3_000L; const val AT_MOST_MS = 15_000L }
    private var since = -1L
    /** En endring ved [now]. Gir hvor lenge det skal ventes herfra; en ny endring før den tid gir ny ventetid. */
    fun wait(now: Long): Long { if (since < 0) since = now; return minOf(QUIET_MS, (since + AT_MOST_MS - now).coerceAtLeast(0)) }
    fun done() { since = -1L }
}

/** Det telefonens kalender svarer, som en avtale. */
object CalendarRead {
    /** CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED */
    private const val DECLINED = 2
    /** Eierens eget svar på innbydelsen: bare det som er avslått, utelates. Ikke svart, kanskje, ja og ukjent (null) vises. */
    fun shown(answer: Int?) = answer != DECLINED

    /** Android oppgir heldagsavtaler fra midnatt til midnatt i UTC, med slutten på dagen etter. */
    fun appointment(title: String?, place: String?, begin: Long, end: Long, allDay: Boolean): Appointment {
        val from = if (allDay) Math.floorDiv(begin, CalendarRules.DAY_MS) else begin
        val to = if (allDay) Math.floorDiv(end - 1, CalendarRules.DAY_MS) else end
        return Appointment(title.orEmpty().trim(), place.orEmpty().trim(), from, maxOf(from, to), allDay)
    }
    fun firstDay(a: Appointment, zone: TimeZone) = if (a.allDay) a.from.toInt() else CalendarRules.dayOf(a.from, zone)
}

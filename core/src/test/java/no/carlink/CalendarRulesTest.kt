package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.IsoFields
import java.util.TimeZone

/** Alle datoer, turnuser og avtaler her er oppdiktet. */
class CalendarRulesTest {
    private val oslo = TimeZone.getTimeZone("Europe/Oslo")
    private fun ms(text: String, zone: String = "Europe/Oslo") = LocalDateTime.parse(text).atZone(ZoneId.of(zone)).toInstant().toEpochMilli()
    private fun d(y: Int, m: Int, d: Int) = CalendarRules.day(y, m, d)

    // ---- dager og uker, mot Javas egen kalender

    @Test fun daysAndWeeksAsJava() {
        for (n in d(1999, 12, 1)..d(2101, 3, 31)) {
            val j = LocalDate.ofEpochDay(n.toLong()); val c = CalendarRules.date(n)
            assertEquals(CalendarRules.Date(j.year, j.monthValue, j.dayOfMonth, j.dayOfWeek.value - 1), c)
            assertEquals(n, d(c.year, c.month, c.day))
            assertEquals("$j", j.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR), CalendarRules.week(n))
        }
    }

    // ---- det samme som regler.js (tegningen eieren valgte), dag for dag i 15 år. Summene er regnet ut av regler.js i nettleseren

    private class Sum { var v = 17; fun add(s: String) = s.toByteArray().forEach { v = v * 31 + it } }
    private val years = d(2024, 1, 1)..d(2038, 12, 31)

    @Test fun holidaysAndNamesAsTheDrawing() {
        val s = Sum()
        for (n in years) { val c = CalendarRules.date(n); s.add("$n,${c.year},${c.month},${c.day},${c.weekday},${CalendarRules.week(n)},${CalendarRules.holiday(n).orEmpty()},${CalendarRules.short(n)},${CalendarRules.long(n)};") }
        assertEquals(5479, years.count()); assertEquals(819965663, s.v)
    }

    @Test fun rotationAsTheDrawing() {
        fun Boolean.n() = if (this) 1 else 0
        for ((r, sum) in listOf("15,27,2030-01-07" to 137472454, "15,20,2030-06-30" to -1215907336, "14,28,2028-02-29" to -279728698, "14,21,2025-12-20" to 1529482480,
            "1,1,2030-01-01" to -2128282932, "120,200,2030-12-31" to -1691136715, "7,9,2026-03-29" to 1419491014, "4,3,2036-10-26" to -1073748623)) {
            val t = Rotation.read(r)!!; val s = Sum()
            for (n in years) t.at(n).let { s.add("${it.index},${it.working.n()},${it.out.n()},${it.home.n()},${t.left(n)};") }
            assertEquals(r, sum, s.v); assertEquals(r, t.text())
        }
    }

    @Test fun nextTripCountsAcrossNewYearSummerTimeAndLeapDay() {
        val t = Rotation.of(15, 20, "2027-12-10")!!
        // Hjem 24. desember, ut igjen 14. januar
        assertEquals(14, t.left(d(2027, 12, 10))); assertEquals(0, t.left(d(2027, 12, 24))); assertTrue(t.at(d(2027, 12, 24)).home)
        assertEquals(20, t.left(d(2027, 12, 25))); assertEquals(1, t.left(d(2028, 1, 13))); assertTrue(t.at(d(2028, 1, 14)).out)
        // Hver dag er én mindre enn dagen før, helt fram til reisen
        for (n in d(2027, 12, 11)..d(2029, 4, 1)) { val a = t.left(n - 1); val b = t.left(n); assertTrue("$n", b == a - 1 || a == 0 || t.at(n).out) }
    }

    @Test fun onlyARealRotationIsRead() {
        for (bad in listOf(null, "", "15,27", "0,27,2030-01-07", "121,27,2030-01-07", "15,0,2030-01-07", "15,201,2030-01-07", "15,27,2030-02-30", "15,27,2029-02-29", "15,27,2030-13-01", "15,27,07.01.2030", "a,b,2030-01-07"))
            assertNull(bad, Rotation.read(bad))
    }

    @Test fun months() {
        assertEquals(d(2028, 1, 1), CalendarRules.month(d(2027, 12, 31), 1)); assertEquals(d(2026, 12, 1), CalendarRules.month(d(2027, 1, 5), -1))
        assertEquals(d(2027, 4, 26), CalendarRules.grid(d(2027, 5, 1))); assertEquals(d(2027, 2, 1), CalendarRules.grid(d(2027, 2, 1)))
    }

    // ---- avtaler

    private fun on(a: Appointment, day: Int, zone: TimeZone = oslo) = Appointments(d(2027, 1, 1), d(2028, 12, 31), listOf(a)).days(zone)[day]?.single()

    @Test fun wholeDayStaysOnItsDayInEveryZone() {
        // Android oppgir hele dagen i UTC: 24. mai fra 00.00 til 00.00 dagen etter
        val a = CalendarRead.appointment("Birthday", null, ms("2027-05-24T00:00", "UTC"), ms("2027-05-25T00:00", "UTC"), true)
        for (z in listOf("Europe/Oslo", "UTC", "America/New_York", "Asia/Shanghai", "Pacific/Kiritimati", "Pacific/Pago_Pago")) {
            val m = Appointments(d(2027, 1, 1), d(2027, 12, 31), listOf(a)).days(TimeZone.getTimeZone(z))
            assertEquals(z, setOf(d(2027, 5, 24)), m.keys); assertEquals("All day", m.values.single().single().time)
        }
        val trip = CalendarRead.appointment("Holiday", "", ms("2027-12-30T00:00", "UTC"), ms("2028-01-03T00:00", "UTC"), true)
        assertEquals(listOf(true, false, false, false), (d(2027, 12, 30)..d(2028, 1, 2)).map { on(trip, it)!!.starts }); assertNull(on(trip, d(2028, 1, 3)))
    }

    @Test fun timeOfDayFollowsTheZoneAndSummerTime() {
        for (t in listOf("2027-03-27T09:00", "2027-03-28T09:00", "2027-10-30T09:00", "2027-10-31T09:00")) {
            val a = CalendarRead.appointment("Test", "Here", ms(t), ms(t) + 3_600_000, false)
            assertEquals("09:00", on(a, LocalDate.parse(t.take(10)).toEpochDay().toInt())!!.time)
        }
        // Rett etter midnatt i Oslo er dagen før i UTC
        val late = CalendarRead.appointment("Test", "", ms("2027-07-02T00:30"), ms("2027-07-02T01:00"), false)
        assertEquals("00:30", on(late, d(2027, 7, 2))!!.time); assertEquals("22:30", on(late, d(2027, 7, 1), TimeZone.getTimeZone("UTC"))!!.time)
    }

    @Test fun overMidnight() {
        val night = CalendarRead.appointment("Night", "", ms("2027-12-31T22:00"), ms("2028-01-01T02:00"), false)
        assertEquals(Entry("22:00", "Night", "", true), on(night, d(2027, 12, 31))); assertEquals(Entry("– 02:00", "Night", "", false), on(night, d(2028, 1, 1)))
        val toMidnight = CalendarRead.appointment("Evening", "", ms("2027-05-03T20:00"), ms("2027-05-04T00:00"), false)
        assertEquals("20:00", on(toMidnight, d(2027, 5, 3))!!.time); assertNull(on(toMidnight, d(2027, 5, 4)))
        val long = CalendarRead.appointment("Course", "", ms("2027-05-03T08:00"), ms("2027-05-06T00:00"), false)
        assertEquals(listOf("08:00", "All day", "All day", null), (3..6).map { on(long, d(2027, 5, it))?.time })
        val moment = CalendarRead.appointment("Reminder", "", ms("2027-05-03T00:00"), ms("2027-05-03T00:00"), false)
        assertEquals("00:00", on(moment, d(2027, 5, 3))!!.time)
    }

    /** Svaret slik Android gir det: null, 0 = ikke noe, 1 = ja, 2 = nei, 3 = ikke svart, 4 = kanskje. */
    @Test fun onlyDeclinedIsLeftOut() {
        assertEquals(listOf(null, 0, 1, 3, 4), listOf(null, 0, 1, 2, 3, 4).filter { CalendarRead.shown(it) })
    }

    @Test fun orderOnADayAndOnlyWhatIsAskedFor() {
        val l = listOf(CalendarRead.appointment("b", "", ms("2027-05-03T14:00"), ms("2027-05-03T15:00"), false), CalendarRead.appointment("a", "", ms("2027-05-03T09:00"), ms("2027-05-03T10:00"), false),
            CalendarRead.appointment("c", "", ms("2027-05-02T00:00", "UTC"), ms("2027-05-05T00:00", "UTC"), true))
        val m = Appointments(d(2027, 5, 3), d(2027, 5, 3), l).days(oslo)
        assertEquals(setOf(d(2027, 5, 3)), m.keys); assertEquals(listOf("c", "a", "b"), m.values.single().map { it.title })
    }

    // ---- når det sendes

    @Test fun manyChangesBecomeOne() {
        val p = CalendarPace(); var at = 0L; var sent = 0; var due = Long.MAX_VALUE
        // En endring i sekundet i 40 s: høyst hver 15. sekund, og én til slutt
        while (at <= 60_000) { if (at >= due) { sent++; p.done(); due = Long.MAX_VALUE }; if (at < 40_000 && at % 1000 == 0L) due = at + p.wait(at); at += 100 }
        assertEquals(3, sent)
        assertEquals(CalendarPace.QUIET_MS, CalendarPace().wait(5_000))
    }

    // ---- meldingene

    private val some = Appointments(20900, 21300, listOf(CalendarRead.appointment("Dentist", "Main street", ms("2027-05-11T09:00"), ms("2027-05-11T09:30"), false),
        CalendarRead.appointment("Birthday «Per» \"x\"\nline", "", ms("2027-05-24T00:00", "UTC"), ms("2027-05-25T00:00", "UTC"), true)))

    @Test fun messagesComeBackTheSame() {
        val line = CalendarMessages.appointments(some).toString()
        assertFalse("one line", '\n' in line)
        assertEquals(some, CalendarMessages.appointments(org.json.JSONObject(line)))
        val none = Appointments(20900, 21300, emptyList()); assertEquals(none, CalendarMessages.appointments(org.json.JSONObject(CalendarMessages.appointments(none).toString())))
        assertFalse(CalendarMessages.appointments(CalendarMessages.appointments(Appointments(0, -1, emptyList(), access = false)))!!.access)
        val r = Rotation.of(15, 20, "2027-04-21")!!
        assertEquals(r, Rotation.read(CalendarMessages.shift(org.json.JSONObject(CalendarMessages.shift(r).toString()))))
        assertEquals("", CalendarMessages.shift(CalendarMessages.shift(null as Rotation?)))
    }

    @Test fun newerAndBrokenMessages() {
        // En nyere telefonapp kan legge til felter
        val o = CalendarMessages.appointments(some).put("extra", 1); o.getJSONArray("e").getJSONObject(0).put("colour", 5); o.getJSONArray("e").put("rubbish").put(org.json.JSONObject().put("ti", "no time"))
        assertEquals(some, CalendarMessages.appointments(o))
        for (bad in listOf("{}", "{\"access\":true}", "{\"access\":true,\"a\":1,\"z\":2}")) assertNull(bad, CalendarMessages.appointments(org.json.JSONObject(bad)))
        // Da beholdes den turnusen skjermen har
        for (bad in listOf("{}", "{\"set\":true}", "{\"set\":true,\"on\":15,\"off\":20,\"start\":\"soon\"}")) assertNull(bad, CalendarMessages.shift(org.json.JSONObject(bad)))
    }
}

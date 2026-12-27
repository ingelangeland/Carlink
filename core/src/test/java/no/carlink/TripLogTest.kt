package no.carlink

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.TimeZone

/** Oppsummering per tur (PLAN 2.15). Alle tall og klokkeslett her er oppdiktet. */
class TripLogTest {
    private val f = File.createTempFile("tur", ".txt").apply { delete(); deleteOnExit() }
    private var boot = 7
    private var log = TripLog(f, boot)
    private val out = ArrayList<String>()
    private var offset = wall("2026-12-26 10:00:00") - 5_000_000
    private fun wall(s: String) = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).parse(s)!!.time

    @Before fun empty() { TripCounts.take(); f.delete() }

    /** En linje [at] sekunder inn. [disk] = linjen rakk å bli skrevet (og tellerne med den). */
    private fun at(at: Double, text: String, disk: Boolean = true) { val ms = (at * 1000).toLong() + 5_000_000; out += log.feed(TripLog.Line(ms, ms + offset, text)); if (disk) log.written() }
    /** CarLink ble stoppet brått og startet igjen. */
    private fun restart(at: Double, home: Double? = at + 0.5, version: String = "3.12.0 (430)") {
        log = TripLog(f, boot); at(at, "app: --- no.carlink.launcher started · msm8953 for arm64 · Android 12 · $version · screen running 100 min · previous log entry 12-26 09:59:00")
        home?.let { at(it, "startup: 0,50 s  home screen opening") }
    }
    private fun drive() {
        restart(0.0)
        at(6.2, "timeline: SUMMARY CarLink started on the screen → connected in 5,1 s: Wi-Fi off +0,0 s"); at(6.3, "link: Connected to phone X")
        at(14.0, "music: com.example.music is playing (after 7 s)"); at(20.0, "road: speed limit 50 · road 3 m away, 2° off")
        at(60.0, "memory: app 210 MB (java 20 of 192, native 60) · free system memory 900 of 2800 MB")
        at(90.0, "app: reversing"); at(95.0, "app: after reversing: no.carlink.launcher is showing 300 ms after it was asked for (900 ms after gear P, 301 ms after the reverse signal went off)")
        at(100.0, "app: reversing"); at(101.0, "app WARN: SAFETY: the gear says out of reverse, but …"); at(105.0, "app: after reversing: no.carlink.launcher is showing 300 ms after it was asked for (1100 ms after gear N, 301 ms after the reverse signal went off)")
        at(120.0, "perf WARN: jerky screen: 12 of 1500 pictures slow (>34 ms), 1 over 200 ms, worst 240 ms (showing: home)")
        at(300.0, "road: speed limit unknown"); at(330.0, "road: speed limit 80 (not sure) · road 9 m away, 2° off")
        at(400.0, "mark: something is wrong at 10:06:40.123 · showing no.carlink.launcher · sign 80 (not sure)")
        at(900.0, "memory: app 230 MB (java 20 of 192, native 60)")
    }
    private fun off(at: Double) { at(at - 0.1, "link: connection ended after 9,9 min: network error"); at(at, "music: car off – music will start by itself next time"); at(at + 4.2, "app: com.android.systemui came up 4 s after the car was switched off – not a start") }
    private val whole = listOf(
        "trip: 2026-12-26 10:00:00 to 10:16:40, 16 min 40 s · 3.12.0 (430) · CarLink restarted 0 times · crashed 0 times",
        "trip: phone connected after 6.2 s · music playing after 14.0 s",
        "trip: jerky minutes: 1 (12 of 1500 pictures slow, 1 over 200 ms, worst 240 ms) · screen froze 0 times · most memory 230 MB (2 readings)",
        "trip: speed sign: 1 change, unknown for 50 s",
        "trip: reversing: 2 times · back 1000 ms after the gear (median of 2) · SAFETY 1 time",
        "trip: «Something is wrong»: 1 time (10:06:40)")

    @Test fun oneTripWrittenWhenCarLinkStartsAgain() {
        drive(); off(1000.0); assertEquals(emptyList<String>(), out)
        restart(1015.0, home = null)
        assertEquals(whole, out); assertFalse(f.exists())
        at(1100.0, "app: no signals from the car for 85 s and nothing on the screen – the car is off"); at(1100.0, "app: car off – CarLink is resting")
        assertEquals("ikke en tur til", whole.size, out.size)
        at(9000.0, "app: car on – CarLink awake again"); at(9060.0, "app: car off – CarLink is resting"); assertEquals("ny tur fra bilen ble slått på", "1 min 0 s", out[6].substringAfter(", ").substringBefore(" ·"))
    }

    @Test fun neverMoreThanEightLines() {
        TripCounts.lag(5, 1, 1); drive(); TripCounts.lag(5, 6_000_000, 6_000_000); TripCounts.tap(true); at(950.0, "ui: home"); off(1000.0); restart(1015.0, null)
        assertEquals(7, out.size); assertTrue(out.all { it.startsWith("trip: ") })
    }

    /** Strømmen forsvinner uten noe tegn: høyst det siste minuttet mangler. */
    @Test fun powerCutLosesAtMostAMinute() {
        drive(); at(930.0, "ui: home"); at(959.0, "memory: app 999 MB (java 1)")
        val before = f.readText(); restart(20_000.0)
        assertTrue(before, "done=1" in before)
        assertTrue(out[0], out[0].contains("15 min 0 s (the end was not seen, up to 60 s may be missing)"))
        assertTrue(out.any { "most memory 230 MB" in it }); assertTrue(f.exists())
    }

    /** Linjene sto i minnet da strømmen gikk: da er heller ikke tellerne lagret. Og en halv fil brukes aldri. */
    @Test fun aHalfWrittenFileIsIgnored() {
        drive(); f.writeText(f.readText().substringBefore("back=")); restart(1000.0); assertEquals(emptyList<String>(), out)
        off(1060.0); restart(1075.0, null); assertTrue(out[0], "1 min 0 s" in out[0])
    }

    @Test fun aRestartInTheMiddleIsTheSameTrip() {
        drive(); at(930.0, "CRASH ERROR: in thread main")
        restart(935.0, version = "3.12.1 (431)"); at(940.0, "link: Connected to phone X"); at(945.0, "timeline: SUMMARY x → connected in 1,0 s"); at(950.0, "road: speed limit 80")
        off(1000.0); restart(1015.0, null)
        assertEquals("trip: 2026-12-26 10:00:00 to 10:16:40, 16 min 40 s · 3.12.0 (430) → 3.12.1 (431) · CarLink restarted 1 time · crashed 1 time", out[0])
        assertEquals("første tilkobling teller", whole[1], out[1]); assertEquals("trip: speed sign: 1 change, unknown for 1 min 5 s", out[3])
    }

    /** CarLink startet i bakgrunnen etter at bilen ble slått av uten at det kom i loggen: ikke en omstart i turen. */
    @Test fun aRestartInTheBackgroundIsNotPartOfTheTrip() {
        drive(); restart(940.0, null); at(960.0, "memory: app 500 MB (java 1)"); at(1050.0, "app: no signals from the car for 100 s and nothing on the screen – the car is off")
        assertTrue(out[0], "15 min 0 s (the end was not seen" in out[0] && "restarted 0 times" in out[0]); assertTrue(out.any { "most memory 230 MB" in it })
        out.clear(); restart(5000.0); at(5100.0, "app: car off – CarLink is resting"); assertTrue(out[0], "1 min 40 s" in out[0])
    }

    /** Skjermens klokke er feil ved start og stilles midt i turen: varigheten og klokkeslettene er riktige. */
    @Test fun theClockIsSetDuringTheTrip() {
        val right = offset; offset -= 50_000_000; restart(0.0); at(5.0, "music: x is playing (after 3 s)"); offset = right; at(6.0, "time: clock set"); at(8.0, "timeline: SUMMARY x → connected in 7,0 s")
        off(1000.0); offset -= 9_000_000; restart(1015.0, null)
        assertEquals(whole[0], out[0]); assertEquals("trip: phone connected after 8.0 s · music playing after 5.0 s", out[1])
    }

    @Test fun overMidnight() {
        offset = wall("2026-12-26 23:50:00") - 5_000_000; drive(); off(1000.0); restart(1015.0, null)
        assertTrue(out[0], out[0].startsWith("trip: 2026-12-26 23:50:00 to 00:06:40, 16 min 40 s"))
    }

    @Test fun thePhoneGoneIsNotTheEnd() {
        drive(); at(910.0, "link: connection ended after 9 min: the phone closed it"); at(910.0, "music: car off – music will start by itself next time"); at(911.0, "link: Connected to phone X")
        at(930.0, "link: connection ended after 1 min"); at(930.0, "music: car off – music will start by itself next time"); at(946.0, "ui: home")
        off(1000.0); restart(1015.0, null)
        assertEquals(whole[0], out[0]); assertEquals("trip: phone connected after 6.2 s · connection lost 1 time · music playing after 14.0 s", out[1])
    }

    /** Av og på igjen før bilen rakk å stoppe CarLink: samme tur. Lenge av uten at CarLink ble stoppet: to turer. */
    @Test fun offAndOnWithoutARestart() {
        drive(); off(910.0); at(925.0, "app: car switched on (first: no.carlink.launcher)"); assertTrue(out.isEmpty())
        off(1000.0); at(1500.0, "app: car switched on (first: no.carlink.launcher)"); assertEquals(whole, out)
        at(1560.0, "app: car off – CarLink is resting"); assertTrue("1 min 0 s" in out[6])
    }

    @Test fun theScreenItselfRestarted() {
        drive(); boot++; restart(-4900.0)
        assertTrue(out[0], "15 min 0 s (the end was not seen" in out[0]); assertFalse("restarted 1" in out[0])
    }

    @Test fun theMouse() {
        restart(0.0)
        for (i in 0 until 100) TripCounts.lag(if (i < 60) 3 else 40, 1000L + i, 9000L + i)
        TripCounts.lag(655, 1200, 9200)
        TripCounts.lag(90_000, 1300, 99_300); TripCounts.lag(600, 3000, 101_000)     // klokken ble nettopp stilt
        TripCounts.lag(7, 3400, 101_400)
        TripCounts.tap(false); TripCounts.tap(true); TripCounts.tap(false)
        at(10.0, "ui: home"); at(20.0, "app: car off – CarLink is resting"); assertEquals("trip: car signals to the mouse: median 3 ms, worst 655 ms (102 signals) · 3 taps, 1 miss", out[1])
    }

    @Test fun onlyNumbersEverComeOut() {
        drive(); at(950.0, "phone: message card shown (Ola Nordmann, 99999999)"); off(1000.0); restart(1015.0, null)
        for (bad in listOf("Nordmann", "9999", "com.example", "m away")) assertTrue(bad, out.none { bad in it })
    }

    /** På PC-en: BILLOGG = filer med ; mellom. Loggen har bare klokkeslett, så klokkestillingen («X s off» … «clock set») regnes ut (±1 s). */
    @Test fun realLogs() {
        val files = System.getenv("BILLOGG"); assumeTrue(files != null)
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.US).apply { timeZone = TimeZone.getDefault() }
        val res = StringBuilder(); var corr = 0L; var off = 0L; var last = 0L; val t = TripLog(f, 1); var ns = 0L; var n = 0
        for (l in files!!.split(';').flatMap { File(it).readLines() }) {
            val w = runCatching { fmt.parse("2026-" + l.take(18))!!.time }.getOrNull() ?: continue
            val s = l.drop(19)
            Regex("clock was (-?\\d+) s off").find(s)?.let { off = it.groupValues[1].toLong() * 1000 }
            if (off != 0L && Math.abs(w - corr - last - off) < 5000) { corr += off; off = 0 }      // klokken ble stilt mellom de to linjene
            if (w - corr < last - 1500) corr = w - last - 1
            last = maxOf(last, w - corr)
            val t0 = System.nanoTime(); val o = t.feed(TripLog.Line(last, w, s)); t.written(); ns += System.nanoTime() - t0; n++
            o.forEach { res.append(it).append('\n') }
        }
        File(System.getenv("BILLOGG_UT")).writeText(res.toString() + "linjer $n, ${ns / n / 1000.0} µs per linje\n")
    }
}

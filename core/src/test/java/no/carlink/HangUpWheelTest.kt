package no.carlink

import org.junit.Assert.*
import org.junit.Test

/** Legg på-knappen: ett trykk (fast), to trykk og hold (PLAN 2.45). Kjører den samme koden som i bilen, med en klokke i testen. */
class HangUpWheelTest {
    private fun facts(at: Long) = MarkFacts("10:00:00.000", at, "x", null, false, true, null, 0, null, false, 0)

    private class Car(val hold: Boolean = false, val two: Boolean = true, val stopped: (Long) -> Boolean = { false }, val after: (Long) -> Boolean = { false }) : HangUpWheel.Host {
        var t = 0L; var open = false; var mark = false; var menu: Long? = null; var limit: Long? = null
        val out = ArrayList<String>(); val logs = ArrayList<String>()
        val wheel = HangUpWheel(this)
        override fun now() = t
        override fun twoSet() = two
        override fun holdSet() = hold
        override fun stopped() = stopped(t)
        override fun afterCall(at: Long) = after(at)
        override fun menuOpen() = open
        override fun markOpen() = mark
        override fun closeMark(at: Long) { mark = false; out += "closeMark $t" }
        override fun phoneOn() = true
        override fun toggleMenu() { open = !open; out += (if (open) "open $t" else "close $t") }
        override fun menuIn(ms: Long) { menu = t + ms }
        override fun cancelMenu() { menu = null }
        override fun limitIn(ms: Long) { limit = t + ms }
        override fun cancelLimit() { limit = null }
        override fun two(f: MarkFacts, gapMs: Long) { open = false; out += "two $t" }
        override fun hold(f: MarkFacts, heldMs: Long) { open = false; out += "hold $t" }
        override fun log(text: String) { logs += text }
        fun until(to: Long) {
            while (true) {
                val n = listOfNotNull(menu, limit).minOrNull() ?: break
                if (n > to) break
                t = n
                if (menu == n) { menu = null; wheel.menuTimer() } else { limit = null; wheel.limitTimer() }
            }
            t = to
        }
    }
    /** Kjør meldingene (tid til verdi) og la alle tidtakere gå ut. */
    private fun Car.run(vararg m: Pair<Long, Int>): List<String> {
        for ((at, v) in m) { until(at); wheel.message(v, if (v == 1) facts(at) else null, at, at) }
        until(t + 10_000); return out
    }
    private fun press(at: Long, held: Long = 100) = arrayOf(at to 1, at + held to 0)

    @Test fun onePressIsAsFastAsBefore() {
        for (hold in listOf(false, true)) {
            assertEquals(listOf("open 1250"), Car(hold).run(*press(1000)))
            assertEquals("lukker med en gang", listOf("open 1250", "close 5000"), Car(hold).run(*press(1000), *press(5000)))
        }
        assertEquals("uten hold betyr det ikke hvor lenge den er nede", listOf("open 1250"), Car(false).run(*press(1000, 2000)))
    }

    @Test fun twoPresses() {
        for (hold in listOf(false, true)) {
            assertEquals(listOf("two 1200"), Car(hold).run(*press(1000), *press(1200)))
            assertEquals(listOf("open 1250", "two 1500"), Car(hold).run(*press(1000), *press(1500)))
            assertEquals("andre trykk holdt inne: bare to trykk", listOf("two 1200"), Car(hold).run(*press(1000), *press(1200, 900)))
        }
        assertEquals("to trykk = Nothing: vanlige trykk", listOf("open 1250", "close 1500"), Car(two = false).run(*press(1000), *press(1500)))
        assertEquals("og et raskt par åpner menyen én gang", listOf("open 1450"), Car(two = false).run(*press(1000), *press(1200)))
    }

    /** Hold utføres av seg selv ved 650 ms (eier, 27. desember 2026), uansett hvor lenge knappen holdes. */
    @Test fun holdRunsByItselfAndTheMenuNeverShowsFirst() {
        for (held in listOf(651L, 1000L, 3328L, 4949L, 60_000L)) assertEquals("$held ms", listOf("hold 1650"), Car(true).run(*press(1000, held)))
        assertEquals("litt lenge, men ikke hold: menyen ved slipp", listOf("open 1649"), Car(true).run(*press(1000, 649)))
        assertEquals(listOf("open 1250"), Car(true).run(*press(1000, 250)))
        assertEquals("menyen er åpen: lukkes straks, så hold", listOf("open 1250", "close 5000", "hold 5650"), Car(true).run(*press(1000), *press(5000, 1000)))
        assertEquals("trykk rett etter et hold", listOf("hold 1650", "open 2350"), Car(true).run(*press(1000, 1000), *press(2100)))
    }

    /** Tapt slipp: høyst ett hold, og neste trykk virker som vanlig – også når det kommer med en gang. */
    @Test fun aLostReleaseGivesAtMostOneHold() {
        val c = Car(true)
        assertEquals(listOf("hold 1650"), c.run(1000L to 1))
        assertEquals("neste trykk virker som vanlig", listOf("hold 1650", "open 20250"), c.run(*press(20_000)))
        assertEquals("nytt trykk før 650 ms: ikke hold", listOf("two 1300"), Car(true).run(1000L to 1, *press(1300)))
        assertEquals("nytt trykk like etter holdet", listOf("hold 1650", "open 2050"), Car(true).run(1000L to 1, *press(1800)))
        val n = Car(false); assertEquals("uten hold valgt åpner menyen som før", listOf("open 1250"), n.run(1000L to 1))
        assertTrue(n.logs.any { it.contains("no release after 3 s") })
        assertEquals("bare et slipp", emptyList<String>(), Car(true).run(1000L to 0))
        assertEquals("ukjent verdi mens den holdes", listOf("hold 1650"), Car(true).run(1000L to 1, 1300L to 2, 3000L to 0))
    }

    /**
     * Som Androids kø på skjermtråden: jobbene går i rekkefølge etter når de skulle kjøres. Meldingene legges inn idet de kommer fra bilen,
     * tidtakerne når koden ber om dem. Er tråden opptatt fra [busyFrom] til [busyTo], går alt som skulle vært gjort da, etterpå.
     */
    private fun queue(hold: Boolean, busyFrom: Long, busyTo: Long, vararg m: Pair<Long, Int>): List<String> {
        val c = Car(hold); val msgs = m.toMutableList()
        while (true) {
            val due = listOfNotNull(msgs.firstOrNull()?.first, c.menu, c.limit).minOrNull() ?: return c.out
            c.t = maxOf(c.t, due).let { if (it in busyFrom until busyTo) busyTo else it }
            when (due) {
                msgs.firstOrNull()?.first -> msgs.removeAt(0).let { (at, v) -> c.wheel.message(v, if (v == 1) facts(at) else null, at, at) }
                c.menu -> { c.menu = null; c.wheel.menuTimer() }
                else -> { c.limit = null; c.wheel.limitTimer() }
            }
        }
    }

    /** Skjermtråden sto fast: et kort trykk blir aldri et hold, og et ekte hold blir det. */
    @Test fun aLateScreenThreadNeverMakesAHold() {
        for (from in 900L..1700L step 50) for (length in listOf(100L, 700L, 2000L, 6000L)) for (held in listOf(70L, 250L, 640L)) {
            assertTrue("$from $length $held", queue(true, from, from + length, *press(1000, held)).let { it.size == 1 && it[0].startsWith("open") })
        }
        assertEquals("ekte hold", listOf("hold 2900"), queue(true, 900, 2900, *press(1000, 4000)))
        assertEquals("ledig tråd", listOf("hold 1650"), queue(true, 0, 0, *press(1000, 4000)))
    }

    @Test fun nothingAroundACallInReverseOrWithTheCarOff() {
        for (hold in listOf(false, true)) {
            assertEquals(emptyList<String>(), Car(hold, stopped = { true }).run(*press(1000), *press(1200), *press(5000, 1000)))
            assertEquals("det ringer mens åpningen venter", emptyList<String>(), Car(hold, stopped = { it >= 1100 }).run(*press(1000)))
        }
        assertEquals("det ringer mens knappen holdes", emptyList<String>(), Car(true, stopped = { it >= 1500 }).run(*press(1000, 1000)))
        assertEquals("trykket i samtalen, sluppet etterpå", emptyList<String>(), Car(true, stopped = { it < 1300 }).run(*press(1000, 1000)))
        assertEquals("rett etter en samtale: som før, og aldri hold", listOf("open 1000"), Car(true, after = { true }).run(*press(1000, 1000)))
        val c = Car(true); c.until(1000); c.wheel.message(1, facts(1000), 1000, 1000); c.until(1300); c.wheel.forget()
        assertTrue(c.logs.none { "thrown" in it }); c.until(2000); assertTrue(c.logs.any { "thrown away: reversing" in it }); c.wheel.message(0, null, 2000, 2000); c.until(9000)
        assertEquals("satt i R (eller bilen av) mens knappen var nede", emptyList<String>(), c.out)
    }

    @Test fun otherButtonWins() {
        val c = Car(true); c.until(1000); c.wheel.message(1, facts(1000), 1000, 1000); c.until(1100); c.wheel.otherButton()
        c.until(2000); c.wheel.message(0, null, 2000, 2000); c.until(9000)
        assertEquals(emptyList<String>(), c.out)
    }

    @Test fun aPressThatClosesTheWindowIsNotAHold() {
        val c = Car(true); c.mark = true
        assertEquals(listOf("closeMark 1000"), c.run(*press(1000, 1000)))
        val d = Car(true); d.until(1000); d.wheel.message(1, facts(1000), 1000, 1000); d.until(1400); d.mark = true; d.until(9000)
        assertEquals("vinduet åpnet mens knappen holdes", emptyList<String>(), d.out)
        val e = Car(true, after = { it > 1500 }); assertEquals("samtalen sluttet mens knappen holdes", emptyList<String>(), e.run(*press(1000, 1000)))
    }

    @Test fun theLogHasEveryValueAndTheTime() {
        val c = Car(false); c.run(1000L to 1, 1600L to 2, 1800L to 7, 3000L to 0)
        assertTrue(c.logs.toString(), c.logs.any { it.contains("released after 2000 ms") && it.contains("raw 1 at 0, 2 at 600, 7 at 800, 0 at 2000 ms") })
        assertEquals(1797791882563L, CarFrames.lineTime("1797791882.563416  2670  2583 D XCarBusLexusCar: rxData:21 2 5 1 ,length:4"))
        assertNull(CarFrames.lineTime("12-25 21:23:19.173 D/XCarBusLexusCar( 2602): rxData:21 2 5 1 ,length:4"))
        assertEquals(listOf(1, 0, 2, null), listOf("21 2 5 1", "21 2 5 0", "21 2 5 2", "21 2 4 1").map { CarFrames.hangUpValue(CarFrames.bytes(it.split(' '))) })
    }

    /** Slik wheelPhone og phoneLater var i JoyMouseService før endringen (4614c78), ord for ord uten vindusdelen. */
    private fun before(ones: List<Long>, stopped: (Long) -> Boolean = { false }): List<String> {
        val pairs = HangUpPairs(); val out = ArrayList<String>(); var open = false; var due: Long? = null
        fun time(now: Long) { due?.let { if (it <= now) { due = null; if (HangUpMenu.stillOpens(stopped(it), open, false)) { open = true; out += "open $it" } } } }
        for (t in ones) {
            time(t); due = null
            if (stopped(t)) { pairs.forget(); continue }
            when (HangUpMenu.next(false, pairs.press(t).double, open, false)) {
                HangUpMenu.Do.TWO -> { open = false; out += "two $t" }
                HangUpMenu.Do.TOGGLE -> { open = !open; out += (if (open) "open $t" else "close $t") }
                HangUpMenu.Do.OPEN_LATER -> due = t + HangUpMenu.WAIT_MS
                HangUpMenu.Do.NOTHING -> Unit
            }
        }
        time(Long.MAX_VALUE); return out
    }

    private val real by lazy { recorded("legg-paa-bil.txt") }
    private fun recorded(file: String): List<Pair<Long, Int>> =
        javaClass.classLoader!!.getResource(file)!!.readText().lines().filter { "rxData" in it }
            .map { CarFrames.lineTime(it)!! to CarFrames.hangUpValue(CarFrames.bytes(CarFrames.payload(it)!!.split(' ')))!! }

    /** Opptaket fra 27. desember: hvert av de fem holdene utføres 650 ms etter trykket, uten telefonmenyen; de tre korte virker som før. */
    @Test fun theCarsOwnHolds() {
        val m = recorded("legg-paa-hold.txt"); val downs = m.filter { it.second == 1 }.map { it.first }; val ups = m.filter { it.second == 0 }.map { it.first }
        assertEquals(8, downs.size); assertEquals(8, ups.size)
        val long = downs.zip(ups).filter { (d, u) -> u - d > 650 }.map { it.first }
        assertEquals(5, long.size)
        val out = Car(true).run(*m.toTypedArray())
        assertEquals(long.map { "hold ${it + 650}" }, out.filter { it.startsWith("hold") })
        assertEquals("de tre korte: et par, og så ett som åpner menyen; det siste holdet lukker den ved trykket",
            listOf("two ${downs[5]}", "open ${downs[6] + 250}", "close ${downs[7]}"), out.filter { !it.startsWith("hold") })
        assertEquals("uten hold valgt: som før", before(downs), Car(false).run(*m.toTypedArray()))
    }

    /** Bilens egne 20 trykk: samme reaksjoner til samme tid, også når hold er valgt (så nær som trykk over 250 ms, som åpner ved slipp). */
    @Test fun theCarsOwnPressesDoTheSame() {
        assertEquals(20, real.count { it.second == 1 })
        val old = before(real.filter { it.second == 1 }.map { it.first })
        assertEquals(old, Car(false).run(*real.toTypedArray()))
        println("legg på, 20 trykk: ${old.count { it.startsWith("two") }} par, ${old.size} reaksjoner")
        val withHold = Car(true).run(*real.toTypedArray())
        assertTrue(withHold.none { it.startsWith("hold") })
        assertEquals(old.map { it.substringBefore(' ') }, withHold.map { it.substringBefore(' ') })
        for ((a, b) in old.zip(withHold)) assertTrue("$a / $b", b.substringAfter(' ').toLong() - a.substringAfter(' ').toLong() in 0..5)     // trykket den 20. desember varte 254,5 ms
    }

    /** Hold = Nothing: likt før og etter for alle slags meldinger, også gjentatt 1, 2, ukjente og tapte slipp, og med samtaler innimellom. */
    @Test fun withoutHoldNothingChanges() {
        val r = java.util.Random(45)
        repeat(3000) { n ->
            var t = 1000L; val m = ArrayList<Pair<Long, Int>>()
            repeat(12) { t += 1 + r.nextInt(if (r.nextBoolean()) 400 else 4000); m += t to intArrayOf(1, 1, 1, 0, 0, 2, 7)[r.nextInt(7)] }
            val call = 1000L + r.nextInt(20_000); val stopped = { x: Long -> n % 2 == 1 && x in call..call + 3000 }
            assertEquals("$m", before(m.filter { it.second == 1 }.map { it.first }, stopped), Car(false, stopped = stopped).run(*m.toTypedArray()))
        }
    }
}

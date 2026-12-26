package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** «Noe er feil»: to raske trykk på Legg på. Stedene er oppdiktede. */
class MarkRulesTest {
    private val limit = MarkRules.DOUBLE_MS

    @Test fun justInsideAndJustOutsideTheLimit() {
        val a = HangUpPairs()
        assertEquals(HangUpPairs.Press(null, false), a.press(10_000))
        assertEquals(HangUpPairs.Press(limit, true), a.press(10_000 + limit))
        val b = HangUpPairs()
        b.press(10_000)
        assertEquals(HangUpPairs.Press(limit + 1, false), b.press(10_000 + limit + 1))
    }

    /** Et sent andre trykk er nøyaktig som i dag; avstanden logges bare under 2 s. */
    @Test fun lateSecondPressIsAnOrdinaryPress() {
        val p = HangUpPairs()
        p.press(0)
        assertEquals(HangUpPairs.Press(1999, false), p.press(1999))
        assertEquals(HangUpPairs.Press(null, false), p.press(1999 + 2000))
        assertEquals(HangUpPairs.Press(null, false), p.press(100_000))
    }

    /** Rett etter omstart er klokken nær 0: det første trykket er aldri et par. */
    @Test fun firstPressRightAfterStart() = assertEquals(HangUpPairs.Press(null, false), HangUpPairs().press(5))

    @Test fun thirdPressStartsAgain() {
        val p = HangUpPairs()
        p.press(0); assertTrue(p.press(400).double)
        assertEquals(HangUpPairs.Press(null, false), p.press(800))
        assertTrue(p.press(1200).double)
    }

    /** Samtale, rygging og bil av: det stoppede trykket teller ikke, heller ikke det som kom før. */
    @Test fun stoppedPressIsNotTheFirstOfTwo() {
        val p = HangUpPairs()
        p.press(0); p.forget()
        assertEquals(HangUpPairs.Press(null, false), p.press(400))
    }

    /** Trykk på Legg på ved tidene [at], og hva som da skjer på skjermen: «open», «close», «wrong» med tiden. [stopped] = samtale. */
    private fun wheel(vararg at: Long, stopped: (Long) -> Boolean = { false }, afterCall: (Long) -> Boolean = { false }): List<String> {
        val pairs = HangUpPairs(); val out = ArrayList<String>(); var open = false; var due: Long? = null; var mark = false
        fun time(now: Long) { due?.let { if (now >= it) { due = null; if (HangUpMenu.stillOpens(stopped(it), open, mark)) { open = true; out += "open $it" } } } }
        for (t in at) {
            time(t); due = null
            if (stopped(t)) { pairs.forget(); assertEquals(HangUpMenu.Do.NOTHING, HangUpMenu.next(true, true, open, false)); continue }
            when (HangUpMenu.next(false, pairs.press(t, afterCall(t)).double, open, afterCall(t))) {
                HangUpMenu.Do.WRONG -> { if (open) { open = false; out += "close $t" }; mark = true; out += "wrong $t" }
                HangUpMenu.Do.TOGGLE -> { open = !open; out += (if (open) "open $t" else "close $t") }
                HangUpMenu.Do.OPEN_LATER -> due = t + HangUpMenu.left(t, t)
                HangUpMenu.Do.NOTHING -> Unit
            }
        }
        time(Long.MAX_VALUE)
        return out
    }

    /** De raske parene som ble målt i bilen 25. desember: telefonmenyen vises aldri. */
    @Test fun fastPairNeverShowsThePhoneMenu() {
        for (gap in listOf(1L, 119L, 222L, 249L)) assertEquals("$gap ms", listOf("wrong ${1000 + gap}"), wheel(1000, 1000 + gap))
    }

    @Test fun onePressWaitsAndSlowerPairsWorkAsBefore() {
        assertEquals(listOf("open 1250"), wheel(1000))
        assertEquals(listOf("open 1250", "close 1430", "wrong 1430"), wheel(1000, 1430))
        assertEquals(listOf("open 1250", "close 1600", "wrong 1600"), wheel(1000, 1600))
        assertEquals("over 0,6 s: et vanlig trykk, og det lukker med en gang", listOf("open 1250", "close 1601"), wheel(1000, 1601))
        assertEquals("et par og ett til", listOf("open 1250", "close 5000", "open 9250"), wheel(1000, 5000, 9000))
    }

    /** I en samtale, når det ringer og rett etter: ingenting venter, og ingenting åpnes i ettertid. */
    @Test fun neverWaitsAroundACall() {
        assertEquals(HangUpMenu.Do.NOTHING, HangUpMenu.next(true, false, false, false))
        assertEquals(HangUpMenu.Do.NOTHING, HangUpMenu.next(true, true, true, true))
        assertEquals(emptyList<String>(), wheel(1000, 1200, 1400, stopped = { true }))
        assertEquals("det ringer mens åpningen venter", emptyList<String>(), wheel(1000, stopped = { it >= 1100 }))
        assertEquals("rett etter en samtale: med en gang, som før", listOf("open 1000", "close 1200"), wheel(1000, 1200, afterCall = { true }))
    }

    @Test fun theWaitCountsFromThePressInTheCar() {
        assertEquals(250L, HangUpMenu.left(1000, 1000)); assertEquals(150L, HangUpMenu.left(1000, 1100))
        assertEquals("skjermen sto fast", 0L, HangUpMenu.left(1000, 1800)); assertEquals(250L, HangUpMenu.left(1000, 900))
        assertFalse(HangUpMenu.stillOpens(false, true, false)); assertFalse(HangUpMenu.stillOpens(false, false, true)); assertTrue(HangUpMenu.stillOpens(false, false, false))
    }

    @Test fun hangUpRightAfterOpeningIsIgnored() {
        assertFalse(MarkRules.hangUpCloses(1000, 1000 + MarkRules.IGNORE_MS - 1))
        assertTrue(MarkRules.hangUpCloses(1000, 1000 + MarkRules.IGNORE_MS))
    }

    @Test fun theListMatchesTheScreen() {
        assertEquals(listOf("speed", "music", "mouse", "link", "phone", "nav", "screen", "other"), MarkRules.functions.map { it.id })
        for (f in MarkRules.functions) assertEquals(f.id, if (f.id == "speed") 10 else 5, f.options.size)
        for (f in MarkRules.functions.drop(1)) assertEquals("Something else", f.options.last().text)
        assertEquals("Other", MarkRules.functions[0].options.last().text)
    }

    private val loc = Hub.Loc(12.3456789, -45.6789012, 123.4f, 17.22f, true, 4.6f, 100.0)
    private fun facts(l: Hub.Loc? = loc, limit: Int? = 50, connected: Boolean = true) =
        MarkFacts("14:32:07.412", 100_000, "com.example.maps", limit, true, connected, l, 99_600, "com.example.music", true, 43_900)
    private fun f(id: String) = MarkRules.functions.first { it.id == id }

    @Test fun firstLine() {
        assertEquals("something is wrong at 14:32:07.412 · showing com.example.maps · sign 50 (sure) · 62 km/h · phone connected, position 0.4 s old · gap 430 ms",
            MarkSession(facts(), 430).first())
        assertEquals("something is wrong at 14:32:07.412 · showing com.example.maps · sign unknown · speed unknown · phone not connected, no position · gap 430 ms",
            MarkSession(facts(null, null, false), 430).first())
        assertEquals("14:32:07", facts().time)
    }

    /** Posisjonen skrives bare når et valg er gjort for fartsskiltet. */
    @Test fun positionOnlyForTheSpeedSign() {
        val s = MarkSession(facts(), 430); s.pick(f("speed"))
        assertEquals("14:32:07.412 speed → 80 (chosen after 3.5 s) · position 12.345679, -45.678901, heading 123°, ±5 m",
            s.choose(f("speed").options[5], 103_500))
        assertEquals("Speed sign · 80", s.summary())
        for (fn in MarkRules.functions.drop(1)) for (o in fn.options) {
            val t = MarkSession(facts(), 430); t.pick(fn)
            val line = t.choose(o, 103_500)!!
            assertFalse(line, "12.34" in line || "45.67" in line || "position 1" in line)
        }
        val n = MarkSession(facts(), 430); n.pick(f("speed"))
        assertEquals("14:32:07.412 speed → not chosen (closed: reversing)", n.end(MarkSession.End.REVERSING))
        assertFalse("12.34" in MarkSession(facts(), 430).first())
    }

    @Test fun musicLineHasNoTitle() {
        val s = MarkSession(facts(), 430); s.pick(f("music"))
        assertEquals("14:32:07.412 music → Stopped (chosen after 3.5 s) · com.example.music playing at 43 s", s.choose(f("music").options[1], 103_500))
    }

    @Test fun waysOutWithoutAChoice() {
        val s = MarkSession(facts(), 430)
        assertFalse(s.back())                                   // steg 1: Tilbake lukker
        assertEquals("14:32:07.412 not chosen (closed by itself)", s.end(MarkSession.End.ITSELF))
        assertEquals("Not chosen", s.summary())
        assertNull(s.end(MarkSession.End.CLOSE))                // bare én avslutning per merke
        assertNull(s.choose(f("music").options[0], 1))
        val t = MarkSession(facts(), 430); t.pick(f("music"))
        assertEquals("Music", t.summary())
        assertTrue(t.back()); assertNull(t.function)
        assertEquals("14:32:07.412 not chosen (closed: Close)", t.end(MarkSession.End.CLOSE))
        assertFalse(t.back())
    }

    @Test fun onlyTheLastEventsAreKept() {
        val r = RecentEvents(3)
        assertNull(r.text(0))
        for (i in 1..5) r.add(i * 1000L, "e$i")
        assertEquals("3.0 s before: e3 | 2.0 s before: e4 | 1.0 s before: e5", r.text(6000))
    }

    @Test fun `et klikk som kommer inn sent, står likevel på riktig tid i listen`() {
        val r = RecentEvents(5)
        r.add(1000, "Menu"); r.add(3000, "Home"); r.add(2000, "tap")
        assertEquals("3.0 s before: Menu | 2.0 s before: tap | 1.0 s before: Home", r.text(4000))
    }

    @Test fun `rett etter en samtale teller ikke trykkene`() {
        val h = HangUpPairs()
        assertEquals(HangUpPairs.Press(null, false), h.press(1_000, justAfterCall = true))
        assertEquals(HangUpPairs.Press(null, false), h.press(1_250, justAfterCall = true))
        // Heller ikke som det første av to
        assertEquals(HangUpPairs.Press(null, false), h.press(1_500))
        assertEquals(HangUpPairs.Press(250, true), h.press(1_750))
    }
}

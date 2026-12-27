package no.carlink

import no.carlink.HangUpMessages.Open
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** «Messages» på Legg på: den ekte HangUpWheel, med en skjerm som gjør det JoyMouseService.phoneMenu og messages gjør. */
class HangUpMessagesTest {
    private fun facts(at: Long) = MarkFacts("10:00:00.000", at, "x", null, false, true, null, 0, null, false, 0)

    /** [front] = CarLink er framme (panelet), ellers vinduet over en annen app. */
    private class Screen(val front: Boolean, var open: Open, val hold: Boolean) : HangUpWheel.Host {
        var t = 0L; var menu: Long? = null; var limit: Long? = null
        val seen = arrayListOf(open); val wheel = HangUpWheel(this); val began = HangUpMessages(); var ran = 0
        fun set(o: Open) { if (o != open) { open = o; seen += o } }
        override fun now() = t
        override fun twoSet() = true
        override fun holdSet() = hold
        override fun stopped() = false
        override fun afterCall(at: Long) = false
        override fun menuOpen() = open != Open.NOTHING
        override fun markOpen() = false
        override fun closeMark(at: Long) = Unit
        override fun phoneOn() = true
        override fun toggleMenu() = set(if (HangUpMessages.oneCloses(front, open)) Open.NOTHING else Open.CALLS)
        override fun menuIn(ms: Long) { menu = t + ms }
        override fun cancelMenu() { menu = null }
        override fun limitIn(ms: Long) { limit = t + ms }
        override fun cancelLimit() { limit = null }
        private fun run(at: Long, from: Long) { ran++; set(if (began.act(at, from) == HangUpMessages.Do.CLOSE) Open.NOTHING else Open.MESSAGES) }
        override fun two(f: MarkFacts, gapMs: Long) = run(f.at, f.at - gapMs)
        override fun hold(f: MarkFacts, heldMs: Long) = run(f.at, f.at)
        override fun log(text: String) = Unit
        fun until(to: Long) {
            while (true) {
                val n = listOfNotNull(menu, limit).minOrNull()?.takeIf { it <= to } ?: break
                t = n
                if (menu == n) { menu = null; wheel.menuTimer() } else { limit = null; wheel.limitTimer() }
            }
            t = to
        }
    }
    private fun Screen.press(at: Long, held: Long = 80) {
        until(at); began.press(at, open); wheel.message(1, facts(at), at, at)
        until(at + held); wheel.message(0, null, at + held, at + held)
    }
    private fun Screen.gesture(at: Long, kind: String) {
        when (kind) { "hold" -> press(at, 2000); "fast" -> { press(at); press(at + 160) }; "slow" -> { press(at); press(at + 500) } }
        until(at + 4000)
    }

    @Test fun endsWithMessagesOpenOrClosedByWhatWasOpen() {
        for (front in listOf(true, false)) for (kind in listOf("fast", "slow", "hold")) for (start in Open.entries) {
            val s = Screen(front, start, hold = true); s.gesture(1000, kind)
            assertEquals("front=$front $kind fra $start: ${s.seen}", if (start == Open.MESSAGES) Open.NOTHING else Open.MESSAGES, s.open)
            assertEquals(1, s.ran)
        }
    }

    /** Ingenting åpent: meldingene kommer uten at noe annet vises først. */
    @Test fun nothingElseIsSeenWhenNothingWasOpen() {
        for (front in listOf(true, false)) for (kind in listOf("fast", "hold")) {
            val s = Screen(front, Open.NOTHING, true); s.gesture(1000, kind); assertEquals(listOf(Open.NOTHING, Open.MESSAGES), s.seen)
        }
    }

    @Test fun theSameGestureOpensAndClosesInTurn() {
        for (front in listOf(true, false)) for (kind in listOf("fast", "slow", "hold")) {
            val s = Screen(front, Open.NOTHING, true)
            for (i in 1..6) { s.gesture(i * 10_000L, kind); assertEquals("$front $kind $i", if (i % 2 == 1) Open.MESSAGES else Open.NOTHING, s.open) }
        }
    }

    /** Ett trykk: bare meldingene i CarLink er endret (de ble byttet til samtalene). Med og uten hold valgt. */
    @Test fun onePress() {
        for (hold in listOf(true, false)) for (front in listOf(true, false)) for (start in Open.entries) {
            val s = Screen(front, start, hold); s.press(1000); s.until(5000)
            val before = if (start == Open.NOTHING || front && start != Open.CALLS) Open.CALLS else Open.NOTHING
            assertEquals("front=$front fra $start", if (front && start == Open.MESSAGES) Open.NOTHING else before, s.open)
            assertEquals(0, s.ran)
        }
    }

    /** Meldingene åpne i CarLink: samtalene vises aldri på veien, verken ved ett trykk, to eller hold. */
    @Test fun callsAreNeverSeenWhileMessagesClose() {
        for (kind in listOf("one", "fast", "hold")) {
            val s = Screen(true, Open.MESSAGES, true); if (kind == "one") { s.press(1000); s.until(5000) } else s.gesture(1000, kind)
            assertEquals(kind, listOf(Open.MESSAGES, Open.NOTHING), s.seen)
        }
    }

    @Test fun rememberedOnlyForThePressOrThePair() {
        val m = HangUpMessages()
        m.press(1000, Open.MESSAGES); m.press(1160, Open.NOTHING); assertEquals(HangUpMessages.Do.CLOSE, m.act(1160, 1000))
        assertEquals("brukt opp", HangUpMessages.Do.OPEN, m.act(1160, 1000))
        m.press(2000, Open.MESSAGES); m.press(2601, Open.NOTHING); assertEquals("for langt imellom til å være et par", HangUpMessages.Do.OPEN, m.act(2601, 2000))
        m.press(3000, Open.MESSAGES); m.press(3100, Open.NOTHING); assertEquals("hold på det andre", HangUpMessages.Do.OPEN, m.act(3100, 3100))
    }

    /** Samtale, R, bil av, Hjem og Meny. */
    @Test fun forgottenWhenSomethingElseHappens() {
        val m = HangUpMessages()
        m.press(1000, Open.MESSAGES); m.forget(); assertEquals(HangUpMessages.Do.OPEN, m.act(1000, 1000))
        m.press(1000, Open.MESSAGES); m.forget(); m.press(1160, Open.NOTHING); assertEquals(HangUpMessages.Do.OPEN, m.act(1160, 1000))
        m.press(1000, Open.NOTHING); m.forget(); m.press(1160, Open.MESSAGES); assertEquals("det som er åpent nå, gjelder", HangUpMessages.Do.CLOSE, m.act(1160, 1000))
        val src = source("JoyMouseService.kt")
        assertEquals("alle stedene i JoyMouseService", 6, Regex("hangUpOpen\\.forget\\(\\)").findAll(src).count())
        assertFalse("alle trykk går gjennom hangUpMessage", Regex("hangUp\\.message\\(").findAll(src).count() != 1)
    }

    /** Valget finnes bare på Legg på, og standardvalgene er som før. */
    @Test fun onlyOnTheHangUpButton() {
        val s = source("MenuButton.kt")
        assertFalse("\"messages\"" in s.substringAfter("val functions = linkedMapOf(").substringBefore("\n    )"))
        assertTrue("if (p == Press.HANGUP_DOUBLE || p == Press.HANGUP_LONG) functions + (MESSAGES to MESSAGES_NAME) + (WRONG to WRONG_NAME) else functions" in s)
        assertTrue("two presses\", WRONG)" in s && "\"Hang up button – hold\", \"none\")" in s)
    }
    private fun source(name: String) = File(generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "launcher/src/main").isDirectory }, "launcher/src/main/java/no/carlink/$name").readText()
}

package no.carlink

import no.carlink.EmptyQueue.Do
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Linjene i musikk-*.txt er fra bilen 22.–26. desember 2026 (sangene er tatt bort). */
class EmptyQueueTest {
    private val said = ArrayList<String>()
    private val q = EmptyQueue { said += it }
    private val restore = "W QueueRestorationCtlr: restore(START_PLAYING)\n"
    private fun empty(n: Int) = "12-22 14:47:$n.000 1 1 " + restore + "12-22 14:47:$n.005 1 1 W QueueRestorationCtlr: Succeeded in fetching persisted queue but queue was empty\n"
    private fun step(now: Long, pressed: Boolean = false, busy: Boolean = false, session: Boolean = true, canOpen: Boolean = true, quiet: Boolean = false) = q.step(now, pressed, busy, session, canOpen, quiet)

    private fun confirm() {
        q.before(""); q.played(0); q.read(empty(28), false, 1_500); assertTrue(q.doubting)
        q.played(2_000); q.read(empty(28) + empty(32), true, 3_500)
    }

    @Test fun twoRealAnswersStartTheListOnce() {
        q.before(""); q.played(0); assertEquals(Do.AS_BEFORE, step(0))
        q.read(empty(28), false, 1_500); assertEquals(Do.AS_BEFORE, step(1_500))
        q.played(2_000); assertEquals(Do.AS_BEFORE, step(2_000))
        q.read(empty(28) + empty(32), true, 3_500); assertEquals(Do.SEND, step(3_500))
        q.sent(true, 3_500); for (t in 4_000L..8_500L step 500) assertEquals(Do.WAIT, step(t))
        assertEquals(Do.OPEN, step(9_000)); assertEquals(Do.WAIT, step(9_500)); assertEquals(Do.STOP, step(29_000))
    }

    /** Ett svar gir ofte to linjer (14:46:29.146 og .267): det er fortsatt bare én play. */
    @Test fun twoLinesFromOnePlayAreOneAnswer() {
        q.before(""); q.played(0); q.read(empty(28), true, 1_500); q.read(empty(28) + empty(29), true, 3_500); assertEquals(Do.AS_BEFORE, step(3_500))
    }

    @Test fun anOldLineNeverCounts() {
        q.before(empty(10)); q.played(0); q.read(empty(10), true, 1_500); assertFalse(q.doubting)
        q.played(2_000); q.read(empty(10) + empty(32), true, 3_500); assertEquals(Do.AS_BEFORE, step(3_500)); assertTrue(q.doubting)
        q.played(4_000); q.read(empty(10) + empty(32) + empty(34), true, 5_500); assertEquals(Do.SEND, step(5_500))
    }

    /** Fikk CarLink ikke lest loggen før play, regnes det første den ser som gammelt. */
    @Test fun withoutTheLogFromBeforeTheFirstReadingIsOld() {
        q.played(0); q.read(empty(28), true, 1_500); assertFalse(q.doubting)
        q.played(2_000); q.read(empty(28) + empty(32), true, 3_500); assertEquals(Do.AS_BEFORE, step(3_500))
    }

    @Test fun aSlowQueueIsLeftAlone() {
        q.before(""); q.played(0)
        for (t in 1_500L..41_500L step 2_000) { q.played(t); q.read("1 $restore".repeat((t / 2_000).toInt() + 1), true, t); assertEquals(Do.AS_BEFORE, step(t, quiet = true)) }
        assertTrue(said.isEmpty())
    }

    @Test fun loadingStartsTheCountAgain() {
        val loading = "E YT.mlplayer: MedialibPlayer.loadVideo(\n"
        q.before(""); q.played(0); q.read(empty(28), true, 1_500); q.played(2_000); q.read(empty(28) + empty(32) + loading, true, 3_500); assertEquals(Do.AS_BEFORE, step(3_500))
        q.played(4_000); q.read(empty(28) + empty(32) + loading + empty(34), true, 5_500); assertEquals(Do.AS_BEFORE, step(5_500))
    }

    /** Køen begynner å laste mens lista venter på at appen skal ta imot: den får være i fred. */
    @Test fun loadingBeforeTheListIsSentStopsIt() {
        confirm(); assertEquals(Do.WAKE, step(3_500, session = false)); q.read(empty(28) + empty(32) + "W QueueRestorationCtlr: Restoration successful\n", true, 5_500)
        assertEquals(Do.AS_BEFORE, step(5_500))
    }

    @Test fun aCancelledFetchIsNotEmpty() {
        fun cancelled(n: Int) = "12-22 14:46:${10 + n}.000 1 1 " + restore + "12-22 14:46:${10 + n}.390 1 1 W QueueRestorationCtlr: QueueRestorationController onFailure ()\n" +
            "12-22 14:46:${10 + n}.390 1 1 W QueueRestorationCtlr: java.util.concurrent.CancellationException: Task was cancelled.\n"
        q.before(""); var log = ""
        for (i in 0..9) { val t = i * 2_000L; q.played(t); log += cancelled(i); q.read(log, true, t + 1_500); assertEquals(Do.AS_BEFORE, step(t + 1_500, quiet = true)); assertFalse(q.doubting) }
    }

    @Test fun nothingWithoutInternet() {
        q.before(""); q.played(0); q.read(empty(28), false, 1_500); q.played(2_000); q.read(empty(28) + empty(32), false, 3_500); assertEquals(Do.AS_BEFORE, step(3_500))
        q.read(empty(28) + empty(32), true, 5_500); assertEquals(Do.SEND, step(5_500))      // nettet kom
    }

    @Test fun theOwnersOwnPressWins() {
        q.before(""); q.played(0); q.read(empty(28), true, 1_500); assertEquals(Do.AS_BEFORE, step(2_000, pressed = true))
        q.played(2_000); q.read(empty(28) + empty(32), true, 3_500); assertEquals(Do.AS_BEFORE, step(3_500)); assertEquals(Do.AS_BEFORE, step(20_000, quiet = true))
    }
    @Test fun aPressAfterTheListWasSentEndsIt() { confirm(); q.sent(true, 3_500); assertEquals(Do.STOP, step(4_000, pressed = true)); assertEquals(Do.AS_BEFORE, step(9_000)) }

    /** Lyd eller samtale: vent, men ikke for alltid. */
    @Test fun notDuringSoundOrACall() { confirm(); for (t in 3_500L..28_000L step 500) assertEquals(Do.WAIT, step(t, busy = true)); assertEquals(Do.STOP, step(29_000, busy = true)) }

    /** Økten kommer og går når køen er tom (14:47–14:48): vekk appen, og åpne først etter 10 s – aldri mens skjermen brukes. */
    @Test fun noSession() {
        confirm()
        assertEquals(Do.WAKE, step(3_500, session = false)); assertEquals(Do.WAIT, step(4_000, session = false)); assertEquals(Do.WAKE, step(5_500, session = false))
        assertEquals(Do.SEND, step(6_000)); q.sent(false, 6_000)
        assertEquals(Do.WAIT, step(14_000, session = false, canOpen = false)); assertEquals(Do.OPEN, step(14_500, session = false))
    }

    /** Etter de tre vanlige play-ene spørres det en gang til, så ett svar kan bekreftes. */
    @Test fun asksAgainWhenTheUsualPlaysAreOver() {
        q.before(""); q.played(4_000); q.read(empty(34), true, 5_500)
        assertEquals(Do.AS_BEFORE, step(5_500, quiet = true)); assertEquals(Do.PLAY_AGAIN, step(6_000, quiet = true)); q.played(6_000); assertEquals(Do.AS_BEFORE, step(6_500, quiet = true))
    }

    @Test fun aRemovedListIsDoNothing() {
        assertNull(EmptyQueue.chosen(null, listOf("LM"))); assertNull(EmptyQueue.chosen("PL1", listOf("LM"))); assertEquals("LM", EmptyQueue.chosen("LM", listOf("PL1", "LM")))
    }

    @Test fun oncePerCarStart() {
        fun forget(mark: Int = 7, boot: Int = 7, off: Boolean = false, away: Long = 10_000) = EmptyQueue.Once.forget(mark, boot, off, away)
        assertFalse(forget())                                                             // CarLink startet på nytt under kjøring
        assertTrue(forget(off = true)); assertTrue(forget(boot = 8)); assertTrue(forget(away = 3_600_000)); assertTrue(forget(away = -5_000))
        assertFalse(forget(mark = Int.MIN_VALUE, off = true))
    }

    /** Bilen slås av midt i: [LocalResume.playLoop] slutter før lista spørres om. */
    @Test fun carOffEndsItFirst() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "launcher/src/main").isDirectory }
        val loop = File(root, "core/src/main/java/no/carlink/LocalResume.kt").readText().substringAfter("private fun playLoop(").substringBefore("private fun emptyStep(")
        assertTrue(loop.indexOf("if (Hub.parked.value) { newest = null") in 1 until loop.indexOf("emptyStep("))
        assertTrue(loop.indexOf("is playing (after") in 1 until loop.indexOf("emptyStep("))
    }

    // ---- De ekte loggene, spilt av

    private class Line(val ms: Long, val what: String)
    private class Start(val name: String, val lines: List<Line>)
    private fun ms(s: String) = s.substring(6, 8).toLong() * 3_600_000 + s.substring(9, 11).toLong() * 60_000 + (s.substring(12).toDouble() * 1000).toLong()
    private fun starts(file: String): List<Start> {
        val out = ArrayList<Pair<String, ArrayList<Line>>>()
        for (l in javaClass.classLoader!!.getResource(file)!!.readText().lines().filter { it.isNotBlank() })
            if (l.startsWith("# ")) out += l.drop(2) to arrayListOf(Line(ms(l.substring(2, 20)), "ASKED")) else out.last().second += Line(ms(l.take(18)), l.substring(19))
        return out.map { (n, l) ->
            // Klokka ble stilt midt i et forsøk (13:59:43 → 14:46:20): sett tiden fra det siste før til det første etter til ett sekund
            var off = 0L; var last = l[0].ms
            Start(n, l.map { x -> if (x.ms + off - last > 60_000) off = last + 1_000 - x.ms; last = maxOf(last, x.ms + off); Line(x.ms + off, x.what) })
        }
    }
    /** Det CarLink ville gjort hvert halve sekund, med en liste valgt. Stopper når lista sendes. */
    private fun replay(s: Start): List<Pair<Long, Do>> {
        val e = EmptyQueue { }
        val asked = s.lines[0].ms; val t0 = s.lines.first { it.what == "READY" }.ms; val end = s.lines.last().ms
        val app = s.lines.any { it.what.startsWith("APP") }
        // Finnes ikke systemloggen, brukes det CarLink skrev at appen selv sa
        fun log(t: Long) = s.lines.filter { it.ms <= t }.mapNotNull { if (it.what.startsWith("APP ")) "${it.ms} ${it.what}" else if (!app && it.what == "LOADING") "${it.ms} $restore".trim() else null }.takeLast(40).joinToString("\n")
        e.before(log(asked))
        val out = ArrayList<Pair<Long, Do>>(); var polled = 0L; var plays = 0; var i = 0
        for (t in t0..end step 500) {
            while (i < s.lines.size && s.lines[i].ms <= t) { if (s.lines[i].what == "PLAY") { e.played(s.lines[i].ms); plays++ }; i++ }
            if (t - t0 >= 1_500 && t - polled >= 2_000) { polled = t; e.read(log(t), true, t) }
            val d = e.step(t, false, false, true, true, plays >= 3)
            out += t - t0 to d
            if (d == Do.SEND) break
        }
        return out
    }

    @Test fun the44GoodStartsAreAsBefore() {
        val all = starts("musikk-44-starter.txt"); assertEquals(44, all.size)
        for (s in all) { val r = replay(s); assertTrue(s.name, r.isNotEmpty()); assertTrue("${s.name}: $r", r.all { it.second == Do.AS_BEFORE }) }
    }

    /** 22. desember 14:46 og 14:47: begge ga opp uten musikk. Nå ender begge med lista. */
    @Test fun theEmptyQueueOf22DecemberEndsWithTheList() {
        val bad = starts("musikk-tom-ko.txt").filter { s -> s.lines.any { "queue was empty" in it.what } }; assertEquals(2, bad.size)
        for (s in bad) {
            val r = replay(s); println("${s.name}: ${r.last()}, ga opp etter ${s.lines.last().ms - s.lines.first { it.what == "READY" }.ms} ms")
            assertEquals(s.name, Do.SEND, r.last().second)
            // Aldri før det andre svaret
            val t0 = s.lines.first { it.what == "READY" }.ms; val plays = s.lines.filter { it.what == "PLAY" }.map { it.ms }
            val answers = s.lines.filter { "queue was empty" in it.what }.groupBy { e -> plays.last { it <= e.ms } }.values.map { it.first().ms - t0 }
            assertTrue(r.last().first >= answers[1])
        }
    }
}

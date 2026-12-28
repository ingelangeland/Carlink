package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** Musikken når Google Maps snakker (PLAN 2.72): jevnt nede mellom setningene, mykt opp, og aldri hengende lavt. */
class MapsDuckTest {
    /** Falske avspillere. Android kjører kurven videre selv, derfor regnes lyden av kurven som sist ble lagt på. */
    private class Fake : DuckPlayers {
        val on = linkedSetOf(1); val laid = HashMap<Int, Pair<DuckCurve, Long>>(); var now = 0L; var broken = false; var asked = 0
        override fun playing(uid: Int): List<Int> { asked++; if (broken) error("gone"); return if (uid == 10080) on.toList() else emptyList() }
        override fun shape(player: Int, curve: DuckCurve) { laid[player] = curve to now }
        fun loud(p: Int, at: Long) = laid[p]?.let { it.first.at(at - it.second) } ?: 1f
    }
    private class Run(val f: Fake = Fake()) {
        val said = ArrayList<String>(); var d = Ducker(f) { said += it }; val level = ArrayList<Float>(); var t = 0L
        fun to(end: Long, player: Int = 1) { while (t < end) { t += 10; f.now = t; if (d.down && t % 200 == 0L) d.tick(t); level += f.loud(player, t) } }
        fun voice(on: Boolean) { f.now = t; d.voice(on, 10080, t) }
    }

    @Test fun severalSentencesStayDownAndTheMusicNeverJumps() {
        // Setningene i bilen 28. desember 01:12:22.231–01:12:38.253: tre på rad, så én alene
        val r = Run()
        for ((t, on) in listOf(100L to true, 3140L to false, 3180L to true, 5990L to false, 6060L to true, 8070L to false, 13500L to true, 16120L to false)) { r.to(t); r.voice(on) }
        r.to(20000)
        assertEquals(listOf("DOWN 1", "HOLD 1", "HOLD 1", "UP 1", "DOWN 1", "UP 1"), r.said)
        assertTrue("down through all three sentences", r.level.subList(45, 950).all { abs(it - DuckCurve.LOW) < 0.001f })
        assertTrue("full before the next one", r.level[1100] == 1f && r.level.last() == 1f)
        assertTrue("no jump", r.level.zipWithNext().all { (a, b) -> abs(a - b) < 0.03f })
    }

    @Test fun holdsUntilAfterTheLastRelease() {
        val r = Run(); r.voice(true); r.to(2000); r.voice(false); r.to(3400); assertTrue(r.d.down); assertTrue(r.level.last() < 0.26f)
        r.to(3800); assertFalse(r.d.down); r.to(4400); assertEquals(1f, r.level.last(), 0f)
        // Ny setning midt på vei opp: fortsetter der lyden er
        val q = Run(); q.voice(true); q.to(2000); q.voice(false); q.to(3850); val half = q.level.last(); assertTrue(half in 0.3f..0.95f); q.voice(true)
        assertEquals(half, q.f.loud(1, q.t), 0.02f)
    }

    @Test fun aReleaseThatNeverComesEndsByItself() {
        val r = Run(); r.voice(true); r.to(15200); assertTrue(r.level.last() < 0.26f)
        r.to(16000); assertEquals("ENDED", r.said.last()); assertFalse(r.d.down); assertEquals(1f, r.level.last(), 0f)
        r.voice(false); r.to(20000); assertEquals("a late release does nothing", listOf("DOWN 1", "ENDED"), r.said)
    }

    @Test fun aNewSongInTheMiddleIsAlsoLow() {
        val r = Run(); r.voice(true); r.to(1000); r.f.on.clear(); r.f.on += 2; r.to(1200, 2)
        assertEquals("NEW 1", r.said.last()); assertEquals(DuckCurve.LOW, r.level.last(), 0.001f)
        r.voice(false); r.to(3600, 2); assertEquals(1f, r.level.last(), 0f)
    }

    @Test fun theHelperDies() {
        val r = Run(); r.voice(true); r.to(1000)
        r.d = Ducker(r.f) { r.said += it }            // ny hjelper som ikke vet om den gamle kurven
        r.voice(false); r.to(3000); assertEquals(listOf("DOWN 1"), r.said)
        r.to(15800); assertEquals("full by itself", 1f, r.level.last(), 0f)
        // Alle kurver ender på full lyd
        for (c in listOf(DuckCurve.down(1f), DuckCurve.down(DuckCurve.LOW), DuckCurve.up(DuckCurve.LOW), DuckCurve.up(1f))) {
            assertEquals(1f, c.volumes.last(), 0f); assertEquals(1f, c.times.last(), 0f); assertEquals(0f, c.times.first(), 0f)
            assertEquals(1f, c.at(c.ms), 0f); assertTrue(c.times.toList().zipWithNext().all { (a, b) -> b > a }); assertTrue(c.ms <= 16_000)
        }
    }

    @Test fun theScreenTakesOverAndAnErrorIsForgotten() {
        val r = Run(); r.voice(true); r.to(1000); r.f.now = r.t; r.d.stop(r.t); r.to(1600); assertEquals("UP 1", r.said.last()); assertEquals(1f, r.level.last(), 0f)
        r.f.broken = true; assertTrue(runCatching { r.voice(true) }.isFailure); r.d.forget(); assertFalse(r.d.down)
        r.f.broken = false; r.voice(true); assertEquals("DOWN 1", r.said.last())
        // Nede bare når det trengs: ellers spørres ikke Android
        val q = Run(); val n = q.f.asked; q.to(5000); assertEquals(n, q.f.asked)
    }

    // ---- linjene i systemloggen (ekte, 28. desember 2026)
    private val now = 1798416745_000L
    private val take = "         1798416744.900  1251  4388 I MediaFocusControl: requestAudioFocus() from uid/pid 10065/25871 clientId=android.media.AudioManager@cde57f3bmpi@148531c callingPack=com.google.android.apps.maps req=3 flags=0x0 sdk=37"
    private val let = "         1798416744.950  1251 14229 I MediaFocusControl: abandonAudioFocus() from uid/pid 10065/25871 clientId=android.media.AudioManager@cde57f3bmpi@148531c"
    private fun mix(s: String) = "         1798416744.910  1251  4388 I SpdService-AudioHandler: $s"

    @Test fun onlyMapsAndOnlyFreshLines() {
        val v = MapsVoice()
        assertNull("release without take", v.line(let, now, 100))
        assertEquals(MapsVoice.Said.TAKES, v.line(take, now, 100)); assertEquals(MapsVoice.Said.RELEASES, v.line(let, now, 100)); assertNull(v.line(let, now, 100))
        assertNull("another app", v.line(take.replace("apps.maps", "apps.youtube.music").replace("req=3", "req=1"), now, 100))
        assertNull("another app that also asks others to be quiet", v.line(take.replace("apps.maps", "googlequicksearchbox"), now, 100))
        assertNull("not a sentence", v.line(take.replace("req=3", "req=2"), now, 100))
        assertNull("the reader started again and sent old lines", v.line(take, now + 10_000, 100)); assertNull(v.line(let, now + 10_000, 100))
        assertNull(v.line("--------- beginning of main", now, 100)); assertNull(v.line("requestAudioFocus() from", now, 100))
        assertEquals("the reader started again, next sentence", MapsVoice.Said.TAKES, v.line(take, now, 100))
        for (t in MapsVoice.SOURCES) assertTrue(t, t in LogQuiet.NEVER && t !in LogQuiet.TAGS)
    }

    @Test fun neverTwiceAsQuiet() {
        val v = MapsVoice(); assertTrue(v.mine(100)); assertFalse(v.mine(79)); assertFalse("unknown", v.mine(-1))
        // Innstillingen sier 100, men skjermen demper likevel: det den gjør, gjelder
        assertNull(v.line(mix("setAudioMixingRatio ratio=79"), now, 100)); assertEquals(MapsVoice.Said.SCREEN_DUCKS, v.line(mix("setAudioMixerEnable type=0 enable=1"), now, 100))
        assertFalse(v.mine(100)); assertEquals(79, v.ratio(100))
        assertNull(v.line(mix("setAudioMixingRatio ratio=100"), now, 100)); assertNull(v.line(mix("setAudioMixerEnable type=0 enable=1"), now, 100)); assertTrue(v.mine(100))
        // Rygging (type 1, forhold 80) er noe annet
        assertNull(v.line(mix("setAudioMixingRatio ratio=80"), now, 100)); assertNull(v.line(mix("setAudioMixerEnable type=1 enable=1"), now, 100)); assertTrue(v.mine(100))
        // Eieren flytter tallet: gjelder med en gang
        val o = MapsVoice(); o.line(mix("setAudioMixingRatio ratio=79"), now, 79); o.line(mix("setAudioMixerEnable type=0 enable=1"), now, 79); assertFalse(o.mine(79)); assertTrue(o.mine(100))
    }

    /** Ingen ny leser og ingen ny prosess: samme logcat som spenningen, og jobben ligger i vakten på egen tråd. */
    @Test fun noNewProcess() {
        val dir = File("../launcher/src/main/java/no/carlink")
        val duck = File(dir, "GuardDuck.kt").readText()
        assertFalse(Regex("ProcessBuilder|Root\\.run|logcat|WakeLock").containsMatchIn(duck))
        val joy = File(dir, "JoyMouseService.kt").readText()
        assertEquals(1, Regex("-s SpdService-HandlerManager:I \\$\\{MapsVoice\\.SOURCES").findAll(joy).count())
        assertEquals("one logcat in the service", 1, Regex("logcat -b").findAll(joy).count())
        assertTrue("""l.startsWith("DUCK ") -> GuardDuck.line(l)""" in File(dir, "StartGuard.kt").readText())
    }
}

package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Systemloggen i «Noe er feil». Formen på linjene er fra bilskjermen, alle navn, numre og steder er oppdiktet. */
class MarkLinesTest {
    private fun l(time: String, tag: String, msg: String, lv: String = "W") = "12-28 $time $lv/$tag( 1257): $msg"
    private fun keyLine(time: String, code: String, what: String = "Dropping") = l(time, "ViewRootImpl[Main]",
        "$what event due to no window focus: KeyEvent { action=ACTION_DOWN, keyCode=KEYCODE_$code, scanCode=0, metaState=0, flags=0x0 }")

    /** Personvernet: navn, numre, meldinger, søk, steder, nett og adresser legges inn overalt i linjene – ingenting av det kommer med. */
    @Test fun nothingPrivateGetsThrough() {
        val secrets = listOf("Kari Nordmann", "Kari", "+4799999999", "99999999", "hei kommer du hjem", "Storgata 17", "59.911491", "Kari sin mobil",
            "02:11:22:33:44:55", "192.0.2.52", "2001:db8::17", "kari@example.com", "https://example.com/sok?q=lege", "hemmelig-passord", "Min spilleliste", "geo:59.91,10.75")
        // En tagg er et navn utvikleren har skrevet i koden. Disse to ser slik ut og kan ikke skilles fra en ekte tagg; som tekst skal de også stoppes.
        val codeLike = setOf("Kari", "hemmelig-passord")
        val raw = ArrayList<String>()
        for (s in secrets) {
            for (tag in MarkLines.TAGS + listOf("ViewRootImpl[$s]", "YT.mlplayer", "chromium", "System.err") + listOf(s).filter { it !in codeLike })
                for (lv in listOf("I", "W", "E", "F")) for (m in listOf(s, "title=$s", "java.lang.IllegalStateException: $s", "Caused by: java.io.IOException: $s",
                    "Process: $s, PID: 12", "ANR in $s", "Displayed $s: +1s200ms", "Displayed com.example.app/.Main: +1s200ms $s", "Process $s (pid 12) has died", "Killing 12:$s/u0a1 (adj 900): $s",
                    "Force stopping $s appid=1: $s", "Killing '$s' (12)", "WIN DEATH: Window{1a2b u0 $s}", "Dropping event because $s", "Application is not responding: $s",
                    "Ignoring showSoftInput of uid 1: $s", "Skipped 40 frames!  $s", "pid: 1, tid: 2, name: $s  >>> $s <<<", "pid: 1, tid: 2, name: $s  >>> com.example.app <<<",
                    "START u0 {act=android.intent.action.VIEW dat=$s cmp=com.example.app/.Main (has extras)} from uid 1000",
                    "START u0 {act=android.intent.action.CALL dat=$s} from uid 1000", "START u0 {act=x cmp=$s} from uid 1000",
                    "Dropping event due to no window focus: $s KeyEvent { keyCode=$s }", "Dropping event due to no window focus: KeyEvent { keyCode=KEYCODE_K, $s }")) raw += l("10:00:00.000", tag, m, lv)
        }
        val out = MarkLines.block(raw.joinToString("\n") + "\nMARKLINES-END\n", 1)!!
        for (w in listOf("opened com.example.app/.Main", "CRASHED (native): com.example.app", "crash reason: java.io.IOException", "E/YT.mlplayer")) {
            val all = MarkLines.pick(raw).let { it.lines.joinToString("\n") + it.others.keys }
            assertTrue("known lines are still there: $w", w in all)
        }
        val everything = out + "\n" + MarkLines.pick(raw).let { it.lines.joinToString("\n") + it.others.keys }
        for (s in secrets) assertFalse("«$s» came through", everything.contains(s, ignoreCase = true))
        for (o in MarkLines.pick(raw).lines) {
            assertFalse("name: $o", "kari" in o.lowercase())
            assertFalse("long number: $o", Regex("\\d{6,}").containsMatchIn(o))
            assertTrue(o, Regex("""\d\d:\d\d:\d\d\.\d{3} [A-Za-z' :,/()_.$+?0-9-]+""").matches(o))
        }
    }

    /** Hva som skrives, skal aldri kunne leses av tastene. */
    @Test fun lettersAndDigitsAreNeverNamed() {
        for (k in ('A'..'Z').map { "$it" } + ('0'..'9').map { "$it" } + listOf("SPACE", "PERIOD", "AT", "NUMPAD_4", "UNKNOWN", "DPAD_UP"))
            assertEquals("10:00:00.000 a key thrown away: the window had no focus", MarkLines.pick(listOf(keyLine("10:00:00.000", k))).lines.single())
        assertTrue(MarkLines.pick(listOf(keyLine("10:00:00.000", "DEL"))).lines.single().endsWith("Delete thrown away: the window had no focus"))
    }

    /** 28. desember 2026 kl. 17:52: Delete stoppet i Chrome. Årsaken skal stå der, på én linje. */
    @Test fun theDeleteThatStoppedIsExplained() {
        val raw = listOf(
            l("17:49:30.000", "ActivityManager", "Process com.example.old (pid 12) has died: cch+2CEM", "I"),
            l("17:52:24.633", "ActivityManager", "START u0 {act=android.intent.action.MAIN cat=[android.intent.category.LAUNCHER] flg=0x10200000 cmp=com.android.chrome/com.google.android.apps.chrome.Main (has extras)} from uid 10086", "I"),
            l("17:52:26.003", "ActivityManager", "Process com.google.android.inputmethod.latin (pid 999) has died: cch+2CEM", "I"),
            l("17:52:27.962", "Choreographer", "Skipped 135 frames!  The application may be doing too much work on its main thread.", "I"),
            l("17:52:30.000", "XTCC-6.2.0.6", "[TimerDiff] get_total_sec failed 0", "E"),
            keyLine("17:52:44.694", "DEL"), keyLine("17:52:44.695", "DEL", "Cancelling"), keyLine("17:52:45.013", "DEL"), keyLine("17:52:45.013", "DEL", "Cancelling"),
            keyLine("17:52:52.359", "DEL"), keyLine("17:52:52.360", "DEL", "Cancelling"),
            l("17:53:10.000", "chromium", "[WARNING:net/cert/ev_root_ca_metadata.cc:1] Not implemented"),
        )
        assertEquals("""
            the screen's own log, the last 45 s: 4 lines · 11 of 12 lines looked at · reading took 900 ms, processor 300 ms
                17:52:24.633 opened com.android.chrome/com.google.android.apps.chrome.Main
                17:52:26.003 ended: com.google.android.inputmethod.latin
                17:52:27.962 an app skipped 135 pictures
                17:52:44.694 Delete thrown away: the window had no focus (x3, until 17:52:52.359)
                other warnings and errors: E/XTCC-6.2.0.6 1, W/chromium 1
        """.trimIndent(), MarkLines.block(raw.joinToString("\n") + "\nMARKLINES-END\n0m0.01s 0m0.01s\n0m0.20s 0m0.10s\n", 900))
    }

    @Test fun crashesAndAppsThatHang() {
        val raw = listOf(l("10:00:00.000", "AndroidRuntime", "FATAL EXCEPTION: main", "E"), l("10:00:00.000", "AndroidRuntime", "Process: com.google.android.apps.maps, PID: 20595", "E"),
            l("10:00:00.000", "AndroidRuntime", "java.lang.NullPointerException: Attempt to read Kari", "E"), l("10:00:00.000", "AndroidRuntime", "\tat com.example.A.b(A.java:1)", "E"),
            l("10:00:01.000", "ActivityManager", "ANR in com.example.app (com.example.app/.Main)", "E"),
            l("10:00:02.000", "ActivityManager", "Killing 77:com.android.chrome:sandboxed_process1/u0a45i6 (adj 0): isolated not needed", "I"),
            l("10:00:03.000", "WindowManager", "WIN DEATH: Window{1a2b3c u0 com.example.app/com.example.app.Main}", "I"),
            l("10:00:04.000", "ActivityManager", "Displayed com.example.app/.Main: +1s204ms", "I"),
            l("10:00:05.000", "InputMethodManagerService", "Ignoring showSoftInput of uid 10080: com.android.internal.view.IInputMethodClient\$Stub\$Proxy@1"),
            l("10:00:06.000", "ActivityManager", "Force stopping com.example.app appid=10080 user=0: from pid 1", "I"))
        assertEquals(listOf("CRASHED: com.google.android.apps.maps", "crash reason: java.lang.NullPointerException", "NOT RESPONDING: com.example.app",
            "closed by Android: com.android.chrome:sandboxed_process1", "window lost: com.example.app/com.example.app.Main", "shown com.example.app/.Main: +1s204ms",
            "keyboard refused: asked for by an app that is not in front", "force-stopped: com.example.app"), MarkLines.pick(raw).lines.map { it.substring(13) })
    }

    @Test fun onlyTheLastThreeMinutesAndTheClockMayJump() {
        fun f(t: String, n: Int) = l(t, "Choreographer", "Skipped $n frames!  x", "I")
        val old = MarkLines.pick(listOf(f("09:56:59.000", 31), f("09:57:00.000", 32), f("10:00:00.000", 33)))
        assertEquals(listOf("09:57:00.000 an app skipped 32 pictures", "10:00:00.000 an app skipped 33 pictures"), old.lines)
        assertEquals(180, old.seconds)
        // Klokka stilt 114 s tilbake: linjene før hoppet er fortsatt de nyeste
        assertEquals(listOf("10:01:54.000 an app skipped 31 pictures", "-- the screen's clock went back 114 s here", "10:00:00.000 an app skipped 32 pictures"),
            MarkLines.pick(listOf(f("10:01:54.000", 31), f("10:00:00.000", 32))).lines)
        // Over midnatt
        assertEquals(2, MarkLines.pick(listOf("12-28 23:59:50.000 I/Choreographer( 1): Skipped 31 frames!", "12-29 00:00:10.000 I/Choreographer( 1): Skipped 32 frames!")).lines.size)
        // Samme klokkeslett i går (krasjloggen rekker langt tilbake)
        assertEquals(1, MarkLines.pick(listOf("12-27 10:00:00.000 I/Choreographer( 1): Skipped 31 frames!", "12-28 10:00:01.000 I/Choreographer( 1): Skipped 32 frames!")).lines.size)
    }

    @Test fun theBlockNeverGrowsPastTheLimit() {
        val raw = (0 until 6000).joinToString("\n") { i -> val t = "10:%02d:%02d.%03d".format(i / 3000, i / 50 % 60, i % 50 * 20)
            if (i % 2 == 0) l(t, "ActivityManager", "START u0 {cmp=com.example.app/${"A".repeat(100)}$i} from uid 1", "I") else l(t, "Tag${i % 400}${"x".repeat(25)}", "x") }
        val b = MarkLines.block("$raw\nMARKLINES-END\n", 1)!!
        assertTrue("${b.lines().size} lines", b.lines().size <= MarkLines.MAX_LINES)
        assertTrue("${b.toByteArray().size} bytes", b.toByteArray().size in 6000..MarkLines.MAX_BYTES)
        assertTrue("the newest are kept", "A5998" in b.lines().dropLast(1).last())
        assertTrue(b.lines().last(), " more" in b.lines().last())
    }

    @Test fun aFailedReadingIsNotAnEmptyOne() {
        assertNull(MarkLines.block(null, 1))
        assertNull(MarkLines.block("su: failed to exec", 1))
        assertEquals("the screen's own log, the last 0 s: 0 lines · 0 of 0 lines looked at · reading took 5 ms", MarkLines.block("MARKLINES-END\n", 5))
    }

    @Test fun pressesCloseTogetherShareOneReading() {
        assertFalse("the first press after a restart", MarkLines.shares(-1_000_000L, 5))
        assertTrue(MarkLines.shares(1000, 1000)); assertTrue(MarkLines.shares(1000, 30_999)); assertFalse(MarkLines.shares(1000, 31_000))
    }

    @Test fun oneGentleReadingInTheBackground() {
        val s = MarkLines.script().lines().first()
        assertTrue(s, s.startsWith("nice -n 10 logcat -d ") && " -t 40000 " in s && "GM:S" in s && " '*:W' | nice -n 10 tail -n 6000" in s)
        for (t in MarkLines.TAGS) { assertTrue(t, t in LogQuiet.NEVER); assertFalse(t, t in MarkLines.NOISE) }
        val src = File("../launcher/src/main/java/no/carlink")
        val reader = File(src, "MarkReader.kt").readText()
        assertTrue("never when the car is off", reader.indexOf("Hub.parked.value") in 1 until reader.indexOf("Root.run("))
        assertTrue(reader.indexOf("THREAD_PRIORITY_BACKGROUND") in 1 until reader.indexOf("SystemClock.sleep"))
        assertFalse("no wake lock, no loop", Regex("WakeLock|while \\(|AlarmManager").containsMatchIn(reader))
        assertEquals("one call, from the window", 1, src.walkTopDown().filter { it.extension == "kt" }.sumOf { Regex("MarkReader\\.read\\(").findAll(it.readText()).count() })
    }
}

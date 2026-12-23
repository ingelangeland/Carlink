package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Test

class StartFramesTest {
    @Test fun countsOnlyTheFirstSeconds() {
        val f = StartFrames()
        f.add(900, 500)                      // før hjemmeskjermen åpnes: teller ikke
        f.begin(1_000)
        f.add(1_100, 16); f.add(1_200, 230); f.add(1_300, 35); f.add(1_400, 20)
        f.add(6_001, 900)                    // etter 5 s: teller ikke
        assertEquals("first 5 s: 4 pictures, 2 slow (>34 ms), worst 230 ms, 234 ms lost", f.summary())
    }

    @Test fun tellsWhenTheFirstPictureWasReallyShown() {
        val f = StartFrames()
        assertEquals(-1L, f.firstShownAt)
        f.begin(1_000)
        f.add(1_900, 600, doneAt = 1_880)    // meldingen kommer 20 ms etter at bildet var levert
        f.add(1_950, 16, doneAt = 1_940)
        assertEquals(1_880L, f.firstShownAt)
        f.begin(2_000)                       // hjemmeskjermen bygges på nytt: begynn på nytt
        assertEquals(-1L, f.firstShownAt)
    }

    @Test fun tellsWhatTheSlowPicturesSpentTheTimeOn() {
        val f = StartFrames()
        f.begin(1_000)
        f.add(1_900, 600, 1_880, listOf("layout" to 58L, "touch" to 0L, "graphics commands" to 230L))
        f.add(1_950, 16, 1_940, listOf("layout" to 9L))      // ikke tregt: ingen linje
        assertEquals(listOf("#1 ready 880 ms after opening, took 600 ms: graphics commands 230, layout 58"), f.slowest())
        repeat(20) { f.add(2_000, 50, 2_000, listOf("layout" to 40L)) }
        assertEquals(8, f.slowest().size)
    }

    @Test fun stepsAreTheTimeSinceTheOneBefore() {
        val s = StartSteps()
        assertEquals("", s.summary())
        s.mark("opening", 100); s.mark("views", 230); s.mark("resume", 300); s.mark("resume", 900)
        assertEquals("views 130 · resume 70 ms", s.summary())
    }

    @Test fun jobsOfTheSameKindAreAddedTogether() {
        val t = StartTasks()
        t.add(">>>>> Dispatching to Handler (android.view.Choreographer\$FrameHandler) {1f0a} android.view.Choreographer\$FrameDisplayEventReceiver@3bc8bc: 0", 400)
        t.add(">>>>> Dispatching to Handler (android.view.Choreographer\$FrameHandler) {1f0a} android.view.Choreographer\$FrameDisplayEventReceiver@77: 0", 100)
        t.add(">>>>> Dispatching to Handler (android.app.ActivityThread\$H) {2b} null: 159", 300)
        t.add(">>>>> Dispatching to Handler (a.b) {2b} null: 1", 7)       // for liten til å telle
        assertEquals("android.view.Choreographer\$FrameHandler android.view.Choreographer\$FrameDisplayEventReceiver 500 ms (2) · " +
            "android.app.ActivityThread\$H 159 300 ms (1)", t.summary())
    }

    @Test fun findsTheCompiledCodeNextToTheApp() {
        val dir = java.nio.file.Files.createTempDirectory("carlink").toFile()
        val apk = java.io.File(dir, "base.apk").path
        assertEquals("none found", Perf.compiledSize(apk))
        java.io.File(dir, "oat/arm64").mkdirs(); java.io.File(dir, "oat/arm64/base.odex").writeBytes(ByteArray(70_560))
        assertEquals("base.odex 68 kB", Perf.compiledSize(apk))
        dir.deleteRecursively()
    }
}

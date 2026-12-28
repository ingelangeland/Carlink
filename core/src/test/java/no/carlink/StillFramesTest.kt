package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Menyen mens den er åpen og ikke glir. */
class StillFramesTest {
    private val p = longArrayOf(1000, 0, 500, 100, 4000)

    @Test fun onlyWhatIsDrawnBetweenTheGlides() {
        val s = StillFrames(1000)
        s.add(1200, 90, p)                                   // menyen toner inn
        s.add(1600, 8, p); s.add(1616, 20, p); s.add(1616, 20, p)      // det siste er meldt to ganger
        s.glides(true, 2000); s.add(1990, 99, p); s.add(2100, 99, p); s.glides(false, 2450)
        s.add(2400, 99, p)                                   // målt etter at glidningen var ferdig, men tegnet i den
        s.add(3000, 40, longArrayOf(3000, 0, 1500, 100, 30000))
        s.end(4500); s.add(4600, 99, p)
        assertEquals("menu standing still: 3 pictures in 2 s, 2 late (over 17 ms), 1 over 34 ms, on average wait 1.6, layout 0.0, draw 0.8, upload 0.1, gpu 12.6 ms, " +
            "longest 40 ms (wait 3, layout 0, draw 1, upload 0, gpu 30)", s.line())
    }

    @Test fun nothingDrawnNoLine() { val s = StillFrames(0); s.glides(false, 700); s.end(900); assertNull(s.line()) }

    /** Den samme listen fylles på nytt for hvert bilde: det lengste må ha sine egne tall. */
    @Test fun theSameArrayIsReused() {
        val s = StillFrames(0); val a = longArrayOf(9000, 0, 0, 0, 9000); s.add(600, 30, a); a.fill(0); s.add(700, 5, a); s.end(1000)
        assertEquals("longest 30 ms (wait 9, layout 0, draw 0, upload 0, gpu 9)", s.line()!!.substringAfter("ms, ").substringAfter("ms, ").substringAfter(" ms, ").let { it.substring(it.indexOf("longest")) })
    }
    /** Lukket midt i en glidning: tiden i den telles ikke. */
    @Test fun closedInAGlide() { val s = StillFrames(0); s.add(600, 5, p); s.glides(true, 1500); s.end(9000); assertEquals("1 s", s.line()!!.substringAfter("in ").substringBefore(",")) }
}

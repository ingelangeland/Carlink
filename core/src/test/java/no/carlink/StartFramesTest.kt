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
}

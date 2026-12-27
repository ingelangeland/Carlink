package no.carlink

import org.junit.Assert.*
import org.junit.Test

class OneRunTest {
    private val r = OneRun(); private var killed = 0
    @Test fun usual() { val a = r.begin()!!; assertTrue(r.started(a) { killed++ }); assertNull(r.begin()); assertTrue(r.current(a)); r.stop(); assertEquals(1, killed); assertFalse(r.current(a)); r.stop(); assertEquals(1, killed) }
    /** Lukket i samme øyeblikk som den ble åpnet: stoppes i det den kommer i gang. */
    @Test fun stoppedBeforeItGotGoing() { val a = r.begin()!!; r.stop(); assertFalse(r.started(a) { killed++ }); assertEquals(1, killed) }
    @Test fun openedAgainAtOnce() {
        val a = r.begin()!!; r.stop(); val b = r.begin()!!
        assertFalse(r.started(a) { killed++ }); r.ended(a); assertTrue(r.current(b)); assertTrue(r.started(b) { killed += 10 }); r.stop(); assertEquals(11, killed)
    }
    @Test fun endedByItself() { val a = r.begin()!!; r.started(a) { killed++ }; r.ended(a); r.stop(); assertEquals(0, killed); assertNotNull(r.begin()) }
}

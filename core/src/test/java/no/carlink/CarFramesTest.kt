package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tolkningen av bilens meldinger ble flyttet ut av JoyMouseService (3.1.2). Regelen «samme svar»: tolkningen slik den var
 * i 3.1.1 ligger her, og begge kjøres på over 2000 ekte meldinger fra bilen (carframes.txt) og vanskelige tilfeller,
 * med musa av/på og like etter start. Ett eneste ulikt svar stopper bygget.
 */
class CarFramesTest {
    private val known = hashSetOf(0x57, 0x11, 0x30, 0x22, 0x0a)
    private val wheel = hashSetOf(0x01, 0x02, 0x04, 0x05, 0x10, 0x11)
    private val stick = hashSetOf(0x10, 0x2a, 0x32, 0x33, 0x34, 0x81, 0x82)

    /** JoyMouseService.parse slik den var i 3.1.1 – hva den gjorde, som tekst. [wanted] = musa på, [after] = > 0,8 s etter start. */
    private fun old(line: String, wanted: Boolean, after: Boolean): List<String> {
        val ev = ArrayList<String>()
        val i = line.indexOf("rxData:")
        if (i < 0) return ev
        ev += "tap " + line.substringAfter("rxData:").substringBefore(',').trim()
        val end = line.indexOf(',', i).let { if (it < 0) line.length else it }
        val parts = line.substring(i + 7, end).trim().split(' ')
        if (parts.size < 4) return ev
        val b = IntArray(parts.size) { parts[it].toIntOrNull(16) ?: -1 }
        ev += "frame"
        if (b.size >= 4 && (b[0] == 0x21 && b[2] !in wheel || b[0] == 0x22 && b[2] !in stick) && after)
            ev += "unknown ${parts[0]} ${parts[2]} ${parts[3]}"
        if (after) { if (b[0] == 0x21) { if (b[3] == 1) ev += "wheel ${parts[2]}" } else if (b[0] !in known) ev += "new ${b[0]}" }
        if (b[0] == 0x21 && b[2] == 0x05 && b[3] == 1 && after) ev += "hangup"
        if (b[0] == 0x21 && b[2] == 0x04 && b[3] == 1 && after) ev += "answer"
        if (b[0] == 0x2a && b[1] == 0x0a) ev += "call ${b[2] == 0x0b}"
        if (b[0] == 0x2a && b[1] == 0x0a && b[2] == 0x07 && b.size >= 5 && b[4] >= 0) ev += "mute ${b[4] and 0x80 != 0}"
        if (b[0] == 0x0a && b[1] == 4 && b[3] >= 0) ev += "doors ${b[3] and 0xf8}"
        when {
            b[0] == 0x57 && b.size >= 14 && b[8] == 0 && wanted -> ev += "touch ${b[12] != 0 || b[13] != 0} $after"
            b[0] == 0x57 && b.size >= 14 && b[8] == 0x10 && wanted -> ev += "pos ${b[12]} ${b[13]}"
            b[0] == 0x22 && b.size >= 4 && b[2] != 0x10 && b[2] != 0x81 && b[2] != 0x82 && after -> ev += "button ${b[2]} ${b[3]}"
            b[0] == 0x22 && b.size >= 4 && b[2] == 0x10 && wanted && after -> ev += "press ${b[3] == 1}"
        }
        return ev
    }

    /** Det samme slik JoyMouseService gjør det nå, med CarFrames. */
    private fun now(line: String, wanted: Boolean, after: Boolean): List<String> {
        val ev = ArrayList<String>()
        val text = CarFrames.payload(line) ?: return ev
        ev += "tap $text"
        val parts = text.split(' ')
        if (parts.size < 4) return ev
        val b = CarFrames.bytes(parts)
        ev += "frame"
        if (CarFrames.unknownButton(b) && after) ev += "unknown ${parts[0]} ${parts[2]} ${parts[3]}"
        if (after) { if (b[0] == 0x21) { if (b[3] == 1) ev += "wheel ${parts[2]}" } else if (b[0] !in CarFrames.KNOWN_FRAMES) ev += "new ${b[0]}" }
        if (CarFrames.hangUp(b) && after) ev += "hangup"
        if (CarFrames.answer(b) && after) ev += "answer"
        CarFrames.inCall(b)?.let { ev += "call $it" }
        CarFrames.muted(b)?.let { ev += "mute $it" }
        CarFrames.doors(b).let { if (it >= 0) ev += "doors ${it and 0xf8}" }
        when (CarFrames.kind(b)) {
            CarFrames.STICK_TOUCH -> if (wanted) ev += "touch ${CarFrames.stickDown(b)} $after"
            CarFrames.POSITION -> if (wanted) ev += "pos ${b[12]} ${b[13]}"
            CarFrames.CAR_BUTTON -> if (after) ev += "button ${b[2]} ${b[3]}"
            CarFrames.STICK_PRESS -> if (wanted && after) ev += "press ${b[3] == 1}"
        }
        return ev
    }

    private val real: List<String> by lazy {
        javaClass.classLoader!!.getResource("carframes.txt")!!.readText().lines().filter { it.startsWith("rxData:") }
            .map { "1766248000.123 D/XCarBusLexusCar( 2670): $it" }
    }

    private val tricky = listOf(
        "", "nothing here", "rxData:", "rxData:57", "rxData:57 12 0", "rxData: 22 2 10", "rxData:22 2 10 1",
        "rxData:22 2 10 1,length:4", "x rxData:22 2 34 1 ,length:4", "rxData:22 2 81 1", "rxData:22 2 82 0", "rxData:22 2 99 1",
        "rxData:21 2 5 1", "rxData:21 2 5 0", "rxData:21 2 4 1", "rxData:21 2 7 1", "rxData:21 2 zz 1",
        "rxData:2a a b 0", "rxData:2a a 7 0", "rxData:2a a 7 0 8d", "rxData:2a a 7 0 d", "rxData:2a a 7 0 zz", "rxData:2a b 7 0 8d",
        "rxData:a 4 0 a0", "rxData:a 4 0 zz", "rxData:a 4 0 ff 0", "rxData:a 5 0 80",
        "rxData:57 12 0 0 0 0 0 0 0 0 0 0 0 0", "rxData:57 12 0 0 0 0 0 0 0 0 0 0 5 0", "rxData:57 12 0 0 0 0 0 0 10 0 0 0 80 7f",
        "rxData:57 12 0 0 0 0 0 0 10 0 0 0 80", "rxData:57 12 0 0 0 0 0 0 zz 0 0 0 80 7f", "rxData:57  12 0 0", "rxData:60 8 2 e1 12 0 73 0",
        "rxData:820 ", "rxData:11 8 0 0 0 0 0 0 0 0 ,length:10", "rxData:30 1 2 3", "a,b rxData:22 2 32 1, rxData:22 2 33 1",
    )

    @Test fun sameAsBeforeOnRealFramesAndTrickyInput() {
        assertTrue("too few real frames: ${real.size}", real.size > 2000)
        var n = 0
        for (line in real + tricky) for (wanted in listOf(true, false)) for (after in listOf(true, false)) {
            assertEquals("«$line» wanted=$wanted after=$after", old(line, wanted, after), now(line, wanted, after)); n++
        }
        assertTrue(n > 8000)
    }

    @Test fun knownFramesMeanWhatTheyShould() {
        fun b(s: String) = CarFrames.bytes(s.split(' '))
        assertEquals(CarFrames.POSITION, CarFrames.kind(b("57 12 0 0 0 0 0 0 10 0 0 0 80 7f")))
        assertEquals(CarFrames.STICK_TOUCH, CarFrames.kind(b("57 12 0 0 0 0 0 0 0 0 0 0 5 0")))
        assertEquals(CarFrames.STICK_PRESS, CarFrames.kind(b("22 2 10 1")))
        assertEquals(CarFrames.CAR_BUTTON, CarFrames.kind(b("22 2 34 1")))          // Hjem
        assertEquals(CarFrames.OTHER, CarFrames.kind(b("22 2 81 1")))
        assertTrue(CarFrames.hangUp(b("21 2 5 1")))
        assertEquals(true, CarFrames.muted(b("2a a 7 0 8d")))
        assertEquals(false, CarFrames.muted(b("2a a 7 0 d")))
        assertEquals(0xa0, CarFrames.doors(b("a 4 0 a0")))
        assertEquals(-1, CarFrames.doors(b("a 5 0 a0")))
    }
}

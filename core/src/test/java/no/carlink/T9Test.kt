package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class T9Test {
    @Test fun firstName() {
        assertEquals(0..2, T9.nameHit("Kari Nordmann", "527"))
        assertEquals(0..2, T9.nameHit("Lars Jensen", "527"))
        assertEquals(0..4, T9.nameHit("Mamma", "62662"))
    }

    @Test fun lastName() {
        assertEquals(4..6, T9.nameHit("Ola Nordmann", "667"))
        assertEquals(5..7, T9.nameHit("Lars Jensen", "536"))
    }

    @Test fun onlyFromTheStartOfAWord() {
        assertNull(T9.nameHit("Kari", "27"))          // «ar» inne i ordet teller ikke
        assertNull(T9.nameHit("Ola", "6527"))          // lengre enn navnet
    }

    @Test fun norwegianLetters() {
        assertEquals(0..0, T9.nameHit("Øyvind", "6"))
        assertEquals(0..1, T9.nameHit("Åse", "27"))
        assertEquals(0..1, T9.nameHit("Ærlig", "27"))
    }

    @Test fun numbers() {
        assertEquals(4..6, T9.numberHit("+47 527 11 200", "527"))
        assertEquals(0..2, T9.numberHit("527 11 200", "527"))
        assertEquals(1..5, T9.numberHit("+47 527 11 200", "4752"))
        assertNull(T9.numberHit("900 00 000", "527"))
        assertNull(T9.numberHit("900 00 000", "00"))   // bare fra starten
    }

    @Test fun matches() {
        assertTrue(T9.matches("Jarle Bakke", "527 11 200", "527"))
        assertTrue(T9.matches("Anyone", "1", ""))
        assertFalse(T9.matches("Per Hansen", "412 34 567", "527"))
    }
}

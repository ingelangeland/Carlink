package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsMatchTest {
    private fun m(num: String, text: String, at: Long) = SmsMatch.M(num, text, at)

    @Test fun storedSmsIsTheSame() {
        assertTrue(SmsMatch.same(m("90000000", "Hei", 1_000_000), m("90000000", "Hei ", 1_002_000)))
        assertTrue(SmsMatch.same(m("", "Hei", 1_000_000), m("90000000", "Hei", 1_300_000)))
    }

    @Test fun hiddenTextButSameTimeIsTheSame() = assertTrue(SmsMatch.same(m("", "Innhold skjult", 1_000_000), m("90000000", "Kode 1234", 1_004_000)))

    @Test fun otherMessagesAreNot() {
        assertFalse(SmsMatch.same(m("90000000", "Hei", 1_000_000), m("41000000", "Hei", 1_000_000)))          // en annen avsender
        assertFalse(SmsMatch.same(m("90000000", "Ja", 1_000_000), m("90000000", "Nei", 1_060_000)))           // en annen tekst
        assertFalse(SmsMatch.same(m("90000000", "Ok", 10_000_000), m("90000000", "Ok", 1_000_000)))           // samme tekst, lenge siden
    }

    @Test fun numbers() {
        assertEquals("90000000", SmsMatch.norm("+47 900 00 000")); assertEquals("90000000", SmsMatch.norm("004790000000"))
        assertEquals("90000000", SmsMatch.norm("90000000")); assertEquals("Tannlegen", SmsMatch.norm("Tannlegen"))
        assertTrue(SmsMatch.isNumber("+47 900 00 000")); assertTrue(SmsMatch.isNumber("1985"))
        assertFalse(SmsMatch.isNumber("Kari 2")); assertFalse(SmsMatch.isNumber("Klinikk 90000000")); assertFalse(SmsMatch.isNumber(""))
    }
}

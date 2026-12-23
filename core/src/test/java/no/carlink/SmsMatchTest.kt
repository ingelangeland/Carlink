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

    @Test fun deliveryReportsAreFound() {
        for ((ti, tx) in listOf("Levert" to "Kari", "Kari" to "Levert", "Kari" to "Meldingen er levert", "Leveringsrapport" to "Kari", "Kari" to "Mottatt av Kari",
            "Message delivered" to "Kari", "Kari" to "Delivered", "Delivery report" to "x", "90000000" to "Meldingen din ble levert"))
            assertTrue("$ti / $tx", SmsMatch.isReport(ti, tx, talk = false))
        assertTrue(SmsMatch.isReport("Kari", "Kommer snart", talk = false, sent = listOf("Kommer snart ")))       // varselet gjentar det du sendte
        assertTrue(SmsMatch.isReport("Kari", "Levert.", talk = true))
    }

    @Test fun realMessagesAreNotReports() {
        for (tx in listOf("Hei, er du på vei?", "Pakken er levert i postkassen", "Har du levert bilen?", "Ok", ""))
            { assertFalse(tx, SmsMatch.isReport("Kari", tx, talk = false)); assertFalse(tx, SmsMatch.isReport("Kari", tx, talk = true)) }
        assertFalse(SmsMatch.isReport("Kari", "Meldingen er levert til sjefen", talk = true))
        assertFalse(SmsMatch.isReport("Kari", "Ok", talk = true, sent = listOf("Ok")))                             // samme svar som ditt i en samtale
    }
}

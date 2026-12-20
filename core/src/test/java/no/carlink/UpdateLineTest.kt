package no.carlink

import no.carlink.UpdateLine.Offer
import org.junit.Assert.assertEquals
import org.junit.Test

/** Versjonslinjene: 2.x er lagt ned (eier, 21. desember 2026) – alt henter fra `siste`; en 2.x-app tilbys 3.x uten å nekte. */
class UpdateLineTest {
    @Test fun newLineIsTheDefault() {
        assertEquals("3", UpdateLine.normalize(null))
        assertEquals("3", UpdateLine.normalize(""))
        assertEquals("3", UpdateLine.normalize("x"))
        assertEquals("3", UpdateLine.normalize(" 2 "))        // 2.x lagt ned: et gammelt valg «2» går tilbake til 3
    }

    @Test fun everythingComesFromTheLatestRelease() {
        assertEquals("https://github.com/ingelangeland/Carlink/releases/download/siste/", UpdateLine.base("3"))
        assertEquals("https://github.com/ingelangeland/Carlink/releases/download/siste/", UpdateLine.base("2"))
        assertEquals("siste", UpdateLine.tag(null))
    }

    @Test fun majorAndLineOfAVersion() {
        assertEquals("2", UpdateLine.major("2.2.5"))
        assertEquals("3", UpdateLine.major("3.0.0"))
        assertEquals("", UpdateLine.major(""))
        assertEquals("", UpdateLine.major("abc"))
        assertEquals("2", UpdateLine.lineOf("2.2.4"))
        assertEquals("3", UpdateLine.lineOf("3.1.0"))
        assertEquals("3", UpdateLine.lineOf(null))
    }

    @Test fun sameLineWorksLikeBefore() {
        assertEquals(Offer.NEWER, UpdateLine.offer(301, "3.0.1", 300, "3.0.0"))
        assertEquals(Offer.NONE, UpdateLine.offer(300, "3.0.0", 300, "3.0.0"))
        assertEquals(Offer.NONE, UpdateLine.offer(299, "3.0.0", 300, "3.0.0"))
        // Gammel versjon.json uten navn eller en lokal testversjon: bare byggnummeret teller, som før
        assertEquals(Offer.NEWER, UpdateLine.offer(301, "", 1, "3.0.0"))
        assertEquals(Offer.NEWER, UpdateLine.offer(301, "3.0.0", 1, ""))
    }

    @Test fun goingBackToTwoWithTheSameBuildNumberIsOffered() {
        // Begge linjene bygges i samme kjøring: samme byggnummer → Android godtar det
        assertEquals(Offer.SWITCH, UpdateLine.offer(300, "2.2.5", 300, "3.0.0"))
        assertEquals(Offer.SWITCH, UpdateLine.offer(305, "2.2.5", 300, "3.0.0"))
    }

    @Test fun andBackToThreeAgain() {
        assertEquals(Offer.SWITCH, UpdateLine.offer(300, "3.0.0", 300, "2.2.5"))
        assertEquals(Offer.SWITCH, UpdateLine.offer(310, "3.0.2", 300, "2.2.5"))
    }

    @Test fun anOlderBuildInTheOtherLineIsNeverOffered() =
        assertEquals(Offer.TOO_OLD, UpdateLine.offer(299, "2.2.5", 300, "3.0.0"))

    @Test fun theTwoLineStillGetsItsOwnFixes() =
        assertEquals(Offer.NEWER, UpdateLine.offer(310, "2.2.6", 300, "2.2.5"))
}

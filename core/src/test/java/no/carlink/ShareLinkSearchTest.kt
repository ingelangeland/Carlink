package no.carlink

import no.carlink.ShareLinkSearch.Fail
import org.junit.Assert.*
import org.junit.Test

/** Google kjenner ikke alltid en lenke som nettopp er laget (27. desember 2026 21:25–21:29). Klokka er lagd, så testene venter ikke. */
class ShareLinkSearchTest {
    private val link = "https://maps.app.goo.gl/AbC12"
    private val place = "https://www.google.com/maps/place/X"
    private var t = 1_000L
    private val pauses = ArrayList<Long>()
    private var asked = 0
    private var stopAt = Long.MAX_VALUE

    private fun run(took: Long = 300, answer: (Int) -> Pair<Int, String?>) = ShareLinkSearch(
        { _, _ -> t += took; answer(asked++) }, { t }, { ms -> pauses += ms; t = minOf(t + ms, maxOf(t, stopAt)) }, { t >= stopAt }).run(link)

    @Test fun aFreshLinkIsFoundOnTheThirdTry() {
        val r = run { if (it < 2) 404 to null else 302 to place }
        assertEquals(place, r.url); assertNull(r.fail); assertEquals(3, r.tries)
        assertEquals("404 · 404 · 302", r.answers); assertEquals(listOf(700L, 1_000L), pauses)
    }
    @Test fun aLinkThatDoesNotExistEndsWithin25Seconds() {
        val r = run { 404 to null }
        assertNull(r.url); assertEquals(Fail.DEAD, r.fail)
        assertTrue("gikk ${t - 1_000} ms", t - 1_000 in 18_000..ShareLinkSearch.FRESH_MS + 500)
        assertEquals(ShareLinkSearch.PAUSES_MS.toList(), pauses.take(7)); assertEquals(pauses.size + 1, r.tries)
    }
    @Test fun aLinkKnownLateIsStillFound() = assertEquals(place, run { if (t < 18_000) 404 to null else 302 to place }.url)
    @Test fun aNewerPlaceStopsTheOldAtOnce() {
        stopAt = 4_000
        val r = run { 404 to null }
        assertEquals(Fail.STOPPED, r.fail); assertNull(r.url); assertEquals("ingen flere spørsmål", 4_000L, t)
    }
    @Test fun aNewerPlaceWhileGoogleAnswersWinsToo() { stopAt = 1_200; assertEquals(Fail.STOPPED, run { 302 to place }.fail); assertEquals(1, asked) }
    @Test fun otherAnswersGetOneMoreTryWithoutAPause() {
        val r = run { 400 to null }
        assertEquals(Fail.DEAD, r.fail); assertEquals(2, r.tries); assertTrue(pauses.isEmpty()); assertEquals("400 no Location · 400 no Location", r.answers)
        asked = 0; assertEquals(place, run { if (it == 0) 500 to null else 302 to place }.url)
    }
    @Test fun noInternetIsSaidAtOnceButABlinkWhileWaitingIsNotTheEnd() {
        assertEquals(1, run { throw java.net.UnknownHostException("hemmelig") }.let { assertEquals(Fail.NO_INTERNET, it.fail); assertEquals("UnknownHostException", it.answers); it.tries })
        asked = 0
        assertEquals(place, run { when (it) { 0 -> 404 to null; 1 -> throw java.net.SocketTimeoutException(); else -> 302 to place } }.url)
        asked = 0
        assertEquals(Fail.NO_INTERNET, run { if (it == 0) 404 to null else throw java.net.SocketTimeoutException() }.fail); assertEquals(3, asked)
    }
    @Test fun slowAnswersNeverGoFarPastTheLimit() { run(5_000) { 404 to null }; assertTrue(t - 1_000 <= 30_000) }
}

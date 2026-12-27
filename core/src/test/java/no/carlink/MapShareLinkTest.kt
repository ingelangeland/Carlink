package no.carlink

import org.junit.Assert.*
import org.junit.Test

class MapShareLinkTest {
    private val route = "https://www.google.com/maps/dir/59.0,5.0/A+place/@59.1,5.1,12z/data=!4m6!3m5?entry=tts&g_ep=x"

    @Test fun shortLinksMustBeFollowedFirst() {
        for (u in listOf("https://maps.app.goo.gl/AbC123", "http://MAPS.app.goo.gl/AbC123?g_st=ac", "https://goo.gl/maps/AbC123")) assertTrue(u, MapShareLink.short(u))
        for (u in listOf(route, "geo:59,5", "https://goo.gl/AbC123", "https://maps.app.goo.gl/", "https://maps.app.goo.gl.evil.com/AbC", "https://music.youtube.com/watch?v=1", "")) assertFalse(u, MapShareLink.short(u))
        assertEquals("https://maps.app.goo.gl/x", MapShareLink.secure("http://maps.app.goo.gl/x"))
    }

    @Test fun theRouteComesAlongWhole() {
        assertEquals(MapShareLink.Next.Done(route), MapShareLink.next(route))
        assertEquals(MapShareLink.Next.Done("https://maps.google.no/?q=1,2"), MapShareLink.next("http://maps.google.no/?q=1,2"))
        assertEquals("tegn URI ikke godtar", MapShareLink.Next.Done("$route|x"), MapShareLink.next("$route|x"))
    }

    @Test fun aSecondShortLinkIsFollowed() =
        assertEquals(MapShareLink.Next.Follow("https://maps.app.goo.gl/B2"), MapShareLink.next("https://maps.app.goo.gl/B2"))

    @Test fun theConsentPageHidesTheRoute() =
        assertEquals(MapShareLink.Next.Done(route), MapShareLink.next("https://consent.google.com/ml?continue=" + java.net.URLEncoder.encode(route, "UTF-8") + "&gl=NO"))

    @Test fun nothingElseIsOpened() {
        for (u in listOf(null, "", "https://example.com/maps/dir", "https://www.google.com/search?q=x", "https://google.com.evil.no/maps/x", "https://www.google.com@evil.no/maps/x",
            "https://consent.google.com/ml?continue=https%3A%2F%2Fexample.com%2F", "javascript:alert(1)", "https://www.google.com/maps/" + "x".repeat(9000)))
            assertEquals("$u", MapShareLink.Next.Dead, MapShareLink.next(u))
    }
}

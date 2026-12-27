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
            assertTrue("$u", MapShareLink.next(u) is MapShareLink.Next.Dead)
    }

    @Test fun whatStandsAfterTheLinkIsNotPartOfIt() {
        for (t in listOf("", ".", ")", "\"", ",", "»")) assertEquals(t, "https://maps.app.goo.gl/AbC12?g_st=ac", MapShareLink.clean("http://maps.app.goo.gl/AbC12?g_st=ac$t"))
        assertEquals("https://goo.gl/maps/AbC12", MapShareLink.clean("https://goo.gl/maps/AbC12."))
        assertNull(MapShareLink.clean("https://maps.app.goo.gl.evil.com/AbC")); assertNull(MapShareLink.clean("se https://maps.app.goo.gl/AbC"))
    }
    /** Alle formene i svarene på 317 offentlige lenker, 27. desember 2026. */
    @Test fun everyFormGoogleGave() {
        for (u in listOf("https://www.google.com/maps/place/X/data=!4m2", "https://maps.google.com?q=1,2&ftid=0x0:0x1", "https://maps.google.com/?q=X", "https://www.google.com/maps/dir//X/data=!4m8",
            "https://www.google.com/maps/@1.0,2.0,15z/data=!3m1", "https://www.google.com/maps/search/1.0,2.0", "https://www.google.com/maps/d/viewer?mid=1", "https://www.google.co.uk/maps/search/x",
            "https://www.google.com.br/maps/place/X", "https://www.google.hu/maps/place/X"))
            assertEquals(MapShareLink.Next.Done(u), MapShareLink.next(u))
    }
    @Test fun theLogSaysWhyWithoutTheAddress() {
        fun why(u: String?) = (MapShareLink.next(u) as MapShareLink.Next.Dead).why
        assertEquals("no Location", why(null)); assertEquals("unknown host", why("https://hemmelig.example/sted"))
        assertEquals("a Google page that is not a map", why("https://www.google.com/sorry/index?continue=hemmelig")); assertEquals("a Google page that is not a map", why("https://play.google.com/store/apps/details?id=x"))
        assertEquals("not a web address", why("intent://hemmelig")); assertEquals("Location too long (9028)", why("https://www.google.com/maps/" + "x".repeat(9000)))
    }
}

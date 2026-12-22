package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistLinkTest {
    @Test fun findsTheList() {
        assertEquals("PLabc_1-2", PlaylistLink.id("https://music.youtube.com/playlist?list=PLabc_1-2&si=xyz"))
        assertEquals("OLAK5uy_k", PlaylistLink.id("Hør på dette: https://music.youtube.com/playlist?list=OLAK5uy_k"))
        assertEquals("RDCLAK5", PlaylistLink.id("https://www.youtube.com/watch?v=abc&list=RDCLAK5#t=1"))
        assertEquals("PLxy", PlaylistLink.id("https://music.youtube.com/browse/VLPLxy"))
        assertEquals("LM", PlaylistLink.id(PlaylistLink.playUrl("LM"))); assertEquals("LM", PlaylistLink.id(PlaylistLink.pageUrl("LM")))
    }

    /** Steder fra Google Maps og enkeltsanger skal ikke bli spillelister. */
    @Test fun nothingElse() {
        for (t in listOf("", "https://maps.app.goo.gl/abc?list=PLabc", "geo:59.9,10.7", "https://music.youtube.com/watch?v=abc", "https://example.com/youtube.com/?list=PLabc", "https://music.youtube.com/playlist?list="))
            assertNull(t, PlaylistLink.id(t))
    }

    @Test fun videosComeFromYouTube() {
        assertEquals(true, PlaylistLink.video("https://www.youtube.com/playlist?list=PLa")); assertEquals(true, PlaylistLink.video("Se: https://youtube.com/playlist?list=PLa&si=x"))
        assertEquals(false, PlaylistLink.video("https://music.youtube.com/playlist?list=PLa")); assertEquals(false, PlaylistLink.video("geo:59.9,10.7"))
    }

    @Test fun names() {
        assertEquals("Kjøretur", PlaylistLink.name("Kjøretur", "https://music.youtube.com/playlist?list=PLa"))
        assertEquals("Kjøretur", PlaylistLink.name(null, "Kjøretur: https://music.youtube.com/playlist?list=PLa"))
        assertEquals("", PlaylistLink.name("https://x.y", "https://music.youtube.com/playlist?list=PLa"))
    }
}

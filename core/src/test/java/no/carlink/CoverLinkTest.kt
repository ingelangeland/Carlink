package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Test

class CoverLinkTest {
    @Test fun asksForTheSizeNeeded() {
        assertEquals("https://yt3.googleusercontent.com/AbC=w120-h120-l90-rj", CoverLink.sized("https://yt3.googleusercontent.com/AbC=w60-h60-l90-rj", 120))
        assertEquals("https://yt3.googleusercontent.com/AbC=w120-h120-s-l90-rj", CoverLink.sized("https://yt3.googleusercontent.com/AbC=w60-h60-s-l90-rj", 120))
    }

    @Test fun keepsLinksWithoutASize() = assertEquals("https://i.ytimg.com/vi/x/default.jpg", CoverLink.sized("https://i.ytimg.com/vi/x/default.jpg", 120))

    @Test fun onlyGooglesPictures() {
        for (u in listOf(null, "", "http://yt3.googleusercontent.com/a", "https://example.com/a=w60-h60", "https://evil.com/?https://i.ytimg.com/a", "https://notytimg.com/a", "content://x/1"))
            assertEquals(null, CoverLink.sized(u, 120))
    }
}

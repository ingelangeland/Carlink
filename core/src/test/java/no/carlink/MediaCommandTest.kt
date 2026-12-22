package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaCommandTest {
    @Test fun nextSkipsWhilePlaying() { assertFalse(MediaCommand.nextStarts(true, null, 5000)); assertFalse(MediaCommand.nextStarts(true, 0, 1_000_000)) }

    /** Raske trykk: appen melder pause i noen tideler mellom sangene. */
    @Test fun quickPressesSkip() { for (ms in longArrayOf(0, 90, 500, 3000, 10_000)) assertFalse(MediaCommand.nextStarts(false, 50_000, 50_000 + ms)) }

    @Test fun startsWhenSilent() { assertTrue(MediaCommand.nextStarts(false, 50_000, 60_001)); assertTrue(MediaCommand.nextStarts(false, null, 5)) }

    @Test fun seekThereAndBack() {
        assertEquals(83_000L, MediaCommand.seekMs(MediaCommand.seek(83_000))); assertEquals(0L, MediaCommand.seekMs(MediaCommand.seek(-5)))
        for (a in listOf("next", "seek", "seek:", "seek:x", "seek:-1", "")) assertNull(MediaCommand.seekMs(a))
    }
}

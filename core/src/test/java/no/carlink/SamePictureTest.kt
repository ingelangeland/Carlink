package no.carlink

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SamePictureTest {
    private fun picture(f: (Int) -> Int) = IntArray(256) { 0xFF000000.toInt() or f(it) }

    @Test fun sameCoverInAnotherResolutionIsTheSame() {
        val a = picture { (it / 2) * 0x010101 }
        assertTrue(SamePicture.same(a, a.copyOf()))
        assertTrue(SamePicture.same(a, picture { (it / 2 + 2) * 0x010101 }))
    }

    @Test fun anotherCoverIsNot() {
        val a = picture { 0x203040 }
        assertFalse(SamePicture.same(a, picture { 0x304050 }))
        assertFalse(SamePicture.same(a, picture { if (it < 32) 0xFFFFFF else 0x203040 }))   // samme bunn, annet motiv
        assertFalse(SamePicture.same(a, null)); assertFalse(SamePicture.same(null, a)); assertFalse(SamePicture.same(a, IntArray(4)))
    }
}

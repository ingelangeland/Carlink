package no.carlink

import no.carlink.DeleteKey.Do
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeleteKeyTest {
    @Test fun whatItDoes() {
        assertEquals("the word being typed first", Do.WORD, DeleteKey.what(true, true, true, 1))
        assertEquals(Do.LETTER, DeleteKey.what(false, true, true, 1))
        assertEquals(Do.MARKED, DeleteKey.what(false, false, true, 1))
        assertEquals("Chrome 17:52:44: the word is finished, and there is more text", Do.TEXT, DeleteKey.what(false, false, false, 1))
        assertEquals("not a text field", Do.KEY, DeleteKey.what(false, false, false, 0))
    }

    @Test fun theKeyIsOnlyAReserve() {
        var keys = 0
        DeleteKey.text({ true }) { keys++ }; assertEquals(0, keys)
        DeleteKey.text({ false }) { keys++ }; assertEquals(1, keys)
    }

    /** Hele tegn (kodepunkter), så en emoji av to deler ikke blir en halv, og tastetrykket bare der regelen sier det. */
    @Test fun wiredIn() {
        val root = generateSequence(java.io.File("").absoluteFile) { it.parentFile }.first { java.io.File(it, "launcher/src/main").isDirectory }
        val k = java.io.File(root, "launcher/src/main/java/no/carlink/CarLinkKeyboard.kt").readText().replace("\r\n", "\n")
        val delete = k.substringAfter("private fun delete() {").substringBefore("\n    }\n")
        assertTrue("DeleteKey.text({ ic.deleteSurroundingTextInCodePoints(1, 0) })" in delete); assertFalse("sendKeyEvent" in delete)
        assertFalse("the whole word needs no key either", "sendKeyEvent" in k.substringAfter("private fun clearWord() {").substringBefore("\n    }\n"))
        // Enter sendes som tastetrykk når appen ikke ber om noe annet: da har laget sluppet tastene først
        assertEquals("Delete's reserve and Enter", 2, Regex("sendKeyEvent\\(KeyEvent\\(KeyEvent.ACTION_DOWN").findAll(k).count())
        assertTrue("{ perform() } != true) perform()" in k.substringAfter("private fun action() {").substringBefore("\n    }\n"))
    }
}

package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LexiconTest {
    private fun lex() = Lexicon().apply {
        add("bry", 50); add("bryne", 80); add("bryggen", 30); add("arv", 10); add("Kari", 40); add("lars", 20)
    }

    @Test fun exactFirstThenLonger() {
        assertEquals(listOf("bry", "bryne", "bryggen"), lex().lookup("279"))
    }

    @Test fun mostCommonFirst() {
        val l = Lexicon().apply { add("god", 10); add("hoe", 50) }
        assertEquals(listOf("hoe", "god"), l.lookup("463"))
    }

    @Test fun keysOfWords() {
        assertEquals("5274", lex().seq("Kari"))
        assertEquals("27", lex().seq("Ås"))
        assertNull(lex().seq("hei!"))
    }

    @Test fun sameWordOnce() {
        val l = Lexicon().apply { add("Kari", 5); add("kari", 9) }
        assertEquals(1, l.size)
    }

    @Test fun loadList() {
        val l = Lexicon().apply { load(sequenceOf("og 1000", "i 900", "det 800", "bad line")) }
        assertEquals(3, l.size)
        assertTrue(l.lookup("64").contains("og"))
    }
}

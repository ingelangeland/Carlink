package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Test

class ListPlaceTest {
    private fun tops(n: Int, tall: Int = 100) = IntArray(n) { it * tall }
    private val old = listOf("head", "a", "b", "c", "d")

    @Test fun sameListStaysWhereItWas() { for (y in listOf(0, 1, 99, 100, 250, 499)) assertEquals(y, ListPlace.keep(old, tops(5), old, tops(5), y)) }
    @Test fun somethingNewAboveMovesItJustAsMuch() { assertEquals(350, ListPlace.keep(old, tops(5), listOf("head", "a", "new", "b", "c", "d"), tops(6), 250)) }
    @Test fun somethingNewBelowMovesNothing() { assertEquals(250, ListPlace.keep(old, tops(5), old + "new", tops(6), 250)) }
    @Test fun somethingGoneAbove() { assertEquals(150, ListPlace.keep(old, tops(5), listOf("head", "b", "c", "d"), tops(4), 250)) }
    @Test fun theTopRowIsGoneAndTheNextTakesItsPlace() { assertEquals(200, ListPlace.keep(old, tops(5), listOf("head", "a", "c", "d"), tops(4), 250)) }
    @Test fun topStaysTopEvenWhenSomethingComesFirst() { assertEquals(0, ListPlace.keep(old, tops(5), listOf("new") + old, tops(6), 0)) }
    @Test fun allGone() { assertEquals(250, ListPlace.keep(old, tops(5), listOf("x"), tops(1), 250)); assertEquals(30, ListPlace.keep(emptyList(), tops(0), old, tops(5), 30)) }
    @Test fun twoAlikeUseTheFirst() { assertEquals(120, ListPlace.keep(listOf("h", "a", "a"), tops(3), listOf("h", "a", "a"), tops(3), 120)) }
}

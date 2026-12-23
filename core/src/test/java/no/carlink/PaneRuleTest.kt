package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Test

class PaneRuleTest {
    private val now = listOf("MUSIC", "APPS")
    private fun read(s: String?) = PaneRule.read(s, now)

    /** Eierens skjerm hadde «MAP» lagret da kartet ble fjernet (23. desember 2026): delt visning må likevel få en rute. */
    @Test fun aSavedMapDoesNotLeaveAnEmptyScreen() { assertEquals(listOf("MUSIC"), read("MAP")); assertEquals(listOf("MUSIC"), read("")) }
    @Test fun theMapIsLeftOutOfOldLayouts() { assertEquals(now, read("MAP,MUSIC,APPS")); assertEquals(listOf("APPS"), read("MAP,APPS")) }
    @Test fun aNewLayoutIsReadAsSaved() { assertEquals(listOf("APPS", "MUSIC"), read("APPS,MUSIC")); assertEquals(now, read(null)) }
}

package no.carlink

import org.junit.Assert.*
import org.junit.Test

class MusicPageRulesTest {
    private val all = with(PageKeys) { mapOf("map" to map, "music" to music, "play" to play, "prev" to prev, "next" to next, "songs" to songs, "favorites" to favorites) }

    @Test fun theKeysStandAsInTheDrawing() {
        assertEquals(listOf(1484, 612, 104, 92), PageKeys.map.let { listOf(it.x, it.y, it.w, it.h) })
        assertEquals(listOf(1588, 612, 104, 92), PageKeys.music.let { listOf(it.x, it.y, it.w, it.h) })
        assertEquals(listOf(1533, 485, 110, 110), PageKeys.play.let { listOf(it.x, it.y, it.w, it.h) })
    }
    @Test fun noKeyLiesOnAnotherAndTheListsEndAboveMapAndMusic() {
        val l = all.entries.toList()
        for (i in l.indices) for (j in i + 1 until l.size) { val a = l[i].value; val b = l[j].value
            assertFalse("${l[i].key} ${l[j].key}", a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h) }
        assertTrue(PageKeys.LIST_END < PageKeys.map.y); assertTrue(PageKeys.LIST_TOP > PageKeys.songs.y + PageKeys.songs.h)
    }
    /** Musikken må ha plass til dem også der den er smalest. */
    @Test fun allInsideTheNarrowestMusic() { for ((n, k) in all) assertTrue(n, k.x >= PageShape.card(MusicView.BIG_MAP) && k.x + k.w <= PageShape.WIDE) }
    @Test fun onlyTheKeyThatCanDoMoreIsShown() {
        assertEquals(listOf(false, true, true, true), MusicView.entries.map { PageKeys.hasMap(it) })
        assertEquals(listOf(true, true, true, false), MusicView.entries.map { PageKeys.hasMusic(it) })
    }

    @Test fun pressesTooManyNeverReachTheMap() {
        val k = SpentKey()
        k.stepped(left = false, 5_000)
        for (t in listOf(5_200L, 5_400L, 5_600L, 6_500L)) { assertTrue("$t", k.rests(t)); k.again(t) }
        assertTrue("regnet fra siste trykk", k.rests(7_400)); assertEquals(100, k.left(7_400))
        assertFalse("1,1 s etter det siste: kartet får det", k.rests(7_600)); assertEquals(0, k.left(7_600))
        k.again(7_600); assertFalse(k.rests(7_601))
    }
    @Test fun noRestWithoutAPressOnTheLastStep() {
        val k = SpentKey(); assertFalse("siden åpnes i bare kart", k.rests(0))
        k.stepped(left = true, 100); assertFalse("knappen står der fortsatt", k.rests(150))
        k.stepped(left = false, 200); k.clear(); assertFalse(k.rests(210))
    }
}

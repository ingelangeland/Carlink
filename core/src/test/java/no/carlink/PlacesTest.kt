package no.carlink

import org.junit.Assert.*
import org.junit.Test

/** Plassene musa kan treffe ([Places]). */
class PlacesTest {
    private fun box(l: Int, t: Int, r: Int, b: Int) = SnapLogic.Box(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat())
    private val screen = box(0, 0, 1920, 720)
    private fun text(b: List<SnapLogic.Box>) = b.map { "${it.l.toInt()},${it.t.toInt()},${it.r.toInt()},${it.b.toInt()}" }

    private val log = javaClass.getResource("/mus-okt4-plasser.txt")!!.readText().lines().map { it.trim() }.filter { it.isNotEmpty() && it[0] != '#' }
    private fun rows(kind: String) = log.filter { it.startsWith("$kind ") }.map { l -> l.split(' ').drop(1).map { it.toInt() } }
    private val old = rows("old").map { (l, t, r, b) -> box(l, t, r, b) }
    private val page = rows("page").map { (l, t, r, b) -> box(l, t, r, b) }

    /** Hvor mange ganger musa valgte noe som ikke sto på siden, da prikken gikk som i bilen. */
    private fun missed(list: List<SnapLogic.Box>): Int = rows("dot").count { d ->
        val i = SnapLogic.pick(list, d[1].toFloat(), d[2].toFloat(), 36f, 36f / 95f)
        i >= 0 && Places.stands(list[i], page) == null
    }

    /** Bil-økt 4: Android ga plassene fra siden før i 20 s. Med siden lest rett fra visningene velges bare det som står der. */
    @Test fun thePageOnTheScreenIsTheOneTheMouseGets() {
        fun list(p: PagePlaces?) = Places.find(sequenceOf(Places.Window(7, screen) { old }), 7, p)
        val before = list(null)
        assertEquals(old.size, Places.wrong(before.mine, page))
        val dots = rows("dot").size; assertTrue("$dots", dots > 50)
        assertEquals("every choice in the car was a place that was not there", dots, missed(before.boxes))
        val now = list(PagePlaces(7, page))
        assertEquals(text(page), text(now.boxes)); assertEquals(0, Places.wrong(now.mine, page)); assertEquals(0, missed(now.boxes))
    }

    /** Andre apper leses som før, også når CarLinks side er kjent, og nummeret må stemme. */
    @Test fun otherWindowsAreReadAsBefore() {
        val app = listOf(box(10, 10, 60, 60))
        var asked = 0
        val f = Places.find(sequenceOf(Places.Window(3, screen) { asked++; app }), null, PagePlaces(7, page))
        assertEquals(text(app), text(f.boxes)); assertEquals(1, asked); assertNull(f.over); assertTrue(f.mine.isEmpty())
        // CarLinks side leses ikke fra Android når den er lest fra visningene
        Places.find(sequenceOf(Places.Window(7, screen) { asked++; old }), 7, PagePlaces(7, page)); assertEquals(1, asked)
    }

    /** Et vindu over dekker det bak: midten av knappen avgjør. Prikken hopper over, og dekker ingenting. */
    @Test fun whatLiesUnderAnotherWindowIsNotAButton() {
        val call = box(600, 100, 1300, 500); val answer = listOf(box(700, 300, 900, 400))
        val f = Places.find(sequenceOf(Places.Window(1, screen) { null }, Places.Window(2, call) { answer }, Places.Window(7, screen) { old }), 7, PagePlaces(7, page))
        assertEquals(1, f.over!!.size)
        assertEquals(text(answer) + text(page.filterNot { val x = (it.l + it.r) / 2; val y = (it.t + it.b) / 2; x in 600f..1299f && y in 100f..499f }), text(f.boxes))
        assertTrue(f.boxes.size < page.size + 1)
        assertFalse(Places.free(f.over!!, 700f, 200f)); assertTrue(Places.free(f.over!!, 200f, 200f))
        assertTrue("the edge belongs to the window at the top and left", !Places.free(f.over!!, 600f, 100f) && Places.free(f.over!!, 1300f, 500f))
    }

    @Test fun aFewPointsOffIsTheSamePlace() {
        val b = box(470, 112, 1010, 258)
        assertNotNull(Places.stands(box(472, 110, 1008, 260), listOf(b))); assertNull(Places.stands(box(470, 118, 1010, 264), listOf(b)))
        assertEquals(1, Places.wrong(listOf(b, box(0, 0, 9, 9)), listOf(b)))
    }
}

package no.carlink

import no.carlink.ListName.Song
import no.carlink.ListPage.Entry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Navnet på spillelista (PLAN 2.69), mot køene som ble målt på bilskjermen 28. desember 2026 kl. 16:19–16:34. Sangene er byttet ut med oppdiktede. */
class ListNameTest {
    private fun s(i: Int) = Song(i.toLong(), "Song $i", "Artist $i")
    private fun q(r: IntRange) = r.map { s(it) }
    private fun page(r: IntRange) = r.map { Entry("Song $it", "Artist $it") }
    private val r = ListName()
    private fun shows(i: Int, on: Int = i) = r.shows("Song $i", "Artist $i", on.toLong())

    /** Som målt: køen tømmes, og den nye er der et øyeblikk etter. */
    private fun begin(first: IntRange, page: List<Entry>, before: IntRange = 1..25) {
        r.queue(q(before)); r.start("A", q(before))
        r.queue(emptyList()); r.queue(q(first)); r.plays("A"); r.page("A", page)
    }

    /** Hele det målte forløpet: 49 sanger (26–74), radioen (75–98) kommer inn når ti er igjen, og så en ny liste (99–123). */
    @Test fun measuredRun() {
        begin(26..50, page(26..74))
        for (i in 26..42) assertEquals("A", shows(i))
        for (i in 42..50) { r.queue(q(i..i + 24)); assertEquals("song $i", "A", shows(i)) }
        for (i in 51..65) { r.queue(q(i..74)); assertEquals("song $i", "A", shows(i)) }
        for (i in 66..74) { r.queue(q(i..i + 24)); assertEquals("song $i", "A", shows(i)) }
        for (i in 75..79) { r.queue(q(i..98)); assertNull("radio $i", shows(i)) }
        assertEquals("the list has ended", r.why)
        r.queue(emptyList()); assertNull(shows(79)); assertEquals("the queue was emptied", r.why)
        r.queue(q(99..123)); assertNull(shows(99))
    }
    /** 16:24:21: sangen er tatt ut av køen før den neste har begynt. Navnet skal ikke blinke. */
    @Test fun steadyBetweenSongs() {
        begin(26..50, page(26..74)); assertEquals("A", shows(26))
        r.queue(q(43..67))
        assertEquals("A", shows(42, on = 42)); assertEquals("A", shows(43, on = 42)); assertEquals("A", shows(42, on = 43))
    }
    @Test fun newListWithoutAnEmptyQueue() {
        begin(26..50, page(26..74)); assertEquals("A", shows(26))
        r.queue(q(99..123)); assertNull(shows(26)); assertNull(shows(99)); assertEquals("a new queue", r.why)
    }
    /** En ny liste kan ha sanger fra den gamle: nye plasser betyr ny kø. */
    @Test fun sameSongsInAnotherList() {
        begin(26..50, page(26..74)); shows(26)
        r.queue(emptyList()); r.queue(q(26..50).map { it.copy(id = it.id + 100) })
        assertNull(shows(26, on = 126))
    }
    @Test fun nothingBeforeItPlaysAndThePageIsRead() {
        r.queue(q(1..25)); r.start("A", q(1..25)); assertNull(shows(1))
        r.queue(q(26..50)); assertNull(shows(26))
        r.plays("A"); assertNull(shows(26))
        r.page("A", page(26..74)); assertEquals("A", shows(26))
    }
    /** Samme sang fra starten teller som spiller, men køen er fortsatt den gamle. */
    @Test fun oldQueueIsNeverTheList() {
        r.start("A", q(1..25)); r.queue(q(1..25)); r.plays("A"); r.page("A", page(1..25)); assertNull(shows(1))
    }
    /** YouTube Music var lukket: først kommer den gamle køen tilbake, så lista. */
    @Test fun restoredQueueFirst() {
        r.start("A", emptyList()); r.queue(q(1..12)); assertNull(shows(1))
        r.page("A", page(26..74)); r.queue(q(26..50)); r.plays("A"); assertEquals("A", shows(26))
    }
    @Test fun anotherListInTheMeantime() {
        begin(26..50, page(201..240)); assertNull(shows(26)); assertEquals("the queue does not look like the list", r.why)
    }
    @Test fun failedStartKeepsTheOld() {
        begin(26..50, page(26..74)); assertEquals("A", shows(26))
        r.start("B", q(26..50)); assertNull(shows(26))
        r.failed("B"); assertEquals("A", shows(26))
    }

    /** Kort liste der radioen alt er på plass ved starten. */
    @Test fun shortListWithRadioFromTheStart() {
        begin(26..50, page(26..30))
        for (i in 26..30) assertEquals("A", shows(i))
        assertNull(shows(31))
    }
    /** Radioen spiller en sang som også står i lista: den er brukt. */
    @Test fun radioRepeatsASong() {
        val radio = q(31..50).map { if (it.id == 40L) Song(40, "Song 27", "Artist 27") else it }
        r.start("A", emptyList()); r.queue(q(26..30) + radio); r.plays("A"); r.page("A", page(26..30))
        assertEquals("A", shows(27)); assertNull(r.shows("Song 27", "Artist 27", 40))
    }
    /** En sang er tatt ut av køen. Spiller radioen den senere, er det radio. */
    @Test fun removedSongIsNotFoundInTheRadio() {
        begin(26..29, page(26..30)); assertEquals("A", shows(26))
        r.queue(q(27..29) + q(75..85)); r.queue(q(75..85) + Song(86, "Song 30", "Artist 30"))
        assertNull(r.shows("Song 30", "Artist 30", 86))
    }
    @Test fun addedAndRemovedSongs() {
        begin(26..50, page(26..74))
        r.queue(q(26..27) + Song(200, "Mine", "Me") + q(29..50))
        assertEquals("A", shows(27)); assertNull(r.shows("Mine", "Me", 200)); assertEquals("A", shows(29))
    }
    @Test fun shuffled() {
        val mixed = (26..74).shuffled(java.util.Random(4))
        r.start("A", emptyList()); r.queue(mixed.take(25).mapIndexed { i, n -> s(n).copy(id = 300L + i) }); r.plays("A"); r.page("A", page(26..74))
        assertEquals("A", shows(mixed[0], on = 300)); assertEquals("A", shows(mixed[9], on = 309))
    }
    /** Over 100 sanger: siden viser de 100 første. Resten er ikke bevist, men stopper ikke dem som er det. */
    @Test fun longerThanThePage() {
        begin(1001..1025, page(1001..1100))
        for (i in 1026..1090 step 10) r.queue(q(i - 10..i + 14))
        r.queue(q(1096..1120)); assertEquals("A", shows(1100)); assertNull(shows(1101))
    }

    // Privat liste og Liked music: siden gir ingenting
    @Test fun privateShortList() {
        begin(26..37, emptyList()); r.queue(q(28..52))
        assertEquals("A", shows(37)); assertNull(shows(38))
    }
    @Test fun privateLongListOnlyTheFirstSong() {
        begin(26..50, emptyList()); assertEquals("A", shows(26)); assertNull(shows(27))
    }
    /** Radioen fylte på mens siden ble lest: bare det som var der først, teller. */
    @Test fun radioCameWhileThePageWasRead() {
        r.start("A", emptyList()); r.queue(q(26..31)); r.plays("A"); r.queue(q(26..50)); r.page("A", emptyList())
        assertEquals("A", shows(31)); assertNull(shows(32))
    }

    // Omstart
    private fun again(): ListName { val t = r.save()!!; return ListName().apply { restore(t) } }
    @Test fun restartWithTheSameQueue() {
        begin(26..50, page(26..74)); r.queue(q(60..74)); assertEquals("A", shows(60))
        val n = again(); assertNull(n.shows("Song 60", "Artist 60", 60))
        n.queue(emptyList()); assertNull(n.shows("Song 60", "Artist 60", 60))
        n.queue(q(60..74)); assertEquals("A", n.shows("Song 60", "Artist 60", 60))
        n.queue(q(66..90)); assertNull(n.shows("Song 75", "Artist 75", 75))
    }
    /** Bil av og på: YouTube Music starter på nytt og teller plassene fra 1. */
    @Test fun restartWithNewNumbers() {
        begin(26..50, page(26..74)); r.queue(q(60..74) + q(75..84)); shows(60)
        val n = again(); val new = (62..84).mapIndexed { i, k -> s(k).copy(id = 1L + i) }
        n.queue(new); assertEquals("A", n.shows("Song 62", "Artist 62", 1)); assertEquals("A", n.shows("Song 74", "Artist 74", 13)); assertNull(n.shows("Song 75", "Artist 75", 14))
    }
    @Test fun restartWithAnotherQueue() {
        begin(26..50, page(26..74)); shows(26)
        for (other in listOf(q(201..225), q(26..36).map { it.copy(id = it.id + 500) } + q(301..314), listOf(s(50).copy(id = 1)))) {
            val n = again(); n.queue(other)
            assertNull(n.shows(other[0].title, other[0].artist, other[0].id)); assertEquals("the queue is not the same after a restart", n.why)
        }
    }
    @Test fun brokenFileIsIgnored() {
        begin(26..50, page(26..74)); shows(26); val t = r.save()!!
        for (cut in listOf("", "1", t.dropLast(4), t.take(t.length / 2), t.replace("\nQ\t1\t26", "\nQ\t1\tx"))) { val n = ListName(); n.restore(cut); assertTrue(cut.take(9), !n.active) }
    }
    @Test fun nothingToDoWithoutAList() { assertTrue(!r.active); r.queue(q(1..25)); assertNull(shows(1)); assertNull(r.save()) }

    @Test fun writtenDifferently() {
        fun m(t: String, a: String, qt: String, qa: String) = ListName.matches(Entry(t, a), Song(1, qt, qa))
        assertTrue(m("Night Road (med Mo Berg)", "Aurora Lane", "Night Road (feat. Mo Berg)", "Aurora Lane"))
        assertTrue(m("Night Road", "Aurora Lane og Mo Berg", "Night Road", "Aurora Lane & Mo Berg"))
        assertTrue(m("Night Road", "", "night road", "Aurora Lane"))
        assertTrue(!m("Night Road", "Aurora Lane", "Night Road", "Someone Else"))
        assertTrue(!m("Night Road", "Aurora Lane", "Night Road (Live)", "Aurora Lane"))
    }
}

package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Test

/** Formen er den YouTube Music svarte med 28. desember 2026; navnene er oppdiktede. */
class ListPageTest {
    private fun hex(s: String) = s.replace("\\", "\\\\").replace("\"", "\\x22").replace("[", "\\x5b").replace("]", "\\x5d").replace("{", "\\x7b").replace("}", "\\x7d").replace("/", "\\/")
    private fun column(t: String?) = """{"musicResponsiveListItemFlexColumnRenderer":{"text":{${if (t == null) "" else """"runs":[{"text":"$t"}]"""}},"displayPriority":"HIGH"}}"""
    private fun item(list: String, vararg c: String?) = """{"musicResponsiveListItemRenderer":{"trackingParams":"x","flexColumns":[${c.joinToString(",") { column(it) }}],"menu":{"text":"Play next"},"playlistItemData":{"playlistId":"$list"}}}"""
    private fun page(vararg i: String) = "<script>initialData.push({path: '\\/browse', data: '" + hex(i.joinToString(",")) + "'});</script>"

    @Test fun songsOfTheList() = assertEquals(
        listOf(ListPage.Entry("Blå \"natt\" / dag", "Aurora Lane og Mo Berg"), ListPage.Entry("R&B", "Mo Berg")),
        ListPage.songs(page(item("PL1", "Blå \\\"natt\\\" / dag", "Aurora Lane og Mo Berg", "3:55"), item("PL1", "R\\u0026B", "Mo Berg", "2:01")), "PL1"))
    @Test fun albumHasNoArtist() = assertEquals(listOf(ListPage.Entry("One", "")), ListPage.songs(page(item("OL1", "One", null, "105k plays")), "OL1"))
    /** En privat eller ukjent liste: siden viser 19 forslag, og ingen av dem hører til lista. */
    @Test fun suggestionsAreNotTheList() = assertEquals(emptyList<ListPage.Entry>(), ListPage.songs(page(item("RD9", "One", "Two")), "PL1"))
    @Test fun nothing() = assertEquals(emptyList<ListPage.Entry>(), ListPage.songs("<html></html>", "PL1"))
}

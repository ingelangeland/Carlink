package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MsgCardTest {
    private val linked = 1_766_500_000_000L
    private fun m(id: String, at: Long, me: Boolean = false, title: String = "Kari", from: String = "Kari", conv: String = "sms:90000000", app: String = "SMS", text: String = "Hei") =
        CarPhone.Msg(id, conv, title, if (me) "" else from, text, linked + at, me, app)

    @Test fun aNewMessageGivesACardForItsConversation() {
        val n = MsgCard.of(listOf(m("s1", 5000)), linked)!!
        assertEquals("sms:90000000", n.conv); assertEquals("Kari", n.title); assertEquals("Hei", n.text); assertEquals(0, n.more)
        assertEquals("SMS  ·  NOW", MsgCard.head(n)); assertEquals("SMS · now", MsgCard.line(n))
        assertEquals("SMS · now · 1 more message", MsgCard.line(n.copy(more = 1))); assertEquals("SMS · now · 3 more messages", MsgCard.line(n.copy(more = 3)))
    }

    /** Ved tilkobling kan telefonen sende hele historikken merket «live»: aldri kort for den. */
    @Test fun historySentAsLiveWhenConnectingGivesNoCard() {
        assertNull(MsgCard.of((1..800).map { m("s$it", -it * 60_000L) }, linked))
        assertNull(MsgCard.of(listOf(m("s1", -1)), linked))
    }

    /** Historikk og én ny i samme bolk: bare den nye, og historikken telles ikke med. */
    @Test fun oldMessagesInTheSameBatchAreNotCounted() {
        val n = MsgCard.of((1..200).map { m("s$it", -it * 60_000L) } + m("ny", 2000, text = "Ny"), linked)!!
        assertEquals("Ny", n.text); assertEquals(0, n.more)
    }

    @Test fun nothingWhenTheConnectionTimeIsUnknown() = assertNull(MsgCard.of(listOf(m("s1", 5000)), 0))

    @Test fun ownRepliesAndEmptyMessagesGiveNoCard() {
        assertNull(MsgCard.of(listOf(m("s1", 5000, me = true), m("s2", 6000, text = " ")), linked))
        assertEquals(0, MsgCard.of(listOf(m("s1", 5000), m("s2", 6000, me = true)), linked)!!.more)
    }

    @Test fun severalAtOnceShowTheNewestAndCountTheRest() {
        val n = MsgCard.of(listOf(m("a", 1000, text = "1"), m("c", 3000, text = "3", conv = "sms:2"), m("b", 2000, text = "2"), m("c", 3000, text = "3", conv = "sms:2")), linked)!!
        assertEquals("3", n.text); assertEquals("sms:2", n.conv); assertEquals(2, n.more)
        assertEquals("SMS  ·  NOW  ·  2 MORE MESSAGES", MsgCard.head(n))
        assertEquals("SMS  ·  NOW  ·  1 MORE MESSAGE", MsgCard.head(n.copy(more = 1)))
    }

    @Test fun aMessageWhileACardIsShownCountsTheEarlierOne() {
        val a = MsgCard.of(listOf(m("a", 1000)), linked)!!; val b = MsgCard.of(listOf(m("b", 2000)), linked)!!; val c = MsgCard.of(listOf(m("c", 3000)), linked)!!
        assertEquals(1, MsgCard.join(a, b).more)
        assertEquals(2, MsgCard.join(MsgCard.join(a, b), c).more)
        assertEquals(0, MsgCard.join(b, b).more)
        assertEquals(0, MsgCard.join(null, b).more)
        // En vanlig notifikasjon byttes som før, uten telling
        val other = CarNotifs.Notif("n", "com.snapchat.android", "Snapchat", "Kari", "story", linked)
        assertEquals(0, MsgCard.join(other, b).more); assertEquals(0, MsgCard.join(a, other).more)
        assertEquals("SNAPCHAT  ·  NOW", MsgCard.head(other))
    }

    @Test fun aGroupShowsWhoWroteAndMessengerKeepsItsIcon() {
        val n = MsgCard.of(listOf(m("g", 1000, title = "Familien", from = "Mamma", conv = "${CarPhone.MESSENGER}:Familien", app = "Messenger")), linked)!!
        assertEquals("Familien", n.title); assertEquals("Mamma: Hei", n.text); assertEquals(CarPhone.MESSENGER, n.pkg)
    }
}

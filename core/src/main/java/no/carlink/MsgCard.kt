package no.carlink

/**
 * Kortet øverst når en ny melding kommer (eier, 23. desember 2026: «sms chat kom i meldinger men fikk ikke varsel på den»): hvilke
 * meldinger som gir kort, og hva som står der. Ren regel uten Android, testet i MsgCardTest.
 *
 * Telefonen merker nye meldinger «live», men det merket er ikke nok: ved tilkobling går den gjennom varslene som alt ligger på telefonen,
 * og da kan hele SMS-historikken komme merket «live». Derfor gir bare meldinger fra etter at telefonen koblet til et kort.
 */
object MsgCard {
    /** [fresh] = ukjente meldinger fra andre. [linkedAt] = da telefonen koblet til, på telefonens klokke (0 = vet ikke). Den nyeste gir kortet. */
    fun of(fresh: List<CarPhone.Msg>, linkedAt: Long): CarNotifs.Notif? {
        if (linkedAt <= 0) return null
        val now = fresh.filter { !it.me && it.text.isNotBlank() && it.at >= linkedAt }.distinctBy { it.id }
        val m = now.maxByOrNull { it.at } ?: return null
        // I en gruppe står gruppas navn øverst og avsenderen foran teksten
        val text = if (m.from.isNotBlank() && m.from != m.title) "${m.from}: ${m.text}" else m.text
        return CarNotifs.Notif("msg:${m.id}", if (CarPhone.isMessenger(m.conv)) CarPhone.MESSENGER else "", m.app, m.title.ifBlank { m.from }, text, m.at,
            conv = m.conv, more = now.size - 1)
    }

    /** Kommer en ny melding mens et meldingskort er framme, vises den nye, og den forrige telles med i «more». */
    fun join(shown: CarNotifs.Notif?, n: CarNotifs.Notif): CarNotifs.Notif =
        if (shown == null || shown.conv.isBlank() || n.conv.isBlank() || shown.id == n.id) n else n.copy(more = n.more + shown.more + 1)

    /** Det samme i Showroom og «Classic, new menu»: «SMS · now · 1 more message». */
    fun line(n: CarNotifs.Notif): String = "${n.app} · now" + if (n.more <= 0) "" else " · ${n.more} more message${if (n.more == 1) "" else "s"}"

    /** Linja over navnet: «SMS · NOW», og hvor mange andre som kom samtidig. */
    fun head(n: CarNotifs.Notif): String = "${n.app.uppercase()}  ·  NOW" + when {
        n.more <= 0 -> ""
        n.more == 1 -> "  ·  1 MORE MESSAGE"
        else -> "  ·  ${n.more} MORE MESSAGES"
    }
}

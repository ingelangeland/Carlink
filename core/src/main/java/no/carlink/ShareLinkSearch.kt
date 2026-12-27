package no.carlink

/**
 * Følger en kort delingslenke fra telefonen til den egentlige adressen ([MapShareLink]).
 *
 * Google svarer 404 på en lenke som nettopp er laget, akkurat som på en som ikke finnes (27. desember 2026: 4 av 10 lenker, én av dem virket på andre
 * forsøk). Derfor spørres det igjen med korte pauser til den virker, eller [FRESH_MS] er gått. Andre feil får ett nytt forsøk.
 *
 * [ask]: svarkoden og hvor svaret peker. [pause]: venter så mange ms, men kommer tilbake med en gang når søket er stoppet. [stopped]: et nyere sted gjelder.
 */
class ShareLinkSearch(
    private val ask: (url: String, timeout: Int) -> Pair<Int, String?>, private val now: () -> Long,
    private val pause: (ms: Long) -> Unit, private val stopped: () -> Boolean
) {
    enum class Fail { NO_INTERNET, DEAD, STOPPED }
    /** [answers] til loggen: svarkode og grunn for hvert forsøk, aldri adressen. */
    class Result(val url: String?, val fail: Fail?, val tries: Int, val answers: String)

    private var notKnown = false        // Google svarte 404

    fun run(link: String): Result {
        val t0 = now()
        val said = ArrayList<String>()
        var pauses = 0; var others = 0
        while (true) {
            if (stopped()) return Result(null, Fail.STOPPED, said.size, said.joinToString(" · "))
            notKnown = false
            val limit = if (pauses > 0) FRESH_MS else TOTAL_MS
            val s = StringBuilder()
            val (url, fail) = follow(link, t0 + limit, s)
            said += s.toString().trim()
            fun end(u: String?, f: Fail?) = Result(u, f, said.size, said.joinToString(" · "))
            if (stopped()) return end(null, Fail.STOPPED)
            if (url != null) return end(url, null)
            if (notKnown) {
                val wait = PAUSES_MS[minOf(pauses++, PAUSES_MS.size - 1)]
                if (now() - t0 + wait > FRESH_MS - 500) return end(null, Fail.DEAD)
                pause(wait)
            } else if (others++ > 0 || fail == Fail.NO_INTERNET && pauses == 0) return end(null, fail)     // uten nett fra starten: si det med en gang
        }
    }

    private fun follow(link: String, until: Long, said: StringBuilder): Pair<String?, Fail?> {
        try {
            var at = MapShareLink.clean(link) ?: MapShareLink.secure(link)
            for (hop in 1..MapShareLink.MAX_HOPS) {
                val left = until - now()
                if (left < 500) { said.append(" out of time"); return null to Fail.NO_INTERNET }
                val (code, location) = ask(at, left.coerceAtMost(5000).toInt())
                said.append(" $code")
                when (val n = MapShareLink.next(location)) {
                    is MapShareLink.Next.Done -> return n.url to null
                    is MapShareLink.Next.Follow -> at = n.url
                    is MapShareLink.Next.Dead -> { notKnown = code == 404; if (!notKnown) said.append(" ${n.why}"); return null to Fail.DEAD }
                }
            }
            said.append(" too many steps"); return null to Fail.DEAD
        } catch (e: java.io.IOException) { said.append(" ${e.javaClass.simpleName}"); return null to Fail.NO_INTERNET }
        catch (e: RuntimeException) { said.append(" ${e.javaClass.simpleName}"); return null to Fail.DEAD }
    }

    companion object {
        const val TOTAL_MS = 10_000L
        /** Så lenge kan en ny lenke være ukjent for Google, regnet fra den kom. */
        const val FRESH_MS = 25_000L
        val PAUSES_MS = longArrayOf(700, 1_000, 1_500, 2_000, 3_000, 4_000, 5_000)
        /** Tar det lenger enn dette, får du vite at CarLink holder på. */
        const val TELL_MS = 3_000L
    }
}

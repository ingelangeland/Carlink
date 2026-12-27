package no.carlink

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.net.HttpURLConnection
import java.net.URL

/** Finner den egentlige adressen bak en kort delingslenke ([MapShareLink]). Leser bare hvor svaret peker, aldri selve siden. Lenker skrives aldri til loggen. */
object ShareLinkResolver {
    private const val TOTAL_MS = 10_000L
    enum class Fail { NO_INTERNET, DEAD }

    /** [done] kalles på skjermtråden, alltid én gang. */
    fun resolve(link: String, done: (url: String?, fail: Fail?) -> Unit) {
        Thread({
            val t0 = SystemClock.elapsedRealtime()
            var url: String? = null; var fail: Fail? = null; var hops = 0
            val said = StringBuilder()                  // svarkode og grunn for hvert steg, aldri adressen
            // En lenke som nettopp er laget, eller et tilfeldig feilsvar: prøv én gang til fra begynnelsen
            for (attempt in 1..2) {
                url = null; fail = null; hops = 0
                try {
                    var at = MapShareLink.clean(link) ?: MapShareLink.secure(link)
                    while (url == null && fail == null) {
                        val left = TOTAL_MS - (SystemClock.elapsedRealtime() - t0)
                        if (left < 500) { fail = Fail.NO_INTERNET; said.append(" out of time"); break }
                        if (++hops > MapShareLink.MAX_HOPS) { fail = Fail.DEAD; said.append(" too many steps"); break }
                        val (code, location) = ask(at, left.coerceAtMost(5000).toInt())
                        said.append(" $code")
                        when (val n = MapShareLink.next(location)) {
                            is MapShareLink.Next.Done -> url = n.url
                            is MapShareLink.Next.Follow -> at = n.url
                            is MapShareLink.Next.Dead -> { fail = Fail.DEAD; said.append(" ${n.why}") }
                        }
                    }
                } catch (e: java.io.IOException) { fail = Fail.NO_INTERNET; said.append(" ${e.javaClass.simpleName}") }
                catch (e: RuntimeException) { fail = Fail.DEAD; said.append(" ${e.javaClass.simpleName}") }
                if (fail != Fail.DEAD || attempt == 2) break
                said.append(" · again:")
            }
            AppLog.i("map", "share link from the phone: ${fail ?: "found"} after ${SystemClock.elapsedRealtime() - t0} ms (answers:$said)")
            Handler(Looper.getMainLooper()).post { done(url, fail) }
        }, "carlink-share-link").apply { isDaemon = true; start() }
    }

    /** Svarkoden og hvor svaret peker. */
    private fun ask(url: String, timeout: Int): Pair<Int, String?> {
        val c = URL(url).openConnection() as HttpURLConnection
        return try {
            c.instanceFollowRedirects = false; c.useCaches = false
            c.connectTimeout = timeout; c.readTimeout = timeout
            val code = c.responseCode
            code to if (code in 300..399) c.getHeaderField("Location") else null
        } finally { c.disconnect() }
    }
}

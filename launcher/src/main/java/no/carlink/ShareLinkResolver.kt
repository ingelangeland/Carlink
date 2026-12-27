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
            try {
                var at = MapShareLink.secure(link)
                while (url == null && fail == null) {
                    val left = TOTAL_MS - (SystemClock.elapsedRealtime() - t0)
                    if (left < 500) { fail = Fail.NO_INTERNET; break }
                    if (++hops > MapShareLink.MAX_HOPS) { fail = Fail.DEAD; break }
                    when (val n = MapShareLink.next(location(at, left.coerceAtMost(5000).toInt()))) {
                        is MapShareLink.Next.Done -> url = n.url
                        is MapShareLink.Next.Follow -> at = n.url
                        MapShareLink.Next.Dead -> fail = Fail.DEAD
                    }
                }
            } catch (e: java.io.IOException) { fail = Fail.NO_INTERNET } catch (e: RuntimeException) { fail = Fail.DEAD }
            // Feilmeldingen fra nettet kan inneholde adressen: bare utfallet skrives
            AppLog.i("map", "share link from the phone: ${fail ?: "found"} after ${SystemClock.elapsedRealtime() - t0} ms, $hops steps")
            Handler(Looper.getMainLooper()).post { done(url, fail) }
        }, "carlink-share-link").apply { isDaemon = true; start() }
    }

    private fun location(url: String, timeout: Int): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        return try {
            c.instanceFollowRedirects = false; c.useCaches = false
            c.connectTimeout = timeout; c.readTimeout = timeout
            if (c.responseCode in 300..399) c.getHeaderField("Location") else null
        } finally { c.disconnect() }
    }
}

package no.carlink

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Finner den egentlige adressen bak en kort delingslenke (reglene: [ShareLinkSearch]). Leser bare hvor svaret peker, aldri selve siden. Lenker skrives aldri til loggen. */
object ShareLinkResolver {
    private val main = Handler(Looper.getMainLooper())

    /** Et søk som går. [stop]: et nyere sted gjelder, og verken [resolve]s done eller slow kalles etterpå. */
    class Search internal constructor(internal val gone: () -> Boolean) {
        internal val latch = CountDownLatch(1)
        internal val stopped get() = latch.count == 0L || gone()
        fun stop() = latch.countDown()
    }

    /** [slow] kalles på skjermtråden når det tar mer enn [ShareLinkSearch.TELL_MS], [done] når det er ferdig (én gang). [gone]: skjermen er borte. Kalles fra skjermtråden. */
    fun resolve(link: String, gone: () -> Boolean, slow: () -> Unit, done: (url: String?, fail: ShareLinkSearch.Fail?) -> Unit): Search {
        val search = Search(gone)
        val tell = Runnable { if (!search.stopped) slow() }
        main.postDelayed(tell, ShareLinkSearch.TELL_MS)
        Thread({
            val t0 = SystemClock.elapsedRealtime()
            val r = ShareLinkSearch(::ask, SystemClock::elapsedRealtime, { search.latch.await(it, TimeUnit.MILLISECONDS) }, { search.stopped }).run(link)
            AppLog.i("map", "share link from the phone: ${r.fail ?: "found"} after ${SystemClock.elapsedRealtime() - t0} ms, ${r.tries} tries (answers: ${r.answers})")
            main.post { main.removeCallbacks(tell); if (!search.stopped) done(r.url, r.fail) }
        }, "carlink-share-link").apply { isDaemon = true; start() }
        return search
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

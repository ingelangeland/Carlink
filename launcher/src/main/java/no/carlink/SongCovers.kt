package no.carlink

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.io.File
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Små cover til sanglista. Bare sangene som vises, hentes; bildene ligger på skjermen etterpå (høyst [KEEP] filer, rundt 1–2 MB),
 * så samme liste ikke bruker mobildata igjen. To tråder som stopper av seg selv, og det sist viste hentes først.
 */
object SongCovers {
    private const val PX = 120
    private const val KEEP = 300
    private val main = Handler(Looper.getMainLooper())
    private val memory = LruCache<String, Bitmap>(60)
    private val waiting = HashMap<String, MutableList<ImageView>>()     // bare på hovedtråden
    private val failed = HashSet<String>()                              // bare på hovedtråden; prøves igjen når lista åpnes på nytt
    private val queue = object : LinkedBlockingDeque<Runnable>() { override fun offer(e: Runnable) = offerFirst(e) }
    private val pool = ThreadPoolExecutor(2, 2, 10, TimeUnit.SECONDS, queue).apply { allowCoreThreadTimeOut(true) }

    /** Lista åpnes: prøv igjen det som ikke lot seg hente sist. */
    fun opened() = failed.clear()

    /** Viser coveret i [v], eller ingenting til det er hentet. */
    fun show(v: ImageView, link: String?) {
        val url = CoverLink.sized(link, PX)
        v.tag = url
        val have = url?.let { memory.get(it) }
        v.setImageBitmap(have)
        if (url == null || have != null || url in failed) return
        waiting[url]?.let { it.add(v); return }
        waiting[url] = mutableListOf(v)
        val dir = File(v.context.cacheDir, "covers")
        pool.execute {
            val b = runCatching { load(dir, url) }.getOrNull()
            main.post {
                if (b != null) memory.put(url, b) else failed.add(url)
                waiting.remove(url)?.forEach { if (b != null && it.tag == url) it.setImageBitmap(b) }
            }
        }
    }

    private fun load(dir: File, url: String): Bitmap? {
        val f = File(dir, Integer.toHexString(url.hashCode()) + "-" + url.length + ".jpg")
        if (f.exists()) BitmapFactory.decodeFile(f.path)?.let { f.setLastModified(System.currentTimeMillis()); return it }
        val data = Playlists.get(url)
        val b = BitmapFactory.decodeByteArray(data, 0, data.size) ?: return null
        dir.mkdirs()
        val tmp = File(dir, f.name + ".tmp")
        runCatching { tmp.writeBytes(data); tmp.renameTo(f) }
        dir.listFiles()?.takeIf { it.size > KEEP + 40 }?.sortedBy { it.lastModified() }?.let { l -> l.take(l.size - KEEP).forEach { it.delete() } }
        return b
    }
}

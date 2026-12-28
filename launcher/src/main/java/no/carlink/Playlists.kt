package no.carlink

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Favoritter i musikkvinduet: spillelister og album i YouTube Music (eier, 22. desember 2026). De legges til med «Del» i YouTube Music,
 * på skjermen eller telefonen. Navn og bilde hentes fra YouTube uten innlogging; private lister gir ikke fra seg noe, og kan få navn selv.
 */
object Playlists {
    data class P(val id: String, val name: String, val video: Boolean = false)

    const val PKG = "com.google.android.apps.youtube.music"
    private const val KEY = "playlists"
    val changed = MutableStateFlow(0)
    private val main = Handler(Looper.getMainLooper())

    fun list(ctx: Context): List<P> {
        val raw = ctx.prefs().getString(KEY, null) ?: return listOf(P("LM", "Liked music"))
        return runCatching { JSONArray(raw).let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { P(it.getString("id"), it.optString("name"), it.optBoolean("video")) } } } }.getOrDefault(emptyList())
    }

    private fun save(ctx: Context, l: List<P>) {
        ctx.prefs().edit().putString(KEY, JSONArray().also { a -> l.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("video", it.video)) } }.toString()).apply()
        changed.value++
    }

    /** Lista som startes når køen er tom ved bilstart. Null = «Do nothing», også når den valgte er tatt bort fra Favorites. */
    fun whenEmpty(ctx: Context): String? = EmptyQueue.chosen(ctx.prefs().getString("emptyQueueList", null), list(ctx).map { it.id })
    fun setWhenEmpty(ctx: Context, id: String?) = ctx.prefs().edit().apply { if (id == null) remove("emptyQueueList") else putString("emptyQueueList", id) }.apply()

    fun add(ctx: Context, id: String, name: String, video: Boolean) {
        val l = list(ctx)
        if (l.none { it.id == id }) { save(ctx, l + P(id, name, video)); AppLog.i("music", "playlist added to Favorites") }
        Toast.makeText(ctx, "Added to Favorites in the music window", Toast.LENGTH_LONG).show()
        fetch(ctx)
    }
    fun remove(ctx: Context, id: String) { save(ctx, list(ctx).filter { it.id != id }); runCatching { file(ctx, id).delete() } }
    fun rename(ctx: Context, id: String, name: String) = save(ctx, list(ctx).map { if (it.id == id) it.copy(name = name) else it })
    fun setVideo(ctx: Context, id: String, video: Boolean) = save(ctx, list(ctx).map { if (it.id == id) it.copy(video = video) else it })
    fun first(ctx: Context, id: String) = save(ctx, list(ctx).sortedByDescending { it.id == id })

    // ---- Navn og bilde

    private fun file(ctx: Context, id: String) = File(File(ctx.filesDir, "playlists").apply { mkdirs() }, "$id.jpg")
    fun picture(ctx: Context, id: String): Bitmap? = file(ctx, id).takeIf { it.exists() }?.let { f -> runCatching { BitmapFactory.decodeFile(f.path)?.let { trim(it) } }.getOrNull() }
    /** YouTube legger brede bilder i en 4:3-ramme med svarte striper oppe og nede: ta dem bort. */
    private fun trim(b: Bitmap): Bitmap = if (b.width * 3 == b.height * 4) Bitmap.createBitmap(b, 0, b.height / 8, b.width, b.height * 3 / 4) else b

    @Volatile private var fetching = false
    private val asked = HashMap<String, Long>()

    /** Henter det som mangler. Hver liste spørres det om høyst én gang i timen. */
    fun fetch(ctx0: Context) {
        val ctx = ctx0.applicationContext
        val now = SystemClock.elapsedRealtime()
        val need = list(ctx).filter { it.id != "LM" && (it.name.isBlank() || !file(ctx, it.id).exists()) && (asked[it.id]?.let { t -> now - t > 3_600_000 } ?: true) }
        if (need.isEmpty() || fetching) return
        fetching = true
        Thread {
            for (p in need) runCatching {
                val o = JSONObject(String(get("https://www.youtube.com/oembed?format=json&url=" + URLEncoder.encode(PlaylistLink.pageUrl(p.id), "UTF-8"))))
                val img = o.optString("thumbnail_url").takeIf { it.startsWith("https://") }?.let { u -> runCatching { get(u) }.getOrNull() }
                if (img != null) file(ctx, p.id).writeBytes(img)
                val title = o.optString("title").removePrefix("Album - ").take(60)
                main.post { if (p.name.isBlank() && title.isNotBlank()) rename(ctx, p.id, title) else changed.value++ }
            }.onFailure { AppLog.i("music", "no name or picture for a playlist (${it.javaClass.simpleName}) – it may be private") }
            main.post { need.forEach { asked[it.id] = now }; fetching = false }
        }.start()
    }

    /** Sangene i lista, så navnet bare vises på dem ([ListName]). Tom på private lister. Leses én gang når lista startes, ca. 80 kB. */
    private fun readPage(id: String) {
        if (id == "LM") { PlayingList.page(id, emptyList()); return }      // «Liked music» er alltid privat
        Thread {
            val songs = runCatching { ListPage.songs(String(get("https://music.youtube.com/playlist?list=" + URLEncoder.encode(id, "UTF-8"), BROWSER)), id) }
                .onFailure { AppLog.i("music", "list name: the list's page could not be read (${it.javaClass.simpleName})") }.getOrDefault(emptyList())
            main.post { PlayingList.page(id, songs) }
        }.start()
    }
    /** Uten navnet på en nettleser svarer YouTube Music at den ikke støttes. */
    private const val BROWSER = "Mozilla/5.0 (Linux; Android 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

    fun get(url: String, agent: String? = null): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        if (agent != null) c.setRequestProperty("User-Agent", agent)
        c.connectTimeout = 8000; c.readTimeout = 8000
        try { if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}"); return c.inputStream.use { it.readBytes() } } finally { c.disconnect() }
    }

    /** YouTube ga ikke fra seg noe bilde til lista (f.eks. YouTube Musics egne lister): bruk coveret til den første sangen i den. */
    private fun borrow(ctx: Context, id: String) {
        if (id == "LM" || list(ctx).none { it.id == id } || file(ctx, id).exists()) return
        val url = CoverLink.sized(MediaListener.songs().firstOrNull()?.cover, 480) ?: return
        Thread {
            runCatching { val b = get(url); if (BitmapFactory.decodeByteArray(b, 0, b.size) != null) file(ctx, id).writeBytes(b) }
                .onSuccess { AppLog.i("music", "playlist: picture taken from its first song"); main.post { changed.value++ } }
        }.start()
    }

    // ---- Avspilling

    private var turn = 0

    /**
     * Start lista: først i bakgrunnen, og hvis ingenting skjer på fem sekunder, ved å åpne den i YouTube Music skjult bak CarLink.
     * [done]: true = spiller, false = kom ikke i gang.
     */
    fun play(ctx0: Context, p: P, done: (Boolean) -> Unit) {
        val ctx = ctx0.applicationContext
        val my = ++turn
        Hub.musicPressedAt = SystemClock.elapsedRealtime()
        val before = Hub.localMedia.value?.let { it.title + "|" + it.artist }
        val url = PlaylistLink.playUrl(p.id)
        PlayingList.start(p.id); readPage(p.id)
        val t0 = SystemClock.elapsedRealtime()
        // Ny sang, eller samme sang fra starten av
        fun started() = Hub.localMedia.value?.let { it.pkg == PKG && it.playing && (it.title + "|" + it.artist != before || it.currentPosition() < SystemClock.elapsedRealtime() - t0) } == true
        val sent = MediaListener.playUri(PKG, url)
        AppLog.i("music", if (sent) "playlist: sent to YouTube Music in the background" else "playlist: YouTube Music is not ready in the background")
        var opened = false
        fun check() {
            if (my != turn) return                        // en annen liste er valgt imens
            val ms = SystemClock.elapsedRealtime() - t0
            if (started()) { PlayingList.plays(p.id); AppLog.i("music", "playlist: playing after ${ms / 100 / 10.0} s${if (opened) " (opened)" else ""}"); if (opened) back(ctx); done(true); main.postDelayed({ if (my == turn) borrow(ctx, p.id) }, 4000); return }
            if (!opened && ms >= (if (sent) 5000 else 0)) { opened = true; open(ctx, url) }
            if (ms > 25_000) { PlayingList.failed(p.id); AppLog.i("music", "playlist: did not start"); if (opened) back(ctx); done(false); return }
            main.postDelayed({ check() }, 500)
        }
        check()
    }

    private fun open(ctx: Context, url: String) {
        AppLog.i("music", "playlist: opening it in YouTube Music")
        val go = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(PKG).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }
            .onFailure { AppLog.caught("music: opening the playlist", it) }; Unit }
        Hub.openHidden?.invoke(PKG, go) ?: go()
    }

    /** Fram med CarLink igjen – bare hvis det er YouTube Music som står fremme, ikke noe du har åpnet selv. */
    private fun back(ctx: Context) {
        if (Hub.frontApp?.invoke() != PKG) return
        runCatching { ctx.startActivity(ReceiverActivity.intent(ctx)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }
    }
}

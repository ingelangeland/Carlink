package no.carlink

import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.util.concurrent.Executors

/**
 * Hvilken spilleliste som spilles nå, bare for lister startet fra Favorites. Reglene er i [ListName]; dette gir dem køen og husker dem over en omstart.
 * Gjør ingenting før en liste er startet. Navn, sanger og id skrives aldri i loggen, og fila blir aldri med i sikkerhetskopien. Alt på hovedtråden.
 */
object PlayingList {
    /** Id-en til lista, eller null når den ikke er sikker. */
    val id = MutableStateFlow<String?>(null)
    private val rule = ListName()
    private val main = Handler(Looper.getMainLooper())
    private val disk = Executors.newSingleThreadExecutor { r -> Thread(r, "carlink-list").apply { isDaemon = true } }
    private var file: File? = null
    private var saved: String? = null
    private var said = ""
    private var song = Triple("", "", -1L)
    private var ytm = false

    /** Ved oppstart av CarLink på bilskjermen. */
    fun init(ctx: Context) {
        val f = File(ctx.applicationContext.noBackupFilesDir, "playing-list.txt")
        disk.execute {
            val text = runCatching { if (f.exists()) f.readText() else null }.getOrNull()
            main.post {
                file = f
                if (text != null && !rule.active) { saved = text; rule.restore(text); MediaListener.readQueue() }
            }
        }
    }

    fun start(list: String) { rule.start(list, MediaListener.queueOf(PlayerState.YTM)); show() }
    fun plays(list: String) { rule.plays(list); show() }
    fun failed(list: String) { rule.failed(list); show() }
    fun page(list: String, songs: List<ListPage.Entry>) {
        AppLog.i("music", "list name: ${songs.size} songs read from the list's page")
        rule.page(list, songs); show()
    }

    // ---- fra MediaListener
    val active get() = rule.active
    fun session(pkg: String) { if (pkg == PlayerState.YTM) rule.newSession() }
    fun queue(pkg: String, q: List<ListName.Song>) { if (pkg == PlayerState.YTM && rule.active) { rule.queue(q); show() } }
    fun song(pkg: String, title: String, artist: String, on: Long) { ytm = pkg == PlayerState.YTM; song = Triple(title, artist, on); if (rule.active || id.value != null) show() }

    private fun show() {
        val now = if (rule.active) rule.shows(song.first, song.second, song.third) else null
        val new = if (ytm) now else null
        id.value = new
        val line = if (new != null) "shown" else "hidden: " + if (now != null) "another app is playing" else rule.why
        if (line != said) { said = line; AppLog.i("music", "list name $line") }
        keep()
    }

    private fun keep() {
        val f = file ?: return
        val text = rule.save()
        if (text == saved) return
        saved = text
        disk.execute {
            runCatching {
                if (text == null) f.delete() else { val t = File(f.path + ".new"); t.writeText(text); if (!t.renameTo(f)) t.delete() }
            }.onFailure { AppLog.caught("music: keeping the playing list", it) }
        }
    }
}

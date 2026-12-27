package no.carlink

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Forbindelsen mellom kartfeltet på musikksiden ([MapFieldView]) og hjelperen ([MapHelper]), som eier skjermen Google Maps tegner på.
 * Det er alltid hjelperen som spør ([MapLinkProvider]): da trenger CarLink ingen egne rettigheter, og hjelperen merker med en gang at CarLink er borte.
 */
object MapLink {
    const val AUTHORITY = "no.carlink.launcher.map"
    private val lock = Object()
    private val queue = ArrayList<Bundle>()
    private var helperPid = -1
    /** Teller hjelperne: den som slutter, må være den feltet har nå. */
    private var number = 0
    /** Feltet som gjelder nå (skjermtråden). */
    private val fields = FieldOwner<MapFieldView>()
    val owner get() = fields.now
    fun release(f: MapFieldView) = fields.release(f)
    private val main = Handler(Looper.getMainLooper())

    /** Google Maps står i feltet, og siden vises. Leses også fra musa og tastaturet. */
    @Volatile var inField = false
    /** Hvor på skjermen feltet er. */
    @Volatile var place: android.graphics.Rect? = null
    /** Er dette stedet i Google Maps på siden? */
    fun covers(x: Float, y: Float) = inField && place?.contains(x.toInt(), y.toInt()) == true

    /** Bare feltet som gjelder ([FieldOwner]), får sende. */
    fun send(from: MapFieldView, cmd: String, fill: Bundle.() -> Unit = {}) { if (fields.may(from)) send(cmd, fill) }
    /** Bilen melder R, og kameraet er på vei (lesetråden). [at]: da bilen sendte det (elapsedRealtime). Se [CameraFocus]. */
    fun cameraComes(at: Long) { if (inField && CameraFocus.mayMove(SystemClock.elapsedRealtime() - at)) send("camera") { putLong("at", at) } }
    private fun send(cmd: String, fill: Bundle.() -> Unit = {}) {
        val b = Bundle().apply { putString("cmd", cmd); fill() }
        synchronized(lock) { queue.add(b); lock.notifyAll() }
    }

    /** En ny hjelper overtar. En gammel som fortsatt spør, får beskjed om å slutte. */
    fun hello(pid: Int) = synchronized(lock) { helperPid = pid; lock.notifyAll() }

    /** Hjelperen henter det som venter, eller venter til noe kommer. */
    fun take(pid: Int, waitMs: Long): ArrayList<Bundle> = synchronized(lock) {
        val end = SystemClock.uptimeMillis() + waitMs
        while (pid == helperPid && queue.isEmpty()) {
            val left = end - SystemClock.uptimeMillis()
            if (left <= 0) break
            lock.wait(left)
        }
        if (pid != helperPid) arrayListOf(Bundle().apply { putString("cmd", "close") })
        else ArrayList(queue).also { queue.clear() }
    }

    fun event(pid: Int, what: String, text: String) {
        if (synchronized(lock) { pid != helperPid }) { AppLog.i("map", "earlier helper: $what $text"); return }
        AppLog.i("map", "$what $text".trim())
        main.post { owner?.helperSaid(what, text) }
    }

    /** Hjelperen startes med root, som lysholderen. [field] får vite når den er borte. */
    fun start(ctx: Context, field: MapFieldView) {
        fields.claim(field)?.let { AppLog.w("map", "an earlier copy of the map page let go"); it.replaced() }
        val mine = ++number
        synchronized(lock) { queue.clear(); helperPid = -1; lock.notifyAll() }
        val apk = ctx.applicationInfo.sourceDir
        Thread({
            runCatching {
                val p = ProcessBuilder("su", "-c", "sh").redirectErrorStream(true).start()
                p.outputStream.write("CLASSPATH=$apk exec app_process /system/bin no.carlink.MapHelper\n".toByteArray())
                p.outputStream.flush()
                p.inputStream.bufferedReader().useLines { l -> l.forEach { if (it.isNotBlank()) AppLog.i("map", "helper: ${it.take(200)}") } }
                AppLog.i("map", "helper ended (code ${p.waitFor()})")
            }.onFailure { AppLog.w("map", "helper could not start with root: ${it.javaClass.simpleName}") }
            main.post { if (mine == number) field.helperGone() }
        }, "carlink-map-helper").apply { isDaemon = true; start() }
    }

    // ---- Tastevinduet på kartets skjerm (JoyMouseService.mapKeys)
    /** Kartets skjerm mens Maps kjører der. */
    @Volatile var keyDisplay: Int? = null; private set
    /** CarLink skriver i sitt eget tekstfelt. */
    @Volatile var ownKeys = false; private set
    fun keys(display: Int?, own: Boolean) { keyDisplay = display; ownKeys = own; JoyMouseService.instance?.mapKeys() }

    // ---- Bilens Tab og Enter som er stoppet på vei til Maps (tastevinduet). Samles til én linje i loggen
    private var stopped = 0
    private val stoppedLog = Runnable { AppLog.i("map", "$stopped Tab/Enter from the car stopped before Maps"); stopped = 0 }
    fun keyStopped() { stopped++; main.removeCallbacks(stoppedLog); main.postDelayed(stoppedLog, 3000) }

    /** Da kartet sist ikke kom i gang (elapsedRealtime), null = aldri. */
    @Volatile var failedAt: Long? = null
    /** Et sted eller en rute fra telefonen, på vei til feltet. Aldri i loggen, og aldri i en Intent mellom CarLinks egne deler. */
    var linkForField: String? = null

    /** Vanlig Google Maps åpnes i hele skjermen: feltet gir slipp på Maps først. */
    fun openingMaps() { if (Looper.myLooper() == Looper.getMainLooper()) owner?.outside() else main.post { owner?.outside() } }
}

/** Eneste vei inn for hjelperen. Bare root og «shell» slipper til (også stengt i manifestet). */
class MapLinkProvider : ContentProvider() {
    override fun onCreate() = true
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val uid = Binder.getCallingUid()
        if (uid != 0 && uid != 2000) throw SecurityException("not allowed")
        val pid = Binder.getCallingPid()
        when (method) {
            "hello" -> MapLink.hello(pid)
            "next" -> return Bundle().apply { putParcelableArrayList("cmds", MapLink.take(pid, arg?.toLongOrNull() ?: 1000L)) }
            "event" -> MapLink.event(pid, arg.orEmpty(), extras?.getString("text").orEmpty())
        }
        return null
    }
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}

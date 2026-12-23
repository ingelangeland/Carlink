package no.carlink

import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.view.InputEvent
import android.view.Surface
import java.lang.reflect.InvocationTargetException

/**
 * BARE LABORATORIET. Kjøres som eget program (app_process), startet med root av [KartLab], og går straks ned til brukeren «shell» (2000):
 * den har rettighetene som trengs, og Android 9 krever at den som sender trykk til en skjerm også eier den.
 *
 * Eier den virtuelle skjermen, åpner Maps på den og sender trykkene videre. Stopper når CarLink ber om det eller er borte.
 */
object MapHelper {
    private const val SHELL = 2000
    private lateinit var ctx: Context
    private lateinit var provider: Any
    private var display: VirtualDisplay? = null
    private var forwarder: Any? = null
    private var component: String? = null
    private var shown = false
    private var carlinkFocused = false
    private var hadMaps = false
    private var lastState = ""
    private val displayId get() = display?.display?.displayId ?: -1

    private val am: Any by lazy { Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)!! }
    private val int = Int::class.javaPrimitiveType!!

    @JvmStatic
    fun main(args: Array<String>) {
        runCatching {
            if (Process.myUid() == 0) { android.system.Os.setgid(SHELL); android.system.Os.setuid(SHELL) }
            @Suppress("DEPRECATION") Looper.prepareMainLooper()
            val at = Class.forName("android.app.ActivityThread")
            val sys = at.getMethod("getSystemContext").invoke(at.getMethod("systemMain").invoke(null)) as Context
            ctx = sys.createPackageContext("com.android.shell", 0)
            connect()
        }.onFailure { println("MAP-FAIL start ${cause(it)}"); System.exit(1) }
        call("hello", null)
        println("MAP-OK uid ${Process.myUid()} pid ${Process.myPid()}")
        Thread({ loop() }, "map-helper").start()
        Looper.loop()
    }

    private fun cause(t: Throwable): Throwable = if (t is InvocationTargetException) t.targetException ?: t else t

    private fun connect() {
        val m = am.javaClass.getMethod("getContentProviderExternal", String::class.java, int, IBinder::class.java)
        val holder = m.invoke(am, KartLab.AUTHORITY, 0, Binder()) ?: error("CarLink's provider was not found")
        provider = holder.javaClass.getField("provider").get(holder) ?: error("CarLink's provider is not running")
    }

    private val callM by lazy {
        Class.forName("android.content.IContentProvider").getMethod("call", String::class.java, String::class.java, String::class.java, Bundle::class.java)
    }
    private fun call(method: String, arg: String?, extras: Bundle? = null): Bundle? = callM.invoke(provider, "com.android.shell", method, arg, extras) as Bundle?
    private fun event(what: String, text: String = "") { call("event", what, Bundle().apply { putString("text", text) }) }

    private fun loop() {
        try {
            while (true) {
                // Står feltet framme, sees det etter Maps hvert sekund. Ellers ligger programmet stille og bruker ingenting.
                val r = call("next", if (shown) "1000" else "20000") ?: break
                r.classLoader = MapHelper::class.java.classLoader
                @Suppress("DEPRECATION") val list = r.getParcelableArrayList<Bundle>("cmds").orEmpty()
                for (c in list) {
                    if (c.getString("cmd") == "close") { release(false); event("closed"); System.exit(0) }
                    runCatching { handle(c) }.onFailure { event("error", "${c.getString("cmd")}: ${cause(it)}") }
                }
                if (list.isEmpty() && shown) runCatching { watch() }.onFailure { event("error", "watch: ${cause(it)}") }
            }
        } catch (t: Throwable) { println("MAP-LOST ${cause(t)}") }
        // CarLink er borte: ta skjermen med seg, så ingenting blir liggende
        runCatching { release(shown) }
        System.exit(0)
    }

    private fun handle(c: Bundle) {
        when (c.getString("cmd")) {
            "surface" -> surface(c)
            "nosurface" -> { shown = false; display?.surface = null }
            "launch" -> { c.getString("component")?.let { component = it }; launch() }
            "full" -> full()
            "focus" -> carlinkFocused = true
            "nofocus" -> carlinkFocused = false
            "touch" -> {
                @Suppress("DEPRECATION") val e = c.getParcelable<android.os.Parcelable>("event") as InputEvent
                val f = forwarder ?: return
                if (forwardM.invoke(f, e) != true) event("error", "touch was refused")
            }
        }
    }
    private val forwardM by lazy { Class.forName("android.app.IInputForwarder").getMethod("forwardEvent", InputEvent::class.java) }

    private fun surface(c: Bundle) {
        @Suppress("DEPRECATION") val s = c.getParcelable<Surface>("surface")
        val w = c.getInt("w"); val h = c.getInt("h"); val dpi = c.getInt("dpi")
        val d = display
        if (d == null) {
            val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            // Samme valg som Androids egen ActivityView bruker
            display = dm.createVirtualDisplay("CarLink map", w, h, dpi, s, DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY)
            runCatching {
                val wm = Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowManagerService").invoke(null)!!
                wm.javaClass.getMethod("dontOverrideDisplayInfo", int).invoke(wm, displayId)
            }.onFailure { event("error", "dontOverrideDisplayInfo: ${cause(it)}") }
            runCatching {
                val im = Class.forName("android.hardware.input.InputManager")
                forwarder = im.getMethod("createInputForwarder", int).invoke(im.getMethod("getInstance").invoke(null), displayId)
            }.onFailure { event("error", "touch cannot be forwarded: ${cause(it)}") }
        } else { d.resize(w, h, dpi); d.surface = s }
        shown = true
        excludeTaps(c.getBinder("window"))
        if (d == null) event("display-created", "id $displayId ${w}x$h dpi $dpi")
        else { event("resized", "${w}x$h"); if (!mapsHere() || !focusedHere()) launch() }
    }

    /** Trykk hvor som helst i CarLinks vindu flytter ikke fokus. Uten dette settes Maps på pause hver gang musikkortet eller feltet trykkes. */
    private fun excludeTaps(window: IBinder?) = runCatching {
        val win = Class.forName("android.view.IWindow\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, window)
        val session = Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowSession").invoke(null)!!
        Class.forName("android.view.IWindowSession").getMethod("updateTapExcludeRegion", Class.forName("android.view.IWindow"), int, int, int, int, int)
            .invoke(session, win, 1, 0, 0, 1920, 720)
    }.onFailure { event("error", "tap region: ${cause(it)}") }

    /** Android 9 flytter ikke en app som alt har fokus. Derfor får CarLink fokus først, og så åpnes Maps på hovedskjermen. */
    private fun full() {
        val c = component ?: return
        val front = stacks().firstOrNull { it.display == 0 && it.tasks.isNotEmpty() }?.tasks?.last()
        shown = false
        if (front != null) am.javaClass.getMethod("setFocusedTask", int).invoke(am, front)
        val out = exec("cmd", "activity", "start-activity", "--display", "0", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER", "-n", c)
        event("full-screen", "${out.replace('\n', ' ').take(200)} · still in the field: ${mapsHere()}")
    }

    private fun launch() {
        val c = component ?: return
        val out = exec("cmd", "activity", "start-activity", "--display", "$displayId", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER", "-n", c)
        event("maps-launched", out.replace('\n', ' ').take(300))
    }

    private fun exec(vararg cmd: String): String {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        p.outputStream.close()
        return p.inputStream.bufferedReader().readText().trim().also { p.waitFor() }
    }

    // ---- Hvilke apper ligger hvor
    private class Stack(val display: Int, val tasks: IntArray, val top: String)
    private fun stacks(): List<Stack> = (am.javaClass.getMethod("getAllStackInfos").invoke(am) as List<*>).filterNotNull().map { s ->
        val k = s.javaClass
        Stack(k.getField("displayId").getInt(s), k.getField("taskIds").get(s) as IntArray, k.getField("topActivity").get(s)?.toString().orEmpty())
    }
    private fun mapsHere() = stacks().any { it.display == displayId && it.tasks.isNotEmpty() }
    private fun focusedHere(): Boolean {
        val s = am.javaClass.getMethod("getFocusedStackInfo").invoke(am) ?: return false
        return s.javaClass.getField("displayId").getInt(s) == displayId
    }

    private fun watch() {
        val here = stacks().filter { it.display == displayId && it.tasks.isNotEmpty() }
        val now = if (here.isEmpty()) "empty – Maps has left the field" else "${here.first().top}, ${if (focusedHere()) "in focus" else "not in focus"}"
        if (now != lastState) { lastState = now; event("field-shows", now) }
        if (here.isNotEmpty()) hadMaps = true
        else if (hadMaps) { hadMaps = false; event("left"); return }      // Tilbake i Maps: ut av prøven, ikke et tomt felt
        // Prøven ble åpnet på nytt mens den alt vises, og fikk fokus: uten fokus står Maps på pause.
        // Bare når CarLink selv har fokus – aldri når noe annet (anrop, kamera) ligger foran.
        if (here.isNotEmpty() && carlinkFocused && !focusedHere()) launch()
    }

    /**
     * Når skjermen tas bort, flytter Android Maps til hovedskjermen og legger det øverst (så en rute kan gå videre).
     * Det som lå øverst på hovedskjermen, hentes derfor fram igjen med en gang.
     * Døde CarLink mens feltet sto framme, åpnes hjemskjermen i stedet, så Maps ikke blir liggende i fullskjerm.
     */
    private fun release(home: Boolean) {
        val d = display ?: return
        val front = runCatching { stacks().firstOrNull { it.display == 0 && it.tasks.isNotEmpty() }?.tasks?.last() }.getOrNull()
        d.release(); display = null; forwarder = null
        if (home) exec("cmd", "activity", "start-activity", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
        else if (front != null) runCatching { am.javaClass.getMethod("setFocusedTask", int).invoke(am, front) }.onFailure { println("MAP-FAIL front ${cause(it)}") }
        println("MAP-RELEASED (${if (home) "home" else "front task $front"})")
    }
}

package no.carlink

import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.view.InputEvent
import android.view.Surface
import java.lang.reflect.InvocationTargetException

/**
 * Kjøres som eget program (app_process), startet med root av [MapLink], og går straks ned til brukeren «shell» (2000): den har rettighetene som trengs,
 * og Android 9 krever at den som sender trykk til en skjerm også eier den.
 *
 * Eier den virtuelle skjermen, åpner Google Maps på den og sender trykkene videre. Slutter når CarLink ber om det eller er borte. Holder ingenting våkent.
 */
object MapHelper {
    private const val SHELL = 2000
    private const val RESIZE_MS = 300L
    private lateinit var ctx: Context
    private lateinit var provider: Any
    private var display: VirtualDisplay? = null
    private var forwarder: Any? = null
    private var component: String? = null
    private var window: IBinder? = null
    private var shown = false
    private var carlinkFocused = false
    /** CarLink trenger tastaturet selv: da skal Maps ikke hente fokus tilbake. */
    private var own = false
    private var hadMaps = false
    /** CarLink har fått fokuset fordi ryggekameraet kommer ([CameraFocus]). 0 = nei. */
    private var cameraAt = 0L
    private var lastState = ""
    private val displayId get() = display?.display?.displayId ?: -1

    private val am: Any by lazy { Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)!! }
    private val int = Int::class.javaPrimitiveType!!
    private val bool = Boolean::class.javaPrimitiveType!!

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
        val holder = m.invoke(am, MapLink.AUTHORITY, 0, Binder()) ?: error("CarLink's provider was not found")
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
                // Står feltet framme, sees det etter Maps hvert sekund. Ellers ligger programmet stille.
                val r = call("next", if (shown) "1000" else "20000") ?: break
                r.classLoader = MapHelper::class.java.classLoader
                @Suppress("DEPRECATION") val list = r.getParcelableArrayList<Bundle>("cmds").orEmpty()
                for (c in list) {
                    if (c.getString("cmd") == "close") { val how = release(); event("closed", how); System.exit(0) }
                    runCatching { handle(c) }.onFailure { event("error", "${c.getString("cmd")}: ${cause(it)}") }
                }
                if (list.isEmpty() && shown) runCatching { watch() }.onFailure { event("error", "watch: ${cause(it)}") }
            }
        } catch (t: Throwable) { println("MAP-LOST ${cause(t)}") }
        // CarLink er borte: ta skjermen med seg, så ingenting blir liggende. Starter aldri CarLink igjen (bilen kan være på vei av)
        runCatching { println("MAP-RELEASED ${release()}") }
        System.exit(0)
    }

    private fun handle(c: Bundle) {
        when (c.getString("cmd")) {
            "touch" -> {
                @Suppress("DEPRECATION") val e = c.getParcelable<android.os.Parcelable>("event") as InputEvent
                val f = forwarder ?: return
                if (forwardM.invoke(f, e) != true) event("error", "touch was refused")
            }
            "surface" -> surface(c)
            "nosurface" -> { shown = false; display?.surface = null; excludeTaps(0, 0) }
            "launch" -> { c.getString("component")?.let { component = it }; c.getString("link")?.let { open(it) } ?: launch() }
            "focus" -> carlinkFocused = true
            "nofocus" -> carlinkFocused = false
            "camera" -> beforeCamera(c.getLong("at"))
            "own" -> { own = true; frontTask()?.let { focus(it) } }
            "disown" -> { own = false; if (shown && mapsHere() && !focusedHere()) launch() }
            "look" -> if (shown) watch()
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
            val (cw, ch) = MapField.createdSize(w, h, c.getInt("screenW"), c.getInt("screenH"))
            made = "${cw}x$ch"
            display = dm.createVirtualDisplay("CarLink map", cw, ch, dpi, s, DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY)
            runCatching {
                val wm = Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowManagerService").invoke(null)!!
                wm.javaClass.getMethod("dontOverrideDisplayInfo", int).invoke(wm, displayId)
            }.onFailure { event("error", "dontOverrideDisplayInfo: ${cause(it)}") }
            if (cw != w || ch != h) toField(w, h, dpi)
            runCatching {
                val im = Class.forName("android.hardware.input.InputManager")
                forwarder = im.getMethod("createInputForwarder", int).invoke(im.getMethod("getInstance").invoke(null), displayId)
            }.onFailure { event("error", "touch cannot be forwarded: ${cause(it)}") }
        } else { d.resize(w, h, dpi); d.surface = s }
        shown = true; cameraAt = 0L
        window = c.getBinder("window")
        excludeTaps(c.getInt("screenW"), c.getInt("screenH"))
        if (d == null) event("display-created", "id $displayId created $made, field ${w}x$h dpi $dpi")
        else { event("resized", "${w}x$h"); if (component != null && !own && (!mapsHere() || !focusedHere())) launch() }
    }

    /** Målet skjermen ble opprettet med, til loggen. */
    private var made = ""
    /**
     * Fra målet skjermen ble opprettet med ([MapField.createdSize]) til feltets. dontOverrideDisplayInfo har alt laget skjermens lag (getDisplayContentOrCreate).
     * Android melder endringen videre i sine egne tråder, og Maps startes først etterpå: vent til vindustjenesten har feltets mål, men aldri lenge.
     */
    private fun toField(w: Int, h: Int, dpi: Int) = runCatching {
        val wm = Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowManagerService").invoke(null)!!
        val size = wm.javaClass.getMethod("getBaseDisplaySize", int, android.graphics.Point::class.java)
        fun now() = android.graphics.Point().also { size.invoke(wm, displayId, it) }
        val t0 = SystemClock.elapsedRealtime()
        while (now().x == 0 && SystemClock.elapsedRealtime() - t0 < RESIZE_MS) Thread.sleep(4)       // lagene er ikke laget ennå
        display?.resize(w, h, dpi)
        var p = now()
        while ((p.x != w || p.y != h) && SystemClock.elapsedRealtime() - t0 < RESIZE_MS) { Thread.sleep(4); p = now() }
        made += if (p.x == w && p.y == h) " (${SystemClock.elapsedRealtime() - t0} ms)" else " (still ${p.x}x${p.y} after $RESIZE_MS ms)"
    }.getOrElse { display?.resize(w, h, dpi); event("error", "waiting for the field's size: ${cause(it)}") }

    /** Trykk hvor som helst i CarLinks vindu flytter ikke fokus. Uten dette settes Maps på pause hver gang musikkortet eller feltet trykkes. 0 x 0 = av igjen. */
    private fun excludeTaps(w: Int, h: Int) {
        val token = window ?: return
        runCatching {
            val win = Class.forName("android.view.IWindow\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, token)
            val session = Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowSession").invoke(null)!!
            Class.forName("android.view.IWindowSession").getMethod("updateTapExcludeRegion", Class.forName("android.view.IWindow"), int, int, int, int, int)
                .invoke(session, win, 1, 0, 0, w, h)
        }.onFailure { if (w > 0) event("error", "tap region: ${cause(it)}") }     // borte sammen med vinduet: ingenting å ta av
        if (w == 0) window = null
    }

    private fun launch() {
        val c = component ?: return
        val out = exec("cmd", "activity", "start-activity", "--display", "$displayId", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER", "-n", c)
        event("maps-launched", out.lines().firstOrNull { it.startsWith("Error") }.orEmpty().take(200))
    }

    /** Et sted eller en rute fra telefonen, rett til Maps i feltet. Selve lenken skrives aldri til loggen, heller ikke i en feilmelding. */
    private fun open(link: String) {
        val out = exec("cmd", "activity", "start-activity", "--display", "$displayId", "-a", "android.intent.action.VIEW", "-d", link, "-p", (component ?: return).substringBefore('/'))
        event(if (out.lines().any { it.startsWith("Error") }) "link-refused" else "link-opened")
    }

    private fun exec(vararg cmd: String): String {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        p.outputStream.close()
        return p.inputStream.bufferedReader().readText().trim().also { p.waitFor() }
    }

    // ---- Hvilke apper ligger hvor
    private class Stack(val id: Int, val display: Int, val tasks: IntArray, val top: String)
    private fun stacks(): List<Stack> = (am.javaClass.getMethod("getAllStackInfos").invoke(am) as List<*>).filterNotNull().map { s ->
        val k = s.javaClass
        Stack(k.getField("stackId").getInt(s), k.getField("displayId").getInt(s), k.getField("taskIds").get(s) as IntArray, k.getField("topActivity").get(s)?.toString().orEmpty())
    }
    private fun mapsHere() = stacks().any { it.display == displayId && it.tasks.isNotEmpty() }
    private fun focusedHere(): Boolean {
        val s = am.javaClass.getMethod("getFocusedStackInfo").invoke(am) ?: return false
        return s.javaClass.getField("displayId").getInt(s) == displayId
    }
    /** Appen øverst på hovedskjermen. */
    private fun frontTask() = stacks().firstOrNull { it.display == 0 && it.tasks.isNotEmpty() }?.tasks?.last()
    private fun focus(task: Int) = am.javaClass.getMethod("setFocusedTask", int).invoke(am, task)

    /**
     * CarLink får fokuset før kameraet åpnes. Bare når CarLink selv ligger øverst på hovedskjermen og meldingen er fersk: kameraet skal aldri dekkes. Kom noe
     * likevel imens, hentes det fram igjen.
     */
    private fun beforeCamera(at: Long) {
        if (!shown || cameraAt != 0L || !focusedHere()) return
        fun main() = stacks().filter { it.display == 0 && it.tasks.isNotEmpty() }
        val before = main(); val top = before.firstOrNull() ?: return
        if (!top.top.contains("{no.carlink.launcher/")) return
        if (!CameraFocus.mayMove(SystemClock.elapsedRealtime() - at)) { event("before-camera", "too late, not moved"); return }
        cameraAt = SystemClock.elapsedRealtime()
        focus(top.tasks.last())
        val after = main()
        val over = CameraFocus.covered(before.map { it.id }, after.map { it.id })
        if (over != null) focus(after.first { it.id == over }.tasks.last())
        event("before-camera", "CarLink has the focus ${SystemClock.elapsedRealtime() - at} ms after the car's message" + if (over != null) " – something came in between and was put in front again" else "")
    }

    private fun watch() {
        val here = stacks().filter { it.display == displayId && it.tasks.isNotEmpty() }
        val now = if (here.isEmpty()) "nothing" else "Maps, ${if (focusedHere()) "in focus" else "not in focus"}"
        if (now != lastState) { lastState = now; event(if (here.isEmpty()) "field-empty" else "field-shows", now) }
        if (here.isNotEmpty()) hadMaps = true
        else if (hadMaps) { hadMaps = false; event("left"); return }      // Tilbake helt ut av Maps
        // Uten fokus står Maps på pause. Hentes bare tilbake når CarLink selv har fokus – aldri når noe annet (anrop, kamera) ligger foran.
        if (cameraAt != 0L) { if (SystemClock.elapsedRealtime() - cameraAt < CameraFocus.HOLD_MS) return; cameraAt = 0L }      // kameraet kom ikke
        if (here.isNotEmpty() && carlinkFocused && !own && !focusedHere()) launch()
    }

    /**
     * Tar Android bort skjermen selv, legger det Maps øverst på hovedskjermen (ActivityDisplay.remove) – også over ryggekameraet. Maps flyttes derfor først
     * dit, men bakerst: en rute går videre, og ingenting av det som vises, endrer seg.
     */
    private fun release(): String {
        val d = display ?: return "no display"
        val front = runCatching { frontTask() }.getOrNull()
        shown = false
        excludeTaps(0, 0)
        val behind = runCatching {
            val move = am.javaClass.getMethod("moveTasksToFullscreenStack", int, bool)
            stacks().filter { it.display == displayId && it.tasks.isNotEmpty() }.forEach { move.invoke(am, it.id, false) }
            !mapsHere()
        }.getOrElse { println("MAP-FAIL behind ${cause(it)}"); false }
        d.release(); display = null; forwarder = null
        // Lot det seg ikke flytte bak: hent fram igjen det som lå øverst
        val now = runCatching { frontTask() }.getOrNull()
        if (front != null && now != front) runCatching { focus(front) }
        return if (behind && now == front) "Maps put behind" else "Maps came in front, the app before was asked back"
    }
}

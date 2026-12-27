package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import no.carlink.label as plainLabel

/**
 * Appveksler: åpne apper i et oversiktlig rutenett, i samme glass-stil som app-oversikten.
 * Trykk = bytt til appen. Det lille krysset = lukk appen. «Close all» nederst.
 * Lista over åpne apper hentes fra Android med root (vanlige apper får ikke se den).
 */
@SuppressLint("ViewConstructor")
class RecentsPanel(ctx: Context, blurTarget: View) : GlassOverlay(ctx, blurTarget, floor = if (CarLook.showroomApps(ctx)) Showroom.roomFloor() else null) {

    /** Showroom, og Classic med den nye menyen: appene svever over gulvet uten kort bak, og vokser under musa. Ellers likt. */
    private val sr = CarLook.showroomApps(ctx)
    private fun Context.label(text: CharSequence, sp: Float, color: Int, bold: Boolean = false): android.widget.TextView =
        if (sr) ShowroomWindow.label(this, text, sp, color, bold) else plainLabel(text, sp, color, bold)

    private data class Task(val pkg: String, val ids: List<Int>, val label: String, val icon: android.graphics.drawable.Drawable?)

    private val panel = LinearLayout(ctx)
    private val monitor = ResourceMonitor(ctx)
    private val outer = LinearLayout(ctx)
    override val body: View get() = outer
    private var appMem: Map<String, Int> = emptyMap()
    private val memLabels = HashMap<String, android.widget.TextView>()
    private val title = ctx.label("Open apps", 18f, 0xFFFFFFFF.toInt(), true).apply { gravity = Gravity.CENTER }
    private val empty = ctx.label("No other apps are open", 15f, 0xCCFFFFFF.toInt()).apply { gravity = Gravity.CENTER }
    private val scroll = android.widget.ScrollView(ctx)
    private val rowsBox = LinearLayout(ctx)
    private val closeAll = (if (sr) ShowroomWindow.button(ctx, "Close all", 14f, Plate.grey(15f)) else ctx.label("Close all", 14f, 0xFFFFFFFF.toInt(), true)).apply {
        gravity = Gravity.CENTER; setPadding(22.dp, 10.dp, 22.dp, 10.dp)
    }
    private var tasks: List<Task> = emptyList()
    private var scope: CoroutineScope? = null
    private val colW = 150.dp
    private val rowH = 150.dp

    init {
        panel.orientation = LinearLayout.VERTICAL
        panel.gravity = Gravity.CENTER_HORIZONTAL
        panel.addView(title, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        rowsBox.orientation = LinearLayout.VERTICAL
        scroll.apply {
            isVerticalScrollBarEnabled = false
            isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(40.dp)
            overScrollMode = OVER_SCROLL_NEVER
            addView(rowsBox, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        panel.addView(empty, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 24.dp })
        panel.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0).apply { topMargin = 14.dp })
        panel.addView(closeAll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 10.dp })
        closeAll.setOnClickListener { closeAllApps() }
        panel.isClickable = true; rowsBox.isClickable = true
        // Åpne apper til venstre, systemressurser i et eget vindu til høyre
        outer.orientation = LinearLayout.HORIZONTAL
        outer.gravity = Gravity.CENTER_VERTICAL
        outer.addView(panel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        outer.addView(monitor, LinearLayout.LayoutParams(300.dp, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 28.dp })
        monitor.isClickable = true
        monitor.onAppMemory = { m -> appMem = m; memLabels.forEach { (pkg, tv) -> tv.text = memText(pkg) } }
        if (sr) ShowroomWindow.open(outer, this)          // skyggen rundt kortet; appene klippes fortsatt av listen
        addView(outer, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
    }

    override fun onStart(scope: CoroutineScope) {
        super.onStart(scope)
        this.scope = scope
    }

    override fun onOpening() { refresh(); monitor.start() }
    override fun onClosing() { monitor.stop() }

    private fun memText(pkg: String) = appMem[pkg]?.let { "$it MB" } ?: ""

    override fun onTheme(t: Ambient.Theme) {
        if (sr) { if (monitor.background == null) monitor.background = HomeCard(22.dp.toFloat()); return }
        closeAll.background = rounded(Ambient.alpha(Ambient.deep(t.dark), 0x90), 20, 0x33FFFFFF)
        monitor.background = rounded(Ambient.alpha(Ambient.deep(t.dark), 0x70), 22, 0x26FFFFFF)
    }

    /** Apper lukket her (og når), så de ikke dukker opp igjen før de er åpnet på nytt. */
    private val closed = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private fun refresh() {
        layoutGrid()
        scope?.launch {
            val list = withContext(Dispatchers.IO) { load() }
            tasks = list
            layoutGrid()
        }
    }

    /** Åpne apper fra Android (nyeste først), uten CarLink selv og systemets egne vinduer. */
    private fun load(): List<Task> {
        val out = Root.run("dumpsys activity recents", 6) ?: return emptyList()
        val pm = context.packageManager
        val skip = setOf(context.packageName, "com.android.systemui", "android", JoyMouseService.CAR_SYSTEM)
        val seen = LinkedHashSet<String>()
        val ids = HashMap<String, MutableList<Int>>()
        // Hver oppgave: appen og når den sist var i bruk. Apper du har lukket her vises ikke igjen
        // før du har åpnet dem på nytt (Android beholder oppgaven i listen selv om appen er stoppet).
        out.split(Regex("""\n\s*\* Recent #""")).forEach { block ->
            val pkg = Regex("""realActivity=\{?([a-zA-Z0-9_.]+)/""").find(block)?.groupValues?.get(1) ?: return@forEach
            val active = Regex("""lastActiveTime=(\d+)""").find(block)?.groupValues?.get(1)?.toLongOrNull()
            val closedAt = closed[pkg]
            if (closedAt != null) {
                if (active != null && active > closedAt) closed.remove(pkg) else return@forEach
            }
            seen.add(pkg)
            // Oppgavenummeret («TaskRecord{8c9f5b1 #43 …») – trengs for å lukke appen slik Android selv gjør
            Regex("""TaskRecord\{\S+ #(\d+)""").find(block)?.groupValues?.get(1)?.toIntOrNull()?.let { ids.getOrPut(pkg) { ArrayList() } += it }
        }
        val homes = runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).map { it.activityInfo.packageName }.toSet()
        }.getOrDefault(emptySet())
        return seen.filter { it !in skip && it !in homes && pm.getLaunchIntentForPackage(it) != null }.mapNotNull { p ->
            runCatching {
                val ai = pm.getApplicationInfo(p, 0)
                Task(p, ids[p].orEmpty(), pm.getApplicationLabel(ai).toString(), pm.getApplicationIcon(ai))
            }.getOrNull()
        }
    }

    private fun layoutGrid() {
        if (width == 0) return
        empty.visibility = if (tasks.isEmpty()) VISIBLE else GONE
        closeAll.visibility = if (tasks.size > 1) VISIBLE else GONE
        val maxW = min((width * 0.8f).toInt() - 330.dp, 1300.dp)
        val cols = max(1, min(max(tasks.size, 1), maxW / colW))
        val rows = ceil(tasks.size / cols.toFloat()).toInt()
        (panel.layoutParams as LinearLayout.LayoutParams).width = max(cols * colW, 360.dp)
        (scroll.layoutParams as LinearLayout.LayoutParams).height = min(rows * rowH, (height * 0.62f).toInt())
        rowsBox.removeAllViews(); memLabels.clear()
        tasks.chunked(cols).forEach { chunk ->
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            chunk.forEach { t -> row.addView(tile(t), LinearLayout.LayoutParams(colW, rowH)) }
            rowsBox.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        onTheme(Ambient.theme.value)
        panel.requestLayout()
    }

    private fun tile(t: Task): View = FrameLayout(context).apply {
        if (sr) ShowroomWindow.open(this)
        val card = (if (sr) GrowRow(context, 0.1f) else LinearLayout(context)).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = if (sr) FloorLight() else rounded(Ambient.alpha(Ambient.deep(Ambient.theme.value.dark), 0x70), 22, 0x26FFFFFF)
            addView(ImageView(context).apply { setImageDrawable(t.icon) }, LinearLayout.LayoutParams(64.dp, 64.dp))
            addView(context.label(t.label, 13f, 0xFFFFFFFF.toInt()).apply {
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER
                maxWidth = colW - 30.dp; setPadding(0, 10.dp, 0, 0)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            // Minnebruk for appen (fylles inn mens app-veksleren er åpen)
            addView(context.label(memText(t.pkg), 12f, 0xB3FFFFFF.toInt()).apply {
                gravity = Gravity.CENTER; memLabels[t.pkg] = this
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            isClickable = true
            setOnClickListener { switchTo(t) }
        }
        addView(card, LayoutParams(colW - 18.dp, rowH - 18.dp, Gravity.CENTER))
        // Lukk-kryss oppe til høyre
        addView((if (sr) ShowroomWindow.button(context, "✕", 13f, Plate.grey(16f), 0.12f) else context.label("✕", 15f, 0xFFFFFFFF.toInt(), true)).apply {
            gravity = Gravity.CENTER
            if (!sr) background = rounded(0xCC1A1D22.toInt(), 16, 0x44FFFFFF)
            setOnClickListener { closeApp(t) }
        }, LayoutParams(32.dp, 32.dp, Gravity.TOP or Gravity.END).apply { topMargin = 2.dp; rightMargin = 2.dp })
    }

    private fun switchTo(t: Task) {
        val i = context.packageManager.getLaunchIntentForPackage(t.pkg) ?: return
        if (Launch.mapPageFor(context, t.pkg, "app switcher")) { close(immediate = true); return }
        // Åpner appens eksisterende vindu der du var (ikke en ny start)
        runCatching { context.startActivity(Launch.byUser(i).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)) }
        close(immediate = true)
    }

    private fun closeApp(t: Task) {
        closed[t.pkg] = android.os.SystemClock.elapsedRealtime()
        tasks = tasks.filter { it.pkg != t.pkg }
        layoutGrid()
        remove(listOf(t))
    }

    private fun closeAllApps() {
        val all = tasks
        val t = android.os.SystemClock.elapsedRealtime(); all.forEach { closed[it.pkg] = t }
        tasks = emptyList(); layoutGrid()
        remove(all)
    }

    /** Lukk appene slik Androids egen app-veksler gjør: fjern vinduene deres. Går ikke det, stoppes appen med makt (som før). */
    private fun remove(list: List<Task>) {
        val apk = context.applicationInfo.sourceDir
        // Google Maps navigerer videre i bakgrunnen når bare vinduet lukkes: for eieren er ruten slutt, så da stoppes den helt
        val navigating = Hub.localNav.value != null
        Thread {
            val ids = list.flatMap { it.ids }
            val out = if (ids.isEmpty()) "" else
                Root.run("CLASSPATH=$apk app_process /system/bin no.carlink.TaskCloser ${ids.joinToString(" ")}").orEmpty()
            val done = Regex("""(?m)^REMOVED (\d+)""").findAll(out).map { it.groupValues[1].toInt() }.toSet()
            val left = list.filter { t -> t.ids.isEmpty() || t.ids.none { it in done } || NavRule.stopWhenClosed(t.pkg, MediaListener.MAPS_PKG, navigating) }
            if (left.isNotEmpty()) Root.run(left.joinToString("\n") { "am force-stop ${it.pkg}" })
            (list - left.toSet()).forEach { closed.remove(it.pkg) }     // borte fra Androids liste: ikke noe å skjule lenger
            AppLog.i("app", "app switcher closed: " + list.joinToString(", ") { it.label + if (it in left) " (force-stopped)" else "" })
        }.start()
    }
}

package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import no.carlink.launcher.R
import kotlin.math.min

/**
 * Innstillinger i samme stil som app-oversikten: uskarp, røykfarget bakgrunn, farger fra coveret,
 * gjennomsiktige flater. Grupper til venstre, valg (brytere og valgknapper) til høyre.
 * Store trykkflater, så det er lett å bruke med joystick på avstand.
 *
 * Utseendet Showroom, og Classic med «Menu style» på New (Settings → Screen → Look), viser de samme sidene i [ShowroomMenu]: funksjonene under (music, map, …) beskriver sidene
 * for begge, og [into] er siden som da fylles ut i stedet for at det lages rader her.
 */
@SuppressLint("ViewConstructor")
class SettingsPanel(ctx: Context, blurTarget: View, private val host: Host) :
    GlassOverlay(ctx, blurTarget, floor = if (CarLook.showroom(ctx)) Showroom.menuFloor() else if (CarLook.newMenu(ctx)) android.graphics.drawable.ColorDrawable(0xFF000000.toInt()) else null) {

    /** Det menyen trenger fra hjemmeskjermen. */
    interface Host {
        fun restartLink()
        fun systemBarsChanged()
        fun systemReport()
        fun sendLog()
        fun closeSettings()
        fun systemAnimationsChanged(level: Int)
        fun joyMouseChanged(on: Boolean)
        fun makeDefaultHome()
        fun openJoystickTraining()
        fun mockGpsChanged(on: Boolean)
        fun uiScaleChanged()
        fun lookChanged()
        fun demoChanged(on: Boolean)
        fun pointerChanged()
        fun openNotificationAccess()
        fun openAndroidSettings()
        fun openBluetoothSettings()
        fun makeDiscoverable()
        fun openAppPermissions()
        fun openDeveloperOptions()
        fun isDefaultHome(): Boolean
        fun checkUpdates()
        fun installUpdate()
    }

    private val NOT_USED = "Not used while Smart magnet is on. Your choice is kept for when you turn it off"

    private enum class Group(val label: String, val icon: Int) {
        MUSIC("Music", R.drawable.ic_music), MAP("Navigation", R.drawable.ic_map),
        JOYSTICK("Joystick", R.drawable.ic_joystick), SCREEN("Screen", R.drawable.ic_screen),
        LINK("Connection", R.drawable.ic_wifi), ACCESS("Permissions", R.drawable.ic_lock), UPDATES("Updates", R.drawable.ic_update), ANDROID("Android settings", R.drawable.ic_settings),
    }

    private val box = LinearLayout(ctx)
    override val body: View get() = room ?: box
    private val title = ctx.label("Settings", 24f, C.TEXT, true)
    private val status = ctx.label("", 13f, 0xB3FFFFFF.toInt()).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
    private val groups = LinearLayout(ctx)
    private val page = LinearLayout(ctx)
    private val pageCard = FrameLayout(ctx)
    private var current = Group.MUSIC
    /** Undermeny som er åpen i gjeldende gruppe (null = gruppens hovedside). */
    private var sub: String? = null
    private var theme = Ambient.theme.value
    private var into: ShowPage? = null
    /** Der menyen skal åpnes i Showroom neste gang (en bestemt side); ellers begynner den alltid med kategoriene. */
    private var openAt: List<Int>? = null
    private val room = if (CarLook.showroom(ctx)) ShowroomMenu(ctx, Pages()) else if (CarLook.newMenu(ctx)) ShowroomMenu(ctx, Pages(), side = true) else null

    init {
        if (room != null) addView(room, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)) else buildFrame(ctx)
    }

    private fun buildFrame(ctx: Context) {
        box.orientation = LinearLayout.VERTICAL
        box.isClickable = true   // trykk i menyen skal ikke lukke den

        // Overskrift over alt annet, med status til høyre
        val head = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
        head.addView(title)
        head.addView(status, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = 18.dp; bottomMargin = 3.dp })
        box.addView(head, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14.dp })

        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        // Gruppene deler høyden likt, så alle (også den nederste) alltid får plass uten å kuttes
        groups.orientation = LinearLayout.VERTICAL
        row.addView(groups, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.3f))
        page.orientation = LinearLayout.VERTICAL
        page.setPadding(20.dp, 14.dp, 20.dp, 14.dp)
        pageCard.addView(ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER
            isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(32.dp)
            addView(page)
        })
        row.addView(pageCard, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { leftMargin = 14.dp })
        box.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        addView(box, LayoutParams(0, 0, Gravity.CENTER))
    }

    override fun onStart(scope: CoroutineScope) {
        super.onStart(scope)
        scope.launch { Hub.status.collect { if (room != null) room.status = it else status.text = it } }
        if (room != null) scope.launch { CarViews.changed.drop(1).collect { room.carChanged() } }
        // The updates page follows the updater live (checking, downloading, installed …)
        scope.launch { kotlinx.coroutines.flow.combine(Updater.status, Updater.available) { a, b -> a to b }
            .collect { if (isOpen && current == Group.UPDATES) build() } }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (room != null) return
        (box.layoutParams as LayoutParams).apply { width = min((w * 0.8f).toInt(), 1400.dp); height = (h * 0.86f).toInt() }
        box.requestLayout()
    }

    override fun onOpening() { if (room != null) { room.show(openAt ?: emptyList()); openAt = null } else build() }
    override fun onClosed() { room?.release() }

    /** Åpne direkte på en gruppe (brukes av simuleringen). */
    fun showPage(name: String, subPage: String? = null) {
        // «Phone» er en undermeny i «Connection»
        val phone = name == "PHONE"
        if (room != null) {
            val g = Group.entries.firstOrNull { it.name == if (phone) "LINK" else name } ?: return
            val s = if (phone) "Phone" else subPage
            val i = s?.let { page(g, null).subs.indexOfFirst { p -> p.name == it } } ?: -1
            openAt = listOf(g.ordinal) + if (i >= 0) listOf(i) else emptyList()
            if (isOpen) onOpening()
            return
        }
        runCatching { Group.valueOf(if (phone) "LINK" else name) }.getOrNull()?.let { current = it; sub = if (phone) "Phone" else subPage; if (isOpen) build() }
    }

    /** Tilbake (eier, 20. desember 2026): fra en undermeny ett nivå opp, som «‹» øverst. Gir false når det ikke er noe å gå tilbake til. */
    fun back(): Boolean {
        if (room?.closeQuestion() == true) { AppLog.i("ui", "back → the question closed"); return true }
        if (room != null) {
            val choice = room.choosing
            return room.back().also { if (it) AppLog.i("ui", if (choice) (if (room.choosing) "back → the choices for the button" else "back → the choice closed") else "back → settings ${if (room.depth == 0) "categories" else current.label}") }
        }
        val s = sub ?: return false
        sub = null; build()
        AppLog.i("ui", "back → settings ${current.label} (from $s)")
        return true
    }

    override fun onTheme(t: Ambient.Theme) {
        theme = t
        if (isOpen && room == null) build()
    }

    // ---------------------------------------------------------------- oppbygging

    private fun build() {
        if (room != null) { room.rebuild(); return }
        val t = theme
        pageCard.background = rounded(0x14FFFFFF, 18, 0x29FFFFFF)
        groups.removeAllViews()
        Group.entries.forEachIndexed { i, g -> groups.addView(groupPill(g, g == current, t),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { if (i > 0) topMargin = 6.dp }) }
        page.removeAllViews()
        val s = sub
        if (s == null) page.addView(context.label(current.label, 18f, C.TEXT, true).apply { setPadding(0, 0, 0, 6.dp) })
        else page.addView(LinearLayout(context).apply {
            // «‹ Skjerm · Lysstyrke» – trykk for å gå tilbake
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 6.dp)
            addView(context.label("‹", 26f, C.TEXT, true).apply { setPadding(0, 0, 12.dp, 4.dp) })
            addView(context.label(current.label + "  ·  ", 18f, 0xA6FFFFFF.toInt()))
            addView(context.label(s, 18f, C.TEXT, true))
            setOnClickListener { sub = null; build() }
        })
        fillPage()
    }

    /** Innholdet på siden [current]/[sub], likt i begge utseendene, i rekkefølgen fra [MenuOrder]. */
    private fun fillPage() {
        val from = page.childCount
        fillRows()
        val name = sub ?: current.label; val out = into
        if (out != null) {
            val all = out.cards.toList()
            MenuOrder.rows(name, all.map { it.title })?.let { rows -> out.cards.clear(); for (r in rows) r.forEachIndexed { i, c -> all[c].first = i == 0; out.cards += all[c] } }
        } else {
            val all = (from until page.childCount).map { page.getChildAt(it) }
            MenuOrder.rows(name, all.map { it.tag as? String ?: "" })?.let { rows -> page.removeViews(from, all.size); rows.flatten().forEach { page.addView(all[it]) } }
        }
    }

    private fun fillRows() {
        when (current) {
            Group.MUSIC -> music()
            Group.MAP -> map()
            Group.JOYSTICK -> joystick()
            Group.SCREEN -> screen()
            Group.LINK -> link()
            Group.ACCESS -> access()
            Group.UPDATES -> updates()
            Group.ANDROID -> Unit
        }
    }

    /** Siden for [group], eller undermenyen [name] i den, for Showroom. */
    private fun page(group: Group, name: String?): ShowPage {
        val g = current; val s = sub
        val out = ShowPage()
        into = out
        try { current = group; sub = name; fillPage() } finally { into = null; current = g; sub = s }
        return out
    }

    private inner class Pages : ShowroomMenu.Book {
        override val groups = Group.entries.map { ShowPage.Sub(it.label, null, it.icon) }
        override fun page(group: Int, sub: String?) = this@SettingsPanel.page(Group.entries[group], sub)
        override fun outside(group: Int) = (Group.entries[group] == Group.ANDROID).also { if (it) host.openAndroidSettings() }
        override fun moved(group: Int?, sub: String?) { current = group?.let { Group.entries[it] } ?: Group.MUSIC; this@SettingsPanel.sub = sub }
        override fun close() = this@SettingsPanel.close()
    }

    /** Ikonet til en undermeny i Showroom. */
    private fun subIcon(name: String) = when (name) {
        "Speed limit" -> R.drawable.ic_sub_sign; "Pointer" -> R.drawable.ic_sub_pointer; "Learning" -> R.drawable.ic_sub_learn
        "Car buttons" -> R.drawable.ic_sub_wheel; "Tools" -> R.drawable.ic_sub_tool; "Brightness" -> R.drawable.ic_sub_sun
        "Car screen" -> R.drawable.ic_sub_car; "Display" -> R.drawable.ic_sub_text; "Look" -> R.drawable.ic_mark_cover
        "Phone" -> R.drawable.ic_phone; else -> R.drawable.ic_settings
    }

    private fun music() {
        toggle("Automatic play and pause", "Music resumes where it left off when the phone connects",
            AutoPlay.enabled(context)) { context.prefs().edit().putBoolean("autoPlay", it).apply() }
        toggle("Resume music at start-up", "The app that was playing when you switched the car off (YouTube Music, NRK Radio, Tidal …) continues",
            LocalResume.enabled(context)) { context.prefs().edit().putBoolean("resumeLocal", it).apply(); post { refresh() } }
        if (LocalResume.enabled(context)) {
            val lists = Playlists.list(context); val none = "Do nothing"
            choice(PickWay.LINES, "If the queue is empty", "Only YouTube Music, when the car is switched on. Your lists are under Favorites in the music window",
                listOf(none) + lists.map { l -> l.name.ifBlank { "Playlist without a name" }.let { if (it.length > 26) it.take(25).trim() + "…" else it } }, lists.indexOfFirst { it.id == Playlists.whenEmpty(context) } + 1, long = lists.size > 3) {
                Playlists.setWhenEmpty(context, lists.getOrNull(it - 1)?.id)
            }
            toggle("Learn each music app", LocalResume.learnedSummary(context), LocalResume.learnOn(context)) {
                context.prefs().edit().putBoolean("resumeLearn", it).apply()
            }
            action("Reset music app learning", null) { LocalResume.resetLearning(context); refresh() }
        }
        val buf = intArrayOf(300, 600, 1000, 1500, 2500)
        choice(PickWay.SLIDER, "Wi-Fi audio buffer", "A larger buffer gives fewer glitches but slightly slower response",
            listOf("0.3 s", "0.6 s", "1 s", "1.5 s", "2.5 s"), buf.indexOf(context.prefs().getInt("audioBufferMs", 600)).coerceAtLeast(0)) {
            context.prefs().edit().putInt("audioBufferMs", buf[it]).apply()
        }
        choice(PickWay.LINES, "Music wave style", null, listOf("Wave", "Capsules", "Song line"),
            VisualizerView.saved(context).ordinal) {
            context.prefs().edit().putString("vizStyle", VisualizerView.Style.entries[it].name).apply()
            VisualizerView.styleChanged(context)
        }
    }

    private fun map() {
        val p = context.prefs()
        when (sub) {
            null -> {
                toggle("Phone GPS in all apps", "Google Maps on the screen also uses the phone's location",
                    p.getBoolean("mockGps", false)) { p.edit().putBoolean("mockGps", it).apply(); host.mockGpsChanged(it) }
                submenu("Speed limit", if (RoadWatch.speedSignOn(context)) "Sign on the home screen · " + RoadData.summary(context) else "Off")
            }
            "Speed limit" -> {
                val on = RoadWatch.speedSignOn(context)
                toggle("Speed limit sign", "From the Norwegian road database and the phone's GPS. The sign turns grey when CarLink isn't sure which road you are on",
                    on) { p.edit().putBoolean("speedSign", it).apply(); post { refresh() } }
                if (on) {
                    choice(PickWay.LINES, "Sign position", "Top left: in the corner; the apps button moves next to the settings button. Above the favourites: at the top, between the phone status and the shortcut buttons. " +
                        "Instead of the weather: top right corner, the weather moves one step to the left",
                        listOf("Top right", "Above the favourites", "Instead of the weather", "Top left"), SpeedSignView.position(context).coerceIn(0, 3)) {
                        p.edit().putInt("speedSignPos", it).apply()
                    }
                    choice(PickWay.SLIDER, "Sign size", null, SpeedSignView.sizes.map { "${(it * 100).toInt()} %" }, SpeedSignView.sizeIndex(context)) {
                        p.edit().putInt("speedSignSize", it).apply()
                    }
                    toggle("Speeding warning", "Your speed under the sign turns red above the limit", SpeedSignView.warnOn(context)) {
                        p.edit().putBoolean("speedWarn", it).apply(); post { refresh() }
                    }
                    if (SpeedSignView.warnOn(context)) choice(PickWay.SLIDER, "Warning starts at", null, SpeedSignView.margins.map { if (it == 0) "The limit" else "+$it km/h" },
                        SpeedSignView.margins.indexOf(SpeedSignView.margin(context)).coerceAtLeast(0)) {
                        p.edit().putInt("speedWarnMargin", SpeedSignView.margins[it]).apply()
                    }
                }
                action("Saved road data", RoadData.summary(context) + " · downloaded as you drive and checked for changes. Tap to delete it") {
                    askDelete("Delete the road data?", "It is downloaded again as you drive") { RoadData.clear(context); refresh() }
                }
            }
        }
    }

    private fun joystick() {
        val mouse = context.prefs().getBoolean("joyMouse", false)
        when (sub) {
            null -> {
                toggle("Joystick as mouse", "A dot follows the Remote Touch in all apps – press to tap, hold and move to scroll", mouse) {
                    host.joyMouseChanged(it)
                }
                if (mouse) submenu("Pointer", "Size, speed, snap and sound")
                if (mouse) submenu("Learning", "Learn from my use, reset, mouse log")
                submenu("Car buttons", "Home and Menu button, scrolling, Lexus screen")
                submenu("Tools", "Train the joystick, system report")
            }
            "Pointer" -> {
                val magnet = MagnetPointer.inUse(context.prefs().getInt(MagnetPointer.WAY, 0),
                    context.prefs().getInt(MagnetPointer.STRENGTH, MagnetPointer.STRENGTH_DEFAULT))
                // Skjult til en bedre utgave er godkjent (MagnetPointer.trial): bare simuleringen ser det
                if (MagnetPointer.trial) choice(PickWay.LINES, "Smart magnet", "The dot works out which button you are heading for and slides onto it. " +
                    "Glide: a small push goes to the next button that way. Nearest: the button closest to the dot pulls it in",
                    listOf("Off", "Glide", "Nearest"), when (magnet.way) { null -> 0; SmartMagnet.Way.NEXT -> 1; SmartMagnet.Way.NEAREST -> 2 }) {
                    context.prefs().edit().putInt(MagnetPointer.WAY, it).apply()
                }
                if (MagnetPointer.trial) strength(magnet)
                toggle("Faster pointer", if (magnet.on) NOT_USED else "The dot keeps up with the joystick when you move fast, and scrolling starts sooner. Aiming slowly is as steady as before",
                    context.prefs().getBoolean(JoyMouseService.FAST, false)) {
                    context.prefs().edit().putBoolean(JoyMouseService.FAST, it).apply()
                    AppLog.i("joystick", "fast response ${if (it) "on" else "off"}")
                }
                if (magnet.on) notUsed()
                choice(PickWay.SLIDER, "Snap to buttons", if (magnet.on) NOT_USED else "Picks the nearest thing you can tap – a press hits it even if the dot is a little outside",
                    listOf("Off", "Light", "Strong"), context.prefs().getInt("joySnap", 1)) {
                    context.prefs().edit().putInt("joySnap", it).apply()
                }
                if (magnet.on) notUsed()
                toggle("Sideways notch correction", "The joystick clicks into fixed steps from side to side. This makes it easier to hit what lies between them",
                    context.prefs().getBoolean("joyClicks", true)) { context.prefs().edit().putBoolean("joyClicks", it).apply() }
                choice(PickWay.SWAP, "Up/down direction", "Flip if the dot moves the wrong way vertically",
                    listOf("Normal", "Inverted"), if (context.prefs().getBoolean("joyInvertY", false)) 1 else 0) {
                    context.prefs().edit().putBoolean("joyInvertY", it == 1).apply()
                }
                choice(PickWay.LINES, "Pointer size", "Highly visible dot in the cover color",
                    DotSize.entries.map { it.label }, PointerRoot.size(context).ordinal) {
                    PointerRoot.setSize(context, DotSize.entries[it]); host.pointerChanged()
                }
                choice(PickWay.LINES, "Button sound", "A soft sound when the dot moves onto something you can tap",
                    HoverSound.Sound.entries.map { it.label }, HoverSound.sound(context).ordinal) { HoverSound.set(context, s = HoverSound.Sound.entries[it]) }
                if (HoverSound.sound(context) != HoverSound.Sound.OFF) {
                    choice(PickWay.SWAP, "Button sound tone", null, HoverSound.Tone.entries.map { it.label }, HoverSound.tone(context).ordinal) { HoverSound.set(context, t = HoverSound.Tone.entries[it]) }
                    choice(PickWay.SLIDER, "Button sound volume", null, HoverSound.Level.entries.map { it.label }, HoverSound.level(context).ordinal) { HoverSound.set(context, l = HoverSound.Level.entries[it]) }
                }
            }
            "Learning" -> {
                val learn = JoyMouseService.instance?.learn
                toggle("Learn from my use", learn?.summary() ?: "Learns your joystick's range, how steady it is and where you miss",
                    context.prefs().getBoolean("joyLearn", true)) { context.prefs().edit().putBoolean("joyLearn", it).apply() }
                action("Reset mouse learning", null) {
                    JoyMouseService.instance?.learn?.reset()
                    android.widget.Toast.makeText(context, "Learning reset", android.widget.Toast.LENGTH_SHORT).show()
                }
                action("Record mouse log (60 s)", "Use the joystick normally for a minute – the log is sent to the phone for Claude") {
                    val svc = JoyMouseService.instance
                    if (svc == null) android.widget.Toast.makeText(context, "Joystick as mouse isn't running", android.widget.Toast.LENGTH_LONG).show()
                    else { svc.startLog(60); android.widget.Toast.makeText(context, "Recording for 60 seconds …", android.widget.Toast.LENGTH_LONG).show(); host.closeSettings() }
                }
            }
            "Car buttons" -> {
                toggle("Lexus screen only on request", "The scroll button scrolls instead of opening the Lexus screen. " +
                    "Open it with a button set to «Lexus screen» above (Home twice as standard) – the reversing camera works as before",
                    JoyMouseService.homeOnly(context)) {
                    context.prefs().edit().putBoolean("carHomeOnly", it).apply()
                    if (it) host.joyMouseChanged(context.prefs().getBoolean("joyMouse", false))
                }
                toggle("Hold to keep scrolling", "One press on the scroll button scrolls one step as before. Hold it and the list keeps scrolling, faster the longer you hold, until you let go",
                    context.prefs().getBoolean(JoyMouseService.SCROLL_HOLD, true)) {
                    context.prefs().edit().putBoolean(JoyMouseService.SCROLL_HOLD, it).apply()
                }
                // Eier, 20. desember 2026: Hjem lukker alt, Meny er Tilbake utenfor hjemmeskjermen (begge kan slås av her)
                toggle("Home closes all windows", "Settings, all apps, the app switcher, the phone menu, pop-ups and menus close when you press Home. " +
                    "A call and the door warning stay", JoyMouseService.homeClosesAll(context)) {
                    context.prefs().edit().putBoolean("homeClosesAll", it).apply()
                }
                toggle("Menu button goes back", "In apps and in CarLink's own windows one press on Menu goes back, at once. " +
                    "On the home screen and in the Lexus screen Menu works as set below. Holding Menu works everywhere",
                    JoyMouseService.menuBack(context)) {
                    context.prefs().edit().putBoolean("menuBack", it).apply()
                }
                toggle("Pause music on mute", "The car's own play/pause button only turns the sound off. With this the music pauses too, and plays on when the sound is back",
                    context.prefs().getBoolean("mutePauses", true)) { context.prefs().edit().putBoolean("mutePauses", it).apply() }
                // Hver knapp og hvert trykk kan velges fritt (en funksjon eller en app)
                MenuButton.Press.entries.forEach { p ->
                    val v = MenuButton.get(context, p)
                    if (!pickInMenu(p, v)) action(p.title, MenuButton.label(context, v) + if (v != p.default) "  ·  standard: ${MenuButton.label(context, p.default)}" else "") { pickMenuAction(p) }
                }
                if (!mouse) choice(PickWay.SWAP, "Steps per joystick push", "The car sends several signals per push – «One per push» moves one item at a time",
                    listOf("One per push", "Every signal"), if (context.prefs().getBoolean("joyCollapse", true)) 0 else 1) {
                    context.prefs().edit().putBoolean("joyCollapse", it == 0).apply()
                }
            }
            "Tools" -> {
                action("Train the joystick", "Records the movements so control can be tuned to your car") { host.openJoystickTraining() }
                action("Joystick system report", "Finds what in the car turns the joystick into jumps – sent to the phone") { host.systemReport() }
            }
        }
    }

    private fun screen() {
        when (sub) {
            null -> {
                submenu("Brightness", if (Brightness.enabled(context)) Brightness.status(context) else "Automatic brightness is off")
                submenu("Car screen", "Start-up screen, door warning, climate pop-up and side panel")
                submenu("Display", "Text size, keyboard, animations and system bars")
                submenu("Look", "Theme, album cover, icons, battery and weather")
                toggle("Completely dark when off", "Turns the backlight off, not just a black picture. Touch, joystick or any button wakes it; so does reversing",
                    PanelOff.wanted(context)) { context.prefs().edit().putBoolean("panelOff", it).apply() }
            }
            "Look" -> {
                val p = context.prefs()
                choice(PickWay.LINES, "Theme", "Showroom has a dark floor and its own menu. Classic can use that menu too",
                    CarLook.themes, CarLook.theme(context)) { CarLook.choose(context, it); host.lookChanged() }
                val sign = CarLook.showroom(context)
                // Noen av valgene gjelder bare Showroom, og vises bare der. Batteri og vær flyttet hit fra Display (eier, 25. desember 2026)
                into?.takeIf { sign }?.let { page ->
                    page.cards += ShowPage.Card("Album cover dimming", "Makes the music cover darker. 0 % is the same as in Classic",
                        ShowPage.Slide(CarLook.COVER_DIM_MAX, CarLook.COVER_DIM_STEP, CarLook.coverDim(context)) { v -> p.edit().putInt(CarLook.COVER_DIM, v).apply() })
                }
                // Ikonene velges for seg i begge temaer (eier, 26. desember 2026)
                val floating = CarLook.floatingIcons(context)
                choice(PickWay.LINES, "Top icons", "At the top of the home screen. Round is a dark button. Floating has colours, and grows under the mouse",
                    CarLook.iconTypes, if (floating) 1 else 0) { p.edit().putInt(CarLook.ICON_TYPE, it).apply(); host.lookChanged() }
                val size = IconSize.key(floating)
                choice(PickWay.SLIDER, "Top icon size", "The icons at the top of the home screen",
                    IconSize.entries.map { it.label }, IconSize.read(p.getInt(size, 0)).ordinal) { p.edit().putInt(size, it).apply() }
                choice(PickWay.SLIDER, "Battery and weather size", "At the top right of the home screen",
                    listOf("Normal", "Large", "Extra large"), HomeView.statusSize(context)) {
                    context.prefs().edit().putInt("topStatusSize", it).apply()
                }
                if (floating) choice(PickWay.SWAP, "Top icon colours", "The icons at the top of the home screen. The app logos keep their colours",
                    CarLook.iconColours, if (CarLook.whiteIcons(context)) 1 else 0) { p.edit().putInt(CarLook.ICON_COLOURS, it).apply() }
                // I Showroom gjelder valget også fartsskiltet og farten
                choice(PickWay.SWAP, if (sign) "Battery, weather and sign background" else "Battery and weather background",
                    if (sign) "Makes them and the speed easy to read on every cover" else "Makes them easy to read on every cover",
                    listOf("Soft dark", "Outline"), HomeView.statusStyle(context)) {
                    context.prefs().edit().putInt("topStatusStyle", it).apply()
                }
                if (floating) choice(PickWay.SWAP, "Top icon background", "Same choice as for battery and weather. Outline has no dark area behind the icons",
                    CarLook.iconBackgrounds, if (CarLook.outlineIcons(context)) 1 else 0) { p.edit().putInt(CarLook.ICON_BACKGROUND, it).apply() }
            }
            "Brightness" -> {
                val b = Brightness.enabled(context)
                toggle("Automatic brightness", if (b) Brightness.status(context) + " · tap a level to try it for 4 s"
                    else "Daytime brightness by day, night brightness at night, with a gentle change at dusk and dawn", b) {
                    context.prefs().edit().putBoolean("brightAuto", it).apply()
                    if (it) Brightness.tick(context) else Brightness.takeOver(context, false)
                    post { refresh() }
                }
                if (b) {
                    val day = intArrayOf(100, 90, 80, 70, 60, 50)
                    choice(PickWay.SLIDER_TURNED, "Daytime brightness", null, day.map { "$it %" }, day.indexOf(Brightness.dayLevel(context)).let { if (it < 0) 1 else it }) {
                        context.prefs().edit().putInt("brightDay", day[it]).apply(); Brightness.preview(context, day[it])
                    }
                    val night = intArrayOf(50, 40, 30, 20, 15, 10, 5, 4, 3, 2, 1)
                    choice(PickWay.SLIDER_TURNED, "Night brightness", null, night.map { "$it %" }, night.indexOf(Brightness.nightLevel(context)).let { if (it < 0) 4 else it }) {
                        context.prefs().edit().putInt("brightNight", night[it]).apply(); Brightness.preview(context, night[it])
                    }
                    val after = intArrayOf(30, 45, 60, 75, 90, 120)
                    choice(PickWay.SLIDER, "Twilight length", "The night brightness is reached this long after sunset, and the light starts to come back this long before sunrise",
                        after.map { "$it min" }, after.indexOf(Brightness.nightAfter(context)).let { if (it < 0) 0 else it }) {
                        context.prefs().edit().putInt("brightNightAfter", after[it]).apply(); Brightness.tick(context)
                    }
                    val shift = intArrayOf(0, 15, 30, 45, 60, 90, 120)
                    choice(PickWay.SLIDER, "Evening dimming starts", "How long before sunset the light starts to go down",
                        shift.map { if (it == 0) "At sunset" else "$it min" }, shift.indexOf(Brightness.beforeSunset(context)).coerceAtLeast(0)) {
                        context.prefs().edit().putInt("brightBeforeSunset", shift[it]).apply(); Brightness.tick(context)
                    }
                    choice(PickWay.SLIDER, "Morning full brightness", "How long after sunrise the daytime brightness is back",
                        shift.map { if (it == 0) "At sunrise" else "$it min" }, shift.indexOf(Brightness.afterSunrise(context)).coerceAtLeast(0)) {
                        context.prefs().edit().putInt("brightAfterSunrise", shift[it]).apply(); Brightness.tick(context)
                    }
                    // Kvelden: lyset fra dag (oppe) til natt (nede) i løpet av tiden over
                    choice(PickWay.LINES, "Evening dimming curve", "How the light goes down during that time",
                        LightCurve.names, Brightness.curve(context), curve = { c -> { t -> 1 - LightCurve.shape(c, t) } }) {
                        context.prefs().edit().putInt("brightCurve", it).apply(); Brightness.tick(context)
                    }
                    // Morgenen: fra natt (nede) til dag (oppe)
                    choice(PickWay.LINES, "Morning brightening curve", "How the light comes back around sunrise",
                        LightCurve.names, Brightness.dawnCurve(context), curve = { c -> { t -> LightCurve.shape(c, t) } }) {
                        context.prefs().edit().putInt(Brightness.DAWN_CURVE, it).apply(); Brightness.tick(context)
                    }
                    toggle("Dim in tunnels", "Uses the tunnel list from the Norwegian road database and the phone's GPS: " +
                        "dims just before the tunnel and all the way through long tunnels. Needs the phone; without it only the sun and the clock decide",
                        RoadWatch.tunnelDimOn(context)) {
                        context.prefs().edit().putBoolean("tunnelDim", it).apply(); Brightness.tick(context)
                    }
                }
            }
            "Car screen" -> {
                choice(PickWay.SLIDER, "Start-up picture", "Your own picture (shared from the phone with «oppstart» in its name) over the whole screen when the car is switched on, this long after the screen lights up",
                    StartPicture.choices.map { if (it == 0) "Off" else "$it s" }, StartPicture.choices.indexOf(StartPicture.seconds(context)).let { if (it < 0) 2 else it }) {
                    context.prefs().edit().putInt("startPicSecs", StartPicture.choices[it]).apply()
                }
                choice(PickWay.SLIDER, "Car's own start-up screen", "When the car is switched on, show the car's own start screen this long before CarLink",
                    CarIntro.choices.map { if (it == 0) "Off" else "$it s" }, CarIntro.choices.indexOf(CarIntro.seconds(context)).let { if (it < 0) 0 else it }) {
                    context.prefs().edit().putInt("introSecs", CarIntro.choices[it]).apply()
                }
                // Bilskjermens eget klimapanel (dukker opp ved endringer i klimaanlegget). Dør-varselet er en egen innstilling og røres ikke.
                val airOn = runCatching { android.provider.Settings.System.getInt(context.contentResolver, "SETTING_FACTORY_AIR") }.getOrDefault(1) != 0
                choice(PickWay.SWAP, "Climate pop-up", "The car screen's own climate panel",
                    listOf("Show", "Hide"), if (airOn) 0 else 1) {
                    val v = if (it == 0) 1 else 0
                    AppLog.i("app", "climate pop-up ${if (v == 1) "shown" else "hidden"}")
                    // Raden i Showroom viser det som er lagret, og det er det først når kommandoen er ferdig
                    Thread { Root.run("settings put system SETTING_FACTORY_AIR $v"); if (room != null) post { refresh() } }.start()
                }
                toggle("Hide car's home screen", "The car screen's own home screen never shows. It still comes back by itself if CarLink stops working",
                    SystemFix.homesAway(context)) { context.prefs().edit().putBoolean("replaceFactoryHome", it).apply() }
                choice(PickWay.SWAP, "Door warning style", "CarLink: your own car in the middle of the screen. The car screen's own warning and climate panel are then turned off",
                    listOf("CarLink", "Car screen's own"), if (Doors.on(context)) 0 else 1) {
                    context.prefs().edit().putBoolean("doorCard", it == 0).apply()
                    if (it == 1) Doors.original(context, true)
                }
                if (CarViews.has(context) || CarViews.hasOpen(context) || CarViews.hasTop(context) || CarViews.path(context, CarViews.STARTUP) != null ||
                    CarViews.path(context, CarViews.MENU) != null || CarViews.path(context, CarViews.LOGO) != null) action("My car pictures", "Used in the door warning, kept only on this screen. Tap to delete them and use the standard pictures") {
                    askDelete("Delete the car pictures?", "To get them back, send them from the phone again") { CarViews.clear(context); refresh() }
                }
                else action("My car pictures", "Share two PNG pictures of your car (from the side, and one with «bak» in its name from behind) to «Send to car» on the phone") {}
                choice(PickWay.SWAP, "Car's side panel", "The tab on the edge of the screen from the car screen's own home screen",
                    listOf("Show", "Hide"), if (context.prefs().getBoolean("hideSidePanel", false)) 1 else 0) {
                    SystemFix.sidePanel(context, it == 0)
                }
            }
            "Display" -> {
                choice(PickWay.SLIDER, "Text and button size", null, UiScale.labels.toList(),
                    UiScale.factors.indexOfFirst { it == UiScale.factor(context) }.coerceAtLeast(1)) {
                    context.prefs().edit().putFloat("uiScale", UiScale.factors[it]).apply(); host.uiScaleChanged()
                }
                // Skjermtastaturet i alle apper (eier, 12. desember)
                val kbs = Keyboards.installed(context)
                if (kbs.isNotEmpty()) {
                    val want = Keyboards.wanted(context)
                    choice(PickWay.LINES, "On-screen keyboard", "Used when you type in any app. Traditional T9 types with the number keys, like an old phone",
                        kbs.map { it.label }, kbs.indexOfFirst { it.id == want }) { Keyboards.choose(context, kbs[it].id) }
                }
                choice(PickWay.SLIDER, "Animation speed", "Speed of opening apps and switching screens in the whole system",
                    listOf("Normal", "Fast", "Off"), context.prefs().getInt("sysAnim", 0)) {
                    context.prefs().edit().putInt("sysAnim", it).apply(); host.systemAnimationsChanged(it)
                }
                choice(PickWay.SWAP, "Status and navigation bars", "Hidden in every app: drag down from the top edge (hold the joystick down) to show them – they hide again by themselves",
                    listOf("Hide automatically", "Always show"), if (context.prefs().getBoolean("showBars", false)) 1 else 0) {
                    context.prefs().edit().putBoolean("showBars", it == 1).apply(); host.systemBarsChanged()
                }
            }
        }
    }

    /** Alle tillatelser samlet, med status: hva som er gitt, og ett trykk til riktig sted for det som mangler. */
    private fun access() {
        fun st(ok: Boolean, missing: String) = if (ok) "✓ Granted" else missing
        action("Notification access (music and navigation)",
            st(MediaListener.isEnabled(context), "Missing – needed for music and Google Maps navigation on the screen")) { host.openNotificationAccess() }
        action("Default home screen", st(host.isDefaultHome(), "Not set – tap to choose")) { host.makeDefaultHome() }
        action("Location and Bluetooth",
            st(Perms.missing(context, Perms.forRole(false)).isEmpty(), "Missing – needed for the connection")) { host.openAppPermissions() }
        val mock = runCatching {
            val ao = context.getSystemService(android.app.AppOpsManager::class.java)
            (if (android.os.Build.VERSION.SDK_INT >= 29) ao.unsafeCheckOpNoThrow(android.app.AppOpsManager.OPSTR_MOCK_LOCATION, android.os.Process.myUid(), context.packageName)
             else @Suppress("DEPRECATION") ao.checkOpNoThrow(android.app.AppOpsManager.OPSTR_MOCK_LOCATION, android.os.Process.myUid(), context.packageName)) ==
                android.app.AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
        action("Mock location (phone GPS in all apps)",
            st(mock, "Not set – Developer options → \"Select mock location app\" → CarLink")) { host.openDeveloperOptions() }
    }

    private fun updates() {
        val (code, name) = Updater.currentVersion(context)
        action("Installed version", "$name (build $code)" + (Updater.status.value.takeIf { it.isNotBlank() && !Updater.busy() }?.let { " · $it" } ?: "")) { host.checkUpdates() }
        Updater.available.value?.let { u ->
            if (Updater.busy()) action("Installing version ${u.versionName} …", Updater.status.value.ifBlank { null }) { host.installUpdate() }
            else action("Update to version ${u.versionName}", "Downloads and installs the new version") { host.installUpdate() }
        }
        action("Check for updates", null) { host.checkUpdates() }
        // «Version line» er tatt bort: 2.x er lagt ned (eier, 21. desember 2026)
        toggle("Automatic update check", "Looks for a new version when CarLink starts and every 6 hours",
            Updater.autoCheck(context)) { context.prefs().edit().putBoolean("autoUpdate", it).apply() }
        action("Send log to Claude", "What CarLink did the last 7 days and the system recently – sent to the phone, share it from there") { host.sendLog() }
        // Kilden til ordlistene i tastaturet (lisensen krever at den står her)
        val words = "Keyboard word lists: FrequencyWords by Hermit Dave (github.com/hermitdave/FrequencyWords), CC BY-SA 4.0"
        if (!note(words, Showroom.SUB)) page.addView(context.label(words, 13f, android.graphics.Color.WHITE).apply { setPadding(4.dp, 10.dp, 4.dp, 4.dp) })
        // Diagnoseappen: installeres herfra første gang, kan så åpnes herfra
        val dv = DiagnoseLink.installedVersion(context)
        val dst = DiagnoseLink.status.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
        action("CarLink Diagnose", (if (dv == null) "Not installed – tap to install" else "Installed (build $dv) – tap to open") + dst) {
            if (dv != null && DiagnoseLink.open(context)) return@action
            Thread { DiagnoseLink.installOrUpdate(context); post { refresh() } }.start()
            post { refresh() }
        }
        if (dv != null) action("Update CarLink Diagnose", null) {
            Thread { DiagnoseLink.installOrUpdate(context); post { refresh() } }.start()
            post { refresh() }
        }
    }

    /** Oppdater visningen (f.eks. når du kommer tilbake fra Android-innstillingene). */
    fun refresh() { if (isOpen) build() }

    private fun phone() {
        if (!CarPhone.allowed.value) {
            val why = if (!Hub.connected.value) "The phone is not connected" else "Not allowed on the phone yet: open CarLink Sender on the phone and tap «Calls and messages in the car»."
            if (!note(why, Showroom.AMBER)) page.addView(context.label(why, 14f, 0xFFFFC83D.toInt()).apply { setPadding(0, 4.dp, 0, 8.dp) })
        }
        val p = context.prefs()
        toggle("Call window", "Shows who is calling, with Answer, Decline and Hang up. The sound still goes through the car",
            CarPhone.windowOn(context)) { p.edit().putBoolean("phoneUiWindow", it).apply() }
        toggle("Stay in CarLink during calls", "The car's own picture doesn't take over the screen when you call or answer. The reversing camera still comes up",
            CarPhone.stayOn(context)) { p.edit().putBoolean("phoneUiStay", it).apply() }
        toggle("Messages button", "On the home screen, with a red dot when there is a new text message",
            CarPhone.smsOn(context)) { p.edit().putBoolean("phoneUiSms", it).apply() }
        toggle("Phone button", "On the home screen: call your favourites and recent calls",
            CarPhone.phoneOn(context)) { p.edit().putBoolean("phoneUiCalls", it).apply() }
        toggle("Notifications button", "On the home screen, right of Messages: everything from the phone that isn't a message (stories, likes, e-mail, calendar …)",
            CarNotifs.on(context)) { p.edit().putBoolean("notifShow", it).apply() }
        toggle("Notification pop-up", "A small card at the top when a new notification or message comes. The screen isn't dimmed",
            CarNotifs.popupOn(context)) { p.edit().putBoolean("notifPopup", it).apply() }
        choice(PickWay.SWAP, "Phone menu size", "Favourites, recent calls and messages. The call window is always a pop-up. On the steering wheel, Hang up opens and closes the phone menu when you are not in a call",
            listOf("Pop-up", "Full screen"), if (CarPhone.fullOn(context)) 1 else 0) { p.edit().putBoolean("phoneUiFull", it == 1).apply() }
        toggle("Hide car's phone app", "Answering or hanging up on the steering wheel doesn't open it, and when the call is over " +
            "you get back what was on the screen. You can still open it yourself",
            JoyMouseService.phoneBlock(context)) { p.edit().putBoolean("phoneBlock", it).apply() }
        if (PhoneCache.exists(context)) action("Saved contacts and messages", "Kept encrypted on this screen and only readable while your phone is connected. Tap to delete them (the phone sends them again)") {
            askDelete("Delete the saved contacts and messages?", "The phone sends them again when it is connected") { CarPhone.clearSaved(context); refresh() }
        }
        // Sist, så den ikke skyver parene over når den dukker opp
        val hiddenApps = CarNotifs.hidden(context)
        if (hiddenApps.isNotEmpty()) action("Hidden notification apps (${hiddenApps.size})", "Hidden with «Hide» in the notification list. Tap to show them all again") {
            CarNotifs.showAll(context); refresh()
        }
    }

    private fun link() {
        if (sub == "Phone") { phone(); return }
        submenu("Phone", "Calls and text messages from the phone")
        toggle("Faster Wi-Fi connection", WifiLearn.summary(context), WifiLearn.on(context)) {
            context.prefs().edit().putBoolean("wifiLearn", it).apply(); post { refresh() }
        }
        action("Reset Wi-Fi learning", null) { WifiLearn.reset(context); refresh() }
        toggle("Block tracking by screen maker", "The car screen's own software sends your position to its maker (sz-spdtech.com). " + VendorBlock.status(context),
            VendorBlock.on(context)) { VendorBlock.set(context, it) }
        action("Reconnect phone", null) { host.restartLink() }
        action("Pair new Bluetooth phone", "Makes the screen visible for Bluetooth for 5 minutes") { host.makeDiscoverable() }
        action("Bluetooth settings", null) { host.openBluetoothSettings() }
        toggle("Demo mode", "Simulated phone, to try the screen without a phone", DemoFeeder.active) { host.demoChanged(it) }
    }

    // ---------------------------------------------------------------- byggeklosser

    private fun groupPill(g: Group, on: Boolean, t: Ambient.Theme): View {
        val fg = if (on && ColorUtils.calculateLuminance(t.accent) > 0.5) 0xFF101418.toInt() else C.TEXT
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(14.dp, 0, 14.dp, 0)
            background = rounded(if (on) t.accent else 0x14FFFFFF, 14)
            addView(ImageView(context).apply { setImageResource(g.icon); setColorFilter(fg) }, LinearLayout.LayoutParams(22.dp, 22.dp))
            addView(context.label(g.label, 15f, fg, on).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = 12.dp })
            setOnClickListener {
                if (g == Group.ANDROID) { host.openAndroidSettings(); return@setOnClickListener }
                current = g; sub = null; build()
            }
        }
    }

    /** Showroom: raden legges på siden som fylles ut, i stedet for å bygges her. Gir false i Classic. */
    private fun card(title: String, text: String?, kind: ShowPage.Kind): Boolean { val p = into ?: return false; p.cards += ShowPage.Card(title, text, kind); return true }
    private fun note(text: String, color: Int) = card(text, null, ShowPage.Note(color))

    private fun rowBox(title: String): LinearLayout = LinearLayout(context).apply {
        tag = title
        orientation = LinearLayout.VERTICAL
        setPadding(0, 12.dp, 0, 12.dp)
        page.addView(this, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun texts(title: String, sub: String?) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        addView(context.label(title, 16f, C.TEXT))
        if (sub != null) addView(context.label(sub, 12.5f, 0xA6FFFFFF.toInt()).apply { setPadding(0, 3.dp, 0, 0) })
    }

    private fun toggle(title: String, sub: String?, value: Boolean, set: (Boolean) -> Unit) {
        if (card(title, sub, ShowPage.Switch(value) { set(!value); build() })) return
        val r = rowBox(title)
        val line = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        line.addView(texts(title, sub), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        line.addView(switchView(value), LinearLayout.LayoutParams(52.dp, 30.dp).apply { leftMargin = 16.dp })
        line.setOnClickListener { set(!value); build() }
        r.addView(line)
    }

    private fun switchView(on: Boolean): View = FrameLayout(context).apply {
        background = rounded(if (on) theme.accent else 0x33FFFFFF, 15)
        addView(View(context).apply { background = rounded(0xFFFFFFFF.toInt(), 12) },
            LayoutParams(24.dp, 24.dp, Gravity.CENTER_VERTICAL or if (on) Gravity.END else Gravity.START).apply { setMargins(3.dp, 0, 3.dp, 0) })
    }

    /** [way]: hvordan det velges i Showroom. [curve]: valgfri liten kurve foran hvert valg – lysnivået (0 = mørkt, 1 = lyst) over tid (0–1). */
    private fun choice(way: PickWay, title: String, sub: String?, options: List<String>, selected: Int,
                       curve: ((Int) -> ((Double) -> Double))? = null, long: Boolean = false, pick: (Int) -> Unit) {
        if (card(title, sub, ShowPage.Choice(way, options, selected, curve, long) { AppLog.i("ui", "$title: ${options[it]}"); pick(it); build() })) return
        val r = rowBox(title)
        r.addView(texts(title, sub))
        val chips = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 10.dp, 0, 0) }
        val darkText = ColorUtils.calculateLuminance(theme.accent) > 0.5
        options.forEachIndexed { i, o ->
            val on = i == selected
            val fg = if (on && darkText) 0xFF101418.toInt() else C.TEXT
            chips.addView(context.label(o, 14f, fg, on).apply {
                gravity = Gravity.CENTER
                setPadding(if (curve != null) 14.dp else 18.dp, 9.dp, 18.dp, 9.dp)
                curve?.let { f ->
                    setCompoundDrawablesRelativeWithIntrinsicBounds(CurveIcon(f(i), fg, resources.displayMetrics.density), null, null, null)
                    compoundDrawablePadding = 8.dp
                }
                background = rounded(if (on) theme.accent else 0x1FFFFFFF, 18)
                setOnClickListener { if (!on) { pick(i); build() } }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = 8.dp })
        }
        // Mange valg: raden kan rulles sideveis i stedet for å bli kuttet
        r.addView(android.widget.HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = OVER_SCROLL_NEVER
            addView(chips)
        })
    }

    /** Raden som nettopp ble laget, gjelder ikke nå: grå, og kan ikke trykkes på. Det som er valgt, står. */
    private fun notUsed() {
        into?.let { it.cards.last().off = true; return }
        fun off(v: View) { v.isClickable = false; v.isEnabled = false; if (v is android.view.ViewGroup) for (i in 0 until v.childCount) off(v.getChildAt(i)) }
        page.getChildAt(page.childCount - 1)?.let { it.alpha = 0.4f; off(it) }
    }

    /** Styrken på den smarte magneten: dra med fingeren, eller trykk − og + (enklest med joysticken). Raden bygges ikke på nytt imens. */
    private fun strength(magnet: MagnetPointer.Choice) {
        val step = MagnetPointer.STRENGTH_STEP
        val help = if (magnet.on) "How much the magnet helps. Higher: you move less and it takes hold from further away. 25 % is standard"
            else "Turn on Smart magnet to change this"
        if (card("Strength", help, ShowPage.Slide(MagnetPointer.STRENGTH_MAX, step, magnet.strength) { context.prefs().edit().putInt(MagnetPointer.STRENGTH, it).apply() })) {
            if (!magnet.on) notUsed()
            return
        }
        val r = rowBox("Strength")
        r.addView(texts("Strength", help))
        val value = context.label("${magnet.strength} %", 16f, C.TEXT, true).apply { gravity = Gravity.CENTER }
        val bar = SeekBar(context).apply {
            max = MagnetPointer.STRENGTH_MAX / step; progress = magnet.strength / step
            progressTintList = android.content.res.ColorStateList.valueOf(theme.accent); thumbTintList = progressTintList
            contentDescription = "Strength"
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    value.text = "${p * step} %"
                    context.prefs().edit().putInt(MagnetPointer.STRENGTH, p * step).apply()
                }
            })
        }
        fun button(t: String, name: String, by: Int) = context.label(t, 22f, C.TEXT, true).apply {
            gravity = Gravity.CENTER; contentDescription = name
            background = rounded(0x1FFFFFFF, 18)
            setOnClickListener { bar.progress += by }
        }
        r.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 10.dp, 0, 0)
            addView(button("−", "Less", -1), LinearLayout.LayoutParams(64.dp, 48.dp))
            addView(bar, LinearLayout.LayoutParams(0, 48.dp, 1f).apply { leftMargin = 8.dp; rightMargin = 8.dp })
            addView(button("+", "More", 1), LinearLayout.LayoutParams(64.dp, 48.dp))
            addView(value, LinearLayout.LayoutParams(72.dp, LinearLayout.LayoutParams.WRAP_CONTENT))
        })
        if (!magnet.on) notUsed()
    }

    /**
     * Ingenting slettes med ett trykk (bilbildene forsvant slik i bilen 25. desember). Cancel er det trygge valget: Tilbake, Hjem og
     * et trykk utenfor gjør det samme. Knappene er store nok til å treffes med joysticken.
     */
    private fun askDelete(question: String, text: String, delete: () -> Unit) {
        if (room != null) {
            room.ask(question, text, listOf("Cancel", "Delete")) { AppLog.i("ui", "$question ${if (it == 1) "Delete" else "Cancel"}"); if (it == 1) delete() }
            return
        }
        val d = android.app.AlertDialog.Builder(context).setTitle(question).setMessage(text)
            .setPositiveButton("Delete") { _, _ -> AppLog.i("ui", "$question Delete"); delete() }
            .setNegativeButton("Cancel") { _, _ -> AppLog.i("ui", "$question Cancel") }
            .show()
        for (b in listOf(d.getButton(android.app.AlertDialog.BUTTON_POSITIVE), d.getButton(android.app.AlertDialog.BUTTON_NEGATIVE))) {
            b.minHeight = 56.dp; b.minWidth = 130.dp; b.textSize = 18f
        }
        OpenWindows.track(d)
    }

    /** Det samme valget i den nye menyen: en liste som de andre, og «An app …» åpner en liste med appene. Gir false i den gamle. */
    private fun pickInMenu(p: MenuButton.Press, now: String): Boolean {
        val keys = MenuButton.choices(p).keys.toList() + "app"; val app = now.startsWith("app:")
        fun set(v: String) { AppLog.i("ui", "${p.title}: ${MenuButton.label(context, v)}"); MenuButton.set(context, p, v); build() }
        val apps = ShowPage.Inner(keys.lastIndex, "Choose an app") {
            val all = AppCatalog.apps.value
            if (all.isEmpty()) null else ShowPage.Choice(PickWay.LINES, all.map { it.label }, all.indexOfFirst { "app:" + it.component.packageName == now }, null, long = true) {
                set("app:" + all[it].component.packageName)
            }
        }
        return card(p.title, if (now != p.default) "Standard: ${MenuButton.label(context, p.default)}" else null,
            ShowPage.Choice(PickWay.LINES, MenuButton.choices(p).values + "An app …", if (app) keys.lastIndex else keys.indexOf(now), null,
                long = true, value = MenuButton.label(context, now), inner = apps) { set(keys[it]) })
    }

    /** Velg hva Meny-knappen skal gjøre: en CarLink-funksjon eller en app. */
    private fun pickMenuAction(p: MenuButton.Press) {
        val keys = MenuButton.choices(p).keys.toList() + "app"
        val names = MenuButton.choices(p).values.toList() + "An app …"
        android.app.AlertDialog.Builder(context).setTitle(p.title)
            .setItems(names.toTypedArray()) { _, i ->
                if (keys[i] == "app") {
                    val apps = AppCatalog.apps.value
                    OpenWindows.track(android.app.AlertDialog.Builder(context).setTitle("Choose an app")
                        .setItems(apps.map { it.label }.toTypedArray()) { _, j ->
                            MenuButton.set(context, p, "app:" + apps[j].component.packageName); build()
                        }.show())
                } else { MenuButton.set(context, p, keys[i]); build() }
            }.show().let { OpenWindows.track(it) }
    }

    /** Rad som åpner en undermeny. */
    private fun submenu(title: String, summary: String?) {
        into?.let { it.subs += ShowPage.Sub(title, summary, subIcon(title)); return }
        action(title, summary) { sub = title; build() }
    }

    private fun action(title: String, sub: String?, run: () -> Unit) {
        if (card(title, sub, ShowPage.Go(run))) return
        val r = rowBox(title)
        val line = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        line.addView(texts(title, sub), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        line.addView(TextView(context).apply { text = "›"; textSize = 26f; setTextColor(0xB3FFFFFF.toInt()) })
        line.setOnClickListener { run() }
        r.addView(line)
    }
}

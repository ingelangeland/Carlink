package no.carlink

import android.view.Gravity
import android.widget.LinearLayout

/** Settings: det som settes én gang. Én rad per underside, med det som gjelder nå under navnet. */
class SettingsPage(act: PhoneActivity) : Page(act) {
    override val sky = Accent.TURQUOISE
    private val balls = Sub.entries.map { Ball(act, it.icon, it.color) }
    private val rows = Sub.entries.map { s ->
        Row(act, s.label, "", balls[s.ordinal], inset = 56, tail = android.widget.ImageView(act).apply { setImageDrawable(GlyphIcon(Glyph.RIGHT, 26, 0xFF9AA2AD.toInt())) })
            .apply { press(10.dp.toFloat()); setOnClickListener { act.open(s) } }
    }
    init { heading("Settings", "Set once. CarLink does the rest."); rows.forEach { view.addView(it) }; refresh() }

    override fun refresh() {
        val n = act.missing.size; val p = act.prefs()
        rows[0].say(if (n == 0) "Everything is allowed" else "$n missing", if (n == 0) Ink.FINE else Ink.MISSING)
        balls[0].tint(if (n == 0) Ink.GREEN else Ink.ORANGE)
        rows[1].say(PhoneAppRules.startLine(p.getBoolean("auto", false), act.chosen(), act.devices))
        rows[2].say((if (HotspotSignal.enabled(act)) "On" else "Off") + " · Samsung routines")
        rows[3].say(PhoneAppRules.connectionLine(act.car, p.getBoolean("hotspot", false)))
        val new = Updater.available.value
        if (new != null) rows[4].say("New version ${new.versionName}", Ink.FINE) else rows[4].say("Version ${Updater.currentVersion(act).second}")
    }
}

/** En underside i Settings, med tilbakepil. */
abstract class SubPage(act: PhoneActivity, val sub: Sub) : Page(act) {
    override val sky get() = sub.sky
    private val switches = ArrayList<SwitchRow>()
    init {
        view.addView(LinearLayout(act).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(act.iconButton(Glyph.BACK, 30, 48, "Back to Settings", sub.sky) { act.open(null) }, LinearLayout.LayoutParams(48.dp, 52.dp))
            addView(act.h1(sub.label), LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = 4.dp })
        }, lp(bottom = 12).apply { marginStart = (-14).dp })
    }
    protected fun switch(name: String, text: String, on: Boolean, change: (Boolean) -> Unit) = SwitchRow(act, name, text, on, change = change).also { switches += it; view.addView(it) }
    override fun tint(accent: Int) = switches.forEach { it.tint(accent) }
}

class PermissionsPage(act: PhoneActivity) : SubPage(act, Sub.PERMISSIONS) {
    private val balls = Need.entries.map { Ball(act, Glyph.SHIELD, Ink.GREEN) }
    private val words = Need.entries.map { n -> WordButton(act, "Allow", Ink.ORANGE) { go(n) }.apply { contentDescription = "Allow: ${n.row}" } }
    private val rows = Need.entries.map { n -> Row(act, n.row, "", balls[n.ordinal], inset = 56, tail = words[n.ordinal]).also { view.addView(it) } }
    init {
        view.addView(act.sub(strong("Samsung: also choose Unrestricted under Settings → Apps → CarLink Sender → Battery.", "Samsung:")), lp(top = 14))
        refresh()
    }
    private fun go(n: Need) { act.missing.firstOrNull { it.sub == n }?.go?.invoke() }

    override fun refresh() = Need.entries.forEach { n ->
        val i = n.ordinal; val bad = act.missing.any { it.sub == n }
        // Posisjon hele tiden trengs bare når CarLink starter av seg selv
        val idle = n == Need.PLACE && !bad && !Perms.has(act, android.Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        balls[i].tint(if (bad) Ink.ORANGE else if (idle) Ink.GREY else Ink.GREEN); words[i].shown(bad)
        rows[i].say(if (idle) "Only needed with Automatic start" else if (!bad) "Allowed" else "Missing: " + when (n) {
            Need.BASIC -> lacking(); Need.NOTIF -> "notification access"; Need.BATTERY -> "CarLink may be stopped to save battery"; Need.PLACE -> "needed when CarLink starts by itself" },
            if (idle) Ink.SUB else if (bad) Ink.MISSING else Ink.FINE)
    }
    /** Hvilke av de vanlige tillatelsene som mangler, med ordene Android bruker. */
    private fun lacking() = Perms.missing(act, Perms.forRole(true)).map { when {
        "LOCATION" in it -> "location"; "NOTIFICATIONS" in it -> "notifications"; else -> "nearby devices (Bluetooth)" } }.distinct().joinToString(", ")
}

class StartPage(act: PhoneActivity) : SubPage(act, Sub.START) {
    private val auto = switch("Automatic start", "CarLink starts when the phone connects to one of these", act.prefs().getBoolean("auto", false)) { act.automatic(it) }
    private val list = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
    private var shown: List<PhoneAppRules.Device>? = null
    private var accent = Accent.TURQUOISE
    init {
        view.title("Start with", top = 16); view.addView(list)
        view.addView(act.sub("CarLink stops 2 minutes after Bluetooth is gone."), lp(top = 14))
        refresh()
    }
    override fun refresh() {
        auto.set(act.prefs().getBoolean("auto", false))
        if (shown == act.devices) return
        shown = act.devices
        list.removeAllViews()
        if (act.devices.isEmpty()) { list.addView(act.sub("No paired Bluetooth devices yet"), lp(top = 8, bottom = 8)); return }
        // Flere kan velges. De valgte står først når siden åpnes; radene flytter seg ikke under fingeren
        for (d in PhoneAppRules.chosenFirst(act.devices, act.chosen())) list.addView(TickRow(act, d.name, d.address in act.chosen()) { on ->
            act.prefs().edit().putStringSet("triggers", HashSet(if (on) act.chosen() + d.address else act.chosen() - d.address)).apply()
            act.changed()
        }.also { it.tint(accent) })
    }
    override fun tint(accent: Int) { super.tint(accent); this.accent = accent; for (i in 0 until list.childCount) (list.getChildAt(i) as? TickRow)?.tint(accent) }
}

class HotspotPage(act: PhoneActivity) : SubPage(act, Sub.HOTSPOT) {
    init {
        switch("Signal to Samsung routines", "A silent notification when the car comes and goes", HotspotSignal.enabled(act)) { on ->
            act.prefs().edit().putBoolean(HotspotSignal.PREF, on).apply(); act.changed() }
        view.title("Make two routines", "In Samsung’s Modes and Routines", top = 14)
        routine("1. The car comes", Ink.GREEN, HotspotSignal.ON, "Mobile Hotspot on, Wi-Fi off", "Try on", true)
        routine("2. The car leaves", Ink.ORANGE, HotspotSignal.OFF, "Mobile Hotspot off, Wi-Fi on", "Try off", false)
        view.addView(act.sub("Turn off your old Bluetooth routine. The hotspot stays on for 1.5 minutes after the car is off, so it is ready after a short stop."), lp(top = 12))
    }
    private fun routine(name: String, color: Int, word: String, then: String, button: String, on: Boolean) {
        val r = Row(act, name, strong("If: Notification received → CarLink Sender → keyword $word", "If:", word),
            tail = WordButton(act, button, color) { HotspotSignal.send(act, on, "tried from the app") })
        r.gravity = Gravity.TOP; r.setPadding(0, 14.dp, 0, 14.dp); r.title.setTextColor(Ink.mix(color, 0.6f, Ink.WHITE))
        r.words.addView(act.sub(strong("Then: $then", "Then:")), lp(top = 3))
        view.addView(r)
    }
}

class ConnectionPage(act: PhoneActivity) : SubPage(act, Sub.CONNECTION) {
    private val field = act.say("", 17f, Ink.WHITE, Ink.plain, 1f)
    private val direct: SwitchRow
    init {
        view.addView(act.sub("Normally nothing to change: the car screen finds the phone by itself on the phone's hotspot."), lp(bottom = 12))
        view.title("Car screen Bluetooth")
        view.addView(LinearLayout(act).apply {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = 54.dp; setPadding(16.dp, 8.dp, 12.dp, 8.dp)
            background = android.graphics.drawable.GradientDrawable().apply { setColor(0x14FFFFFF); cornerRadius = 16.dp.toFloat() }
            addView(field, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(android.widget.ImageView(act).apply { setImageDrawable(GlyphIcon(Glyph.OPEN, 26, Ink.WHITE)) })
            press(16.dp.toFloat()); setOnClickListener { choose() }
        }, lp(top = 8))
        view.addView(WordButton(act, "Phone’s Bluetooth settings", Ink.BLUE) { act.startActivity(android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) }, lp(w = WRAP, top = 4, bottom = 10))
        direct = switch("Direct Wi-Fi from the phone", "Only without the phone’s hotspot. The screen gets no internet. Used the next time you connect.", act.direct) { act.direct = it }
        refresh()
    }
    override fun refresh() { field.put(act.car?.name ?: PhoneAppRules.NONE); direct.set(act.direct) }

    private fun choose() {
        val list = act.devices
        Ask.pick(act, "Car screen Bluetooth", listOf(PhoneAppRules.NONE) + list.map { it.name }, list.indexOf(act.car) + 1) { act.pickCar(list.getOrNull(it - 1)) }
    }
}

class UpdatesPage(act: PhoneActivity) : SubPage(act, Sub.UPDATES) {
    private val newer = act.name(""); private val have = act.sub("")
    private val box = GlowBox(act, Ink.BLUE).apply { addView(newer); addView(have, lp(top = 3, bottom = 12)); addView(LitButton(act, "Update", Ink.BLUE) { act.update() }) }
    private val version = Row(act, "", "")
    private val check = LitButton(act, "Check for updates", Ink.BLUE) { act.checkForUpdates() }
    init { view.addView(box, lp(bottom = 16)); view.addView(version); view.addView(check, lp(top = 14)); refresh() }

    override fun refresh() {
        val a = Updater.available.value; val s = Updater.status.value
        val (code, name) = Updater.currentVersion(act)
        box.shown(a != null)
        if (a != null) { newer.put("New version ${a.versionName}"); have.put("You have $name") }
        version.title.put("Version $name"); version.say("Build $code" + if (s.isNotBlank()) "\n$s" else "")
        check.tint(if (a != null) Ink.GREY else Ink.BLUE)
    }
}

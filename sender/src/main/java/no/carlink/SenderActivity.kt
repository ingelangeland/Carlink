package no.carlink

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.Manifest
import android.content.res.ColorStateList
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import android.view.ViewOutlineProvider
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import no.carlink.sender.R
import org.json.JSONObject

/**
 * Telefonsiden, i fire faner: Home (status, musikk, rute), Car (hva som deles med bilen),
 * Reports (logger) og Setup (tillatelser, automatisk start, tilkobling, oppdatering).
 */
class SenderActivity : AppCompatActivity() {

    private enum class Tab(val label: String, val icon: Int) {
        HOME("Home", R.drawable.ic_tab_home), CAR("Car", R.drawable.ic_tab_car),
        REPORTS("Reports", R.drawable.ic_tab_reports), SETUP("Setup", R.drawable.ic_tab_setup)
    }

    /** Farger fra coveret, som på bilskjermen. Alt som skal skifte farge, legger seg til i [tints]. */
    private var look = Look.DEFAULT
    private val tints = ArrayList<(Look) -> Unit>()
    private lateinit var backdrop: LookBackground
    private var lastArt: android.graphics.Bitmap? = null

    private val pages = ArrayList<ScrollView>()
    private val tabViews = ArrayList<LinearLayout>()
    private var tab = 0

    // Home
    private lateinit var dot: View
    private lateinit var bigStatus: TextView
    private lateinit var statusTv: TextView
    private lateinit var updateBtn: TextView
    private lateinit var fixCard: LinearLayout
    private lateinit var fixText: TextView
    private lateinit var fixBtn: TextView
    private lateinit var cover: ImageView
    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var sourceTv: TextView
    private lateinit var playBtn: ImageButton

    // Car
    private lateinit var phoneSwitch: SwitchCompat
    private lateinit var muteSwitch: SwitchCompat
    private lateinit var audioBtn: TextView

    // Reports
    private lateinit var carReportTv: TextView
    private lateinit var joyBtn: TextView

    // Setup
    private lateinit var permList: LinearLayout
    private lateinit var triggerList: LinearLayout
    private lateinit var spinner: Spinner
    private lateinit var hotspotSwitch: SwitchCompat
    private lateinit var versionTv: TextView
    private var devices: List<Pair<String, String>> = emptyList() // navn, adresse

    private val bgLocLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { updateSetup(); guide.next() }
    private val projLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val d = r.data
        if (r.resultCode == RESULT_OK && d != null) LinkService.startAudio(this, r.resultCode, d, muteSwitch.isChecked)
        else toast("Audio streaming cancelled")
    }
    private val micLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) askProjection() else toast("CarLink needs audio capture permission to stream the music")
    }
    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { loadDevices(); updateSetup(); guide.next() }
    private val phonePerms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (!PhoneShare.allow(this)) Toast.makeText(this, "Connect to the car screen first, then turn it on again", Toast.LENGTH_LONG).show()
        updatePhoneSwitch()
    }
    /** Lesing av SMS kom til senere (12. desember): spør én gang dem som alt har slått på samtaler og meldinger. */
    private val smsPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        AppLog.i("phone", "reading text messages: ${if (ok) "allowed" else "not allowed"}")
    }
    /** Kalenderen kom til i 3.13.0: det samme spørsmålet, én gang. */
    private val calendarPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        AppLog.i("calendar", "reading the calendar: ${if (ok) "allowed" else "not allowed"}")
        if (ok) PhoneCalendar.again(this)
    }
    private val guide = SetupGuide(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLog.init(this)
        Updater.apkName = "CarLink-Sender-telefon.apk"

        // Bakgrunnen går helt ut til kantene, bak statuslinjen – som på bilskjermen
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION") run { window.statusBarColor = 0; window.navigationBarColor = 0 }
        val frame = FrameLayout(this)
        backdrop = LookBackground(this)
        frame.addView(backdrop, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        frame.addView(root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        val content = FrameLayout(this)
        listOf(home(), car(), reports(), setup()).forEach { col ->
            val s = ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(col) }
            pages += s
            content.addView(s, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        root.addView(content, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(tabBar(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 84.dp))
        // Nyere Android tegner appen under statuslinjen og navigasjonen: hold innholdet unna dem (og tastaturet)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, i ->
            val b = i.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(frame)
        applyLook(Look.DEFAULT)
        show(intent?.getIntExtra("tab", -1)?.takeIf { it >= 0 } ?: savedInstanceState?.getInt("tab") ?: 0)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    kotlinx.coroutines.flow.combine(Hub.status, ConnTimeline.last) { s, t -> if (t != null) "$s · last connection took $t" else s }
                        .collect { statusTv.text = it }
                }
                launch {
                    Hub.connected.collect { on ->
                        bigStatus.text = if (on) "Connected to the car" else "Not connected"
                        bigStatus.setTextColor(if (on) C.OK else C.TEXT)
                        dot.background = rounded(if (on) C.OK else C.SUB, 8)
                    }
                }
                launch { Hub.localMedia.collect { if (!demoLook) renderMedia(it) } }
                launch {
                    kotlinx.coroutines.flow.combine(Updater.available, Updater.status) { a, s -> a to s }.collect { (a, s) ->
                        updateBtn.visibility = if (a != null) View.VISIBLE else View.GONE
                        if (a != null) updateBtn.text = "Update to version ${a.versionName}"
                        val (code, name) = Updater.currentVersion(this@SenderActivity)
                        versionTv.text = "Version $name (build $code)" + if (s.isNotBlank()) "\n$s" else ""
                    }
                }
                launch {
                    Hub.audioStreaming.collect { on ->
                        audioBtn.text = if (on) "■ Stop the sound on the screen" else "Play the sound on the screen"
                        audioBtn.background = rounded(if (on) C.WARN else look.accent, 22)
                    }
                }
            }
        }

        // Tillatelser spørres én om gangen (Androids egne spørsmål, eller forklaring + «Gå til innstillinger» / «Avbryt»)
        guide.add(SetupGuide.Step("perms", "Permissions", null,
            done = { basicPermsOk() },
            action = { askBasicPerms() }))
        guide.add(SetupGuide.Step("notif", "Show music and navigation in the car",
            "CarLink needs notification access to see which music is playing and the next turn from Google Maps.\n\n" +
                "Turn on \"CarLink Sender\" on the next page.",
            done = { MediaListener.isEnabled(this) },
            action = { SetupGuide.openNotificationAccess(this) }))
        guide.add(SetupGuide.Step("battery", "Run in the background", null,
            done = { batteryOk() }, action = { askBattery() }))
        guide.add(SetupGuide.Step("bgloc", "Location when CarLink starts by itself",
            "For the map in the car to get GPS when CarLink starts automatically, location must be allowed all the time.\n\n" +
                "Choose \"Allow all the time\" on the next page.",
            done = { !autoOn() || bgLocOk() },
            action = { askBgLoc() }))
        if (intent?.getBooleanExtra("demolook", false) == true) showDemoLook()
        if (intent?.getBooleanExtra("carlink_audio", false) == true) toggleAudio()
        if (intent?.getBooleanExtra("carlink_update", false) == true) lifecycleScope.launch { Updater.install(this@SenderActivity) }
        if (intent?.getBooleanExtra("autoconnect", false) == true) connect()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getIntExtra("tab", -1).takeIf { it >= 0 }?.let { show(it) }
        if (intent.getBooleanExtra("carlink_audio", false)) toggleAudio()
        if (intent.getBooleanExtra("carlink_update", false)) lifecycleScope.launch { Updater.install(this@SenderActivity) }
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putInt("tab", tab) }

    override fun onResume() {
        super.onResume()
        updatePhoneSwitch()
        if (PhoneShare.on(this) && !Perms.has(this, android.Manifest.permission.READ_SMS) && !prefs().getBoolean("askedSms", false)) {
            prefs().edit().putBoolean("askedSms", true).apply()
            smsPerm.launch(android.Manifest.permission.READ_SMS)
        } else if (PhoneShare.on(this) && !Perms.has(this, Manifest.permission.READ_CALENDAR) && !prefs().getBoolean("askedCalendar", false)) {
            prefs().edit().putBoolean("askedCalendar", true).apply()
            calendarPerm.launch(Manifest.permission.READ_CALENDAR)
        }
        updateReports()
        loadDevices()
        updateSetup()
        BtTrigger.checkNow(this)
        guide.next()
        if (Updater.autoCheck(this)) lifecycleScope.launch { Updater.check(this@SenderActivity, 3 * 3_600_000L, notify = true) }
    }

    // ---------------------------------------------------------------- faner

    private fun tabBar() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        Tab.entries.forEachIndexed { i, t ->
            val v = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                isClickable = true; contentDescription = t.label
                // Rund knapp som snarveiene på bilskjermen, med navnet midt under
                addView(ImageView(context).apply { setImageResource(t.icon); setPadding(11.dp, 11.dp, 11.dp, 11.dp) }, LinearLayout.LayoutParams(46.dp, 46.dp))
                addView(label(t.label, 12f, C.TEXT).apply { gravity = Gravity.CENTER; setPadding(0, 5.dp, 0, 0) },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                setOnClickListener { show(i) }
            }
            tabViews += v
            addView(v, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        }
    }

    private fun show(i: Int) {
        val changed = i != tab
        tab = i.coerceIn(0, pages.size - 1)
        pages.forEachIndexed { k, p -> p.visibility = if (k == tab) View.VISIBLE else View.GONE }
        tabViews.forEachIndexed { k, v ->
            val on = k == tab
            (v.getChildAt(0) as ImageView).apply {
                setColorFilter(if (on) look.onAccent else 0xFFFFFFFF.toInt())
                background = if (on) rounded(look.accent, 23) else rounded(Look.alpha(look.dark, 0x8C), 23, 0x29FFFFFF)
            }
            (v.getChildAt(1) as TextView).setTextColor(if (on) look.accent else 0xB3FFFFFF.toInt())
        }
        // Tastaturet bort når du bytter fane
        if (changed) currentFocus?.let { f ->
            f.clearFocus()
            getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(f.windowToken, 0)
        }
    }

    // ---------------------------------------------------------------- Home

    private fun home() = page("CarLink") {
        updateBtn = primary("Update") { lifecycleScope.launch { Updater.install(this@SenderActivity) } }
        updateBtn.visibility = View.GONE
        addView(updateBtn, full(0, 12))

        // Mangler noe i oppsettet: én tydelig beskjed
        fixCard = card {
            fixText = label("", 16f, C.TEXT, true)
            addView(fixText)
            fixBtn = pill("Fix it", C.WARN) { missing().firstOrNull()?.second?.invoke() }
            addView(fixBtn, full(12))
        }
        fixCard.visibility = View.GONE

        card {
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                dot = View(context).apply { background = rounded(C.SUB, 8) }
                addView(dot, LinearLayout.LayoutParams(14.dp, 14.dp).apply { rightMargin = 12.dp })
                bigStatus = label("Not connected", 22f, C.TEXT, true)
                addView(bigStatus)
            })
            statusTv = label("", 14f, 0xB3FFFFFF.toInt()).apply { setPadding(0, 8.dp, 0, 0) }
            addView(statusTv)
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(primary("Connect") { connect() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = 10.dp })
                addView(second("Disconnect") { LinkService.stop(this@SenderActivity) }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }, full(16))
        }

        card {
            sourceTv = label("", 11f, C.ACCENT, true).apply { letterSpacing = 0.08f }
            tints += { l -> sourceTv.setTextColor(l.accent) }
            addView(sourceTv)
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                cover = ImageView(context).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP; background = rounded(0x33FFFFFF, 12)
                    outlineProvider = ViewOutlineProvider.BACKGROUND; clipToOutline = true
                }
                addView(cover, LinearLayout.LayoutParams(64.dp, 64.dp))
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(14.dp, 0, 0, 0)
                    title = label("", 16f, C.TEXT, true).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }
                    artist = label("", 13f, 0xB3FFFFFF.toInt()).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
                    addView(title); addView(artist)
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }, full(10))
            // Samme knapper som musikklinjen på bilskjermen: rund spill-knapp i coverets farge
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
                addView(ctrl(R.drawable.ic_prev, "prev", 48))
                playBtn = ctrl(R.drawable.ic_play, "toggle", 60)
                tints += { l -> playBtn.background = rounded(l.accent, 30); playBtn.setColorFilter(l.onAccent) }
                addView(playBtn, LinearLayout.LayoutParams(60.dp, 60.dp).apply { leftMargin = 18.dp; rightMargin = 18.dp })
                addView(ctrl(R.drawable.ic_next, "next", 48))
            }, full(14))
        }

        card {
            heading("Send a route to the car", "Navigation in Google Maps on the phone shows on the car screen by itself. " +
                "You can also tap Share on a place in Google Maps and choose «Send to car».")
            val dest = EditText(context).apply {
                hint = "Address or place"; setHintTextColor(0x99FFFFFF.toInt()); setTextColor(C.TEXT)
                background = rounded(0x1FFFFFFF, 14); setPadding(14.dp, 12.dp, 14.dp, 12.dp); isSingleLine = true
            }
            addView(dest, full(10))
            addView(primary("Start navigation in the car") {
                val q = dest.text.toString().trim()
                if (q.isEmpty()) return@primary
                if (Hub.send(JSONObject().put("t", "nav").put("q", q))) toast("Sent to the car") else toast("Not connected")
            }, full(10))
        }
    }

    // ---------------------------------------------------------------- Car

    private fun car() = page("Car") {
        card {
            heading("Share with the car")
            switch("Music", "What's playing, the cover, the controls and the sound", prefs().getBoolean("shareMusic", true)) { c ->
                prefs().edit().putBoolean("shareMusic", c).apply()
                Hub.shareMusic.value = c
                AppLog.i("music", if (c) "sharing the phone's music with the car" else "not sharing the phone's music with the car")
            }
            phoneSwitch = switch("Calls and messages", "Who is calling, answer and hang up, contacts, favourites, recent calls and messages (also from chat apps), and your appointments and shift for the calendar. " +
                "Kept encrypted on the car screen. Turn it on while connected to the car: only that screen gets them.", PhoneShare.on(this@SenderActivity)) { c ->
                if (c == PhoneShare.on(this@SenderActivity)) return@switch
                if (c) phonePerms.launch(PhoneShare.perms) else PhoneShare.disallow(this@SenderActivity)
            }
        }
        card {
            heading("Sound over Wi-Fi", "Plays the phone's sound on the car screen. Android asks for permission each time.")
            audioBtn = primary("Play the sound on the screen") { toggleAudio() }
            addView(audioBtn, full(10))
            muteSwitch = switch("Mute the phone meanwhile", null, prefs().getBoolean("mute", true)) { c -> prefs().edit().putBoolean("mute", c).apply() }
            switch("Ask at automatic start", "When CarLink starts by itself: shows a notification you can tap to start the sound",
                prefs().getBoolean("audioReminder", false)) { c -> prefs().edit().putBoolean("audioReminder", c).apply() }
        }
    }

    private fun updatePhoneSwitch() { phoneSwitch.isChecked = PhoneShare.on(this) }

    // ---------------------------------------------------------------- Reports

    private fun reports() = page("Reports") {
        card {
            heading("From the car", "In the car: Settings → Updates → «Send log to Claude», or the report in CarLink Diagnose.")
            carReportTv = label("", 15f, 0xB3FFFFFF.toInt()).apply { setPadding(0, 4.dp, 0, 0) }
            addView(carReportTv)
            joyBtn = primary("Share the car's report") { runCatching { startActivity(JoyLog.shareIntent(this@SenderActivity)) } }
            addView(joyBtn, full(12))
        }
        card {
            heading("From the phone")
            addView(label("The phone's own log. Only needed if you are asked for it.", 15f, 0xB3FFFFFF.toInt()).apply { setPadding(0, 4.dp, 0, 0) })
            addView(second("Share the phone's log") {
                // Flere dagers logg leses fra fil i bakgrunnen, så knappen ikke henger
                Thread {
                    runCatching { JoyLog.received(this@SenderActivity, "CarLink-phone-log.txt", AppLog.dumpAll(2_500_000)) }
                    runOnUiThread { runCatching { startActivity(JoyLog.sharePhone(this@SenderActivity)) } }
                }.start()
            }, full(12))
        }
    }

    private fun updateReports() {
        val info = JoyLog.latestInfo(this)
        carReportTv.text = info ?: "No report from the car yet"
        joyBtn.visibility = if (info != null) View.VISIBLE else View.GONE
    }

    // ---------------------------------------------------------------- Setup

    private fun setup() = page("Setup") {
        card {
            heading("Permissions", "Samsung: also choose «Unrestricted» under Settings → Apps → CarLink Sender → Battery.")
            permList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            addView(permList, full(4))
        }
        card {
            heading("Automatic start", "CarLink starts when the phone connects to one of the devices you choose, for example the car's own " +
                "Bluetooth. It stops 2 minutes after Bluetooth is gone.")
            switch("Start by itself", null, autoOn()) { c ->
                prefs().edit().putBoolean("auto", c).apply()
                updateSetup()
                if (c) { BtTrigger.checkNow(this@SenderActivity); guide.next() }
            }
            triggerList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            addView(triggerList, full(4))
        }
        card {
            heading("Connection", "Normally nothing to change here: the car screen finds the phone by itself on the phone's hotspot.")
            addView(label("Bluetooth to the car screen", 15f, C.TEXT).apply { setPadding(0, 10.dp, 0, 6.dp) })
            spinner = Spinner(context).apply { background = rounded(0x1FFFFFFF, 14); setPadding(8.dp, 8.dp, 8.dp, 8.dp) }
            addView(spinner, full(0))
            addView(second("Bluetooth settings") { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }, full(10))
            hotspotSwitch = switch("Direct Wi-Fi from the phone", "Only if you don't use the phone's hotspot. The screen then gets no internet.",
                prefs().getBoolean("hotspot", false)) { }
        }
        card {
            heading("Hotspot faster (Samsung)", "CarLink shows a silent notification when the car's Bluetooth connects, and Samsung's Modes and Routines " +
                "turns the hotspot on from it – sooner than from «Bluetooth connected». Make two routines:\n" +
                "1. If: Notification received → CarLink Sender → keyword «${HotspotSignal.ON}». Then: Mobile Hotspot on, Wi-Fi off.\n" +
                "2. If: Notification received → CarLink Sender → keyword «${HotspotSignal.OFF}». Then: Mobile Hotspot off, Wi-Fi on.\n" +
                "The hotspot stays on for 1.5 minutes after the car is switched off, so it is ready after a short stop.\n" +
                "Turn off the old Bluetooth routine. Try them with the buttons below.")
            switch("Tell the routine when the car comes and goes", null, HotspotSignal.enabled(this@SenderActivity)) { c ->
                prefs().edit().putBoolean(HotspotSignal.PREF, c).apply()
            }
            addView(second("Try: hotspot on") { HotspotSignal.send(this@SenderActivity, true, "tried from the app") }, full(8))
            addView(second("Try: hotspot off") { HotspotSignal.send(this@SenderActivity, false, "tried from the app") }, full(8))
        }
        card {
            heading("Updates")
            versionTv = label("", 14f, 0xB3FFFFFF.toInt()).apply { setPadding(0, 4.dp, 0, 0) }
            addView(versionTv)
            addView(second("Check for updates") { lifecycleScope.launch { Updater.check(this@SenderActivity) } }, full(12))
            // «Version line» er tatt bort: 2.x er lagt ned (eier, 21. desember 2026)
        }
    }

    /** Det som mangler i oppsettet: beskjed + hva knappen gjør. Tom = alt er klart. */
    private fun missing(): List<Pair<String, () -> Unit>> = buildList {
        if (!basicPermsOk()) add("CarLink needs a few permissions" to { askBasicPerms() })
        if (!MediaListener.isEnabled(this@SenderActivity)) add("Allow access to music and navigation" to { SetupGuide.openNotificationAccess(this@SenderActivity) })
        if (!batteryOk()) add("Allow CarLink to run in the background" to { askBattery() })
        if (autoOn() && !bgLocOk()) add("Allow location all the time, for the map when CarLink starts by itself" to { askBgLoc() })
    }

    private fun updateSetup() {
        val m = missing()
        fixCard.visibility = if (m.isEmpty()) View.GONE else View.VISIBLE
        m.firstOrNull()?.let { fixText.text = it.first }
        permList.removeAllViews()
        if (m.isEmpty()) permList.addView(label("✓ Everything is set up", 16f, C.OK, true).apply { setPadding(0, 6.dp, 0, 2.dp) })
        m.forEach { (text, go) -> permList.addView(pill(text, C.WARN) { go() }, full(8)) }
    }

    private fun autoOn() = prefs().getBoolean("auto", false)
    private fun basicPermsOk() = Perms.missing(this, Perms.forRole(true)).isEmpty()
    private fun askBasicPerms() = permLauncher.launch(Perms.missing(this, Perms.forRole(true)).toTypedArray())
    private fun bgLocOk() = Perms.has(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION)

    private fun askBgLoc() {
        if (bgLocOk()) return
        if (!Perms.has(this, Manifest.permission.ACCESS_FINE_LOCATION)) {
            permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)); return
        }
        // Android sender brukeren til innstillingene: velg «Tillat hele tiden»
        bgLocLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    }

    @SuppressLint("MissingPermission")
    private fun loadDevices() {
        devices = try {
            getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices
                ?.map { (it.name ?: it.address) to it.address }?.sortedBy { it.first } ?: emptyList()
        } catch (_: SecurityException) { emptyList() }
        // Første valg: ingen Bluetooth til skjermen – den finner telefonen via hotspot/Wi-Fi
        val names = listOf("None – the screen finds the phone") + devices.map { it.first }
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
        val last = prefs().getString("btAddr", null)
        spinner.setSelection(devices.indexOfFirst { it.second == last } + 1)
        spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: android.widget.AdapterView<*>?, v: View?, pos: Int, id: Long) {
                prefs().edit().putString("btAddr", devices.getOrNull(pos - 1)?.second ?: "").apply()
            }
            override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
        }

        // Utløsere: flere enheter kan velges. De valgte står først.
        triggerList.removeAllViews()
        val chosen = BtTrigger.triggers(this).toMutableSet()
        if (devices.isEmpty()) triggerList.addView(label("No paired Bluetooth devices yet", 14f, 0xB3FFFFFF.toInt()).apply { setPadding(0, 8.dp, 0, 8.dp) })
        for ((name, addr) in devices.sortedBy { it.second !in chosen }) {
            triggerList.addView(CheckBox(this).apply {
                text = name; setTextColor(C.TEXT); textSize = 15f
                buttonTintList = ColorStateList.valueOf(look.accent)
                isChecked = addr in chosen
                setOnCheckedChangeListener { _, c ->
                    if (c) chosen += addr else chosen -= addr
                    prefs().edit().putStringSet("triggers", HashSet(chosen)).apply()
                }
            })
        }
    }

    // ---------------------------------------------------------------- handlinger

    private fun connect() {
        val i = spinner.selectedItemPosition - 1   // 0 = ingen Bluetooth til skjermen
        val miss = Perms.missing(this, Perms.forRole(true))
        if (miss.isNotEmpty()) { permLauncher.launch(miss.toTypedArray()); return }
        if (!MediaListener.isEnabled(this)) toast("Tip: allow notification access to share music")
        val addr = devices.getOrNull(i)?.second
        prefs().edit().putString("btAddr", addr ?: "").putBoolean("hotspot", hotspotSwitch.isChecked).apply()
        LinkService.startSender(this, addr, hotspotSwitch.isChecked)
    }

    private fun batteryOk() = getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    @SuppressLint("BatteryLife")
    private fun askBattery() {
        if (batteryOk()) {
            // Allerede tillatt: åpne appens innstillinger (Samsung: Batteri → Ubegrenset)
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")))
            return
        }
        runCatching {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:$packageName")))
        }.onFailure { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }

    private fun toggleAudio() {
        if (Hub.audioStreaming.value) { LinkService.stopAudio(this); return }
        if (!Hub.connected.value) { toast("Connect to the car first"); return }
        if (!Perms.has(this, Manifest.permission.RECORD_AUDIO)) { micLauncher.launch(Manifest.permission.RECORD_AUDIO); return }
        askProjection()
    }

    private fun askProjection() {
        val mpm = getSystemService(MediaProjectionManager::class.java)
        val i = if (Build.VERSION.SDK_INT >= 34) {
            mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else mpm.createScreenCaptureIntent()
        projLauncher.launch(i)
    }

    /** Simuleringen: et liksom-cover, så fargene kan ses på bildene. */
    private var demoLook = false
    private fun showDemoLook() {
        demoLook = true
        val b = android.graphics.Bitmap.createBitmap(256, 256, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF2B0A3D.toInt(), 0xFF155E75.toInt(), 0xFF4ECCB4.toInt())).apply { setBounds(0, 0, 256, 256); draw(android.graphics.Canvas(b)) }
        renderMedia(Hub.Media(title = "Night Drive", artist = "Northern Lights Express", playing = true, art = b, artId = 1, app = "YouTube Music"))
    }

    private fun renderMedia(m: Hub.Media?) {
        if (m == null) {
            title.text = "Nothing playing"; artist.text = ""; sourceTv.text = "MUSIC"
            cover.setImageDrawable(null); playBtn.setImageResource(R.drawable.ic_play)
            if (lastArt != null) { lastArt = null; applyLook(Look.DEFAULT) }
            return
        }
        title.text = m.title.ifBlank { "Unknown title" }
        artist.text = m.artist
        sourceTv.text = m.app.uppercase().ifBlank { "MUSIC" }
        cover.setImageBitmap(m.art)
        playBtn.setImageResource(if (m.playing) R.drawable.ic_pause else R.drawable.ic_play)
        if (m.art !== lastArt) { lastArt = m.art; applyLook(m.art?.let { Look.from(it) } ?: Look.DEFAULT) }
    }

    /** Ta i bruk farger (og bakgrunn) fra coveret. */
    private fun applyLook(l: Look) {
        look = l
        backdrop.set(lastArt, l)
        tints.forEach { it(l) }
        audioBtn.background = rounded(if (Hub.audioStreaming.value) C.WARN else l.accent, 22)
        show(tab)
    }

    // ---------------------------------------------------------------- byggeklosser

    private fun page(name: String, fill: LinearLayout.() -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(18.dp, 18.dp, 18.dp, 28.dp)
        addView(label(name, 26f, C.TEXT, true).apply { setPadding(4.dp, 0, 0, 14.dp) })
        fill()
    }

    private fun LinearLayout.card(fill: LinearLayout.() -> Unit): LinearLayout {
        val c = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; background = rounded(0x1AFFFFFF, 18, 0x29FFFFFF); setPadding(18.dp, 16.dp, 18.dp, 16.dp)
            fill()
        }
        addView(c, full(0, 14))
        return c
    }

    /** Overskrift i et kort. Med [help]: et lite «i» til høyre som viser forklaringen. */
    private fun LinearLayout.heading(text: String, help: String? = null) {
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(label(text, 17f, C.TEXT, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            if (help != null) addView(infoDot())
        })
        if (help != null) addHelp(getChildAt(childCount - 1) as LinearLayout, help)
    }

    private fun infoDot() = label("i", 13f, C.SUB, true).apply {
        gravity = Gravity.CENTER; background = rounded(0x1FFFFFFF, 13); contentDescription = "More information"
        layoutParams = LinearLayout.LayoutParams(26.dp, 26.dp).apply { leftMargin = 10.dp }
    }

    /** Forklaringen under en rad: skjult til du trykker på raden (eller på «i»). */
    private fun LinearLayout.addHelp(row: LinearLayout, help: String) {
        val h = label(help, 14f, 0xB3FFFFFF.toInt()).apply { visibility = View.GONE; setPadding(0, 6.dp, 0, 2.dp) }
        addView(h)
        row.isClickable = true
        row.setOnClickListener { h.visibility = if (h.visibility == View.GONE) View.VISIBLE else View.GONE }
    }

    /** En rad med navn og bryter. Forklaringen ([help]) vises når du trykker på navnet. */
    private fun LinearLayout.switch(text: String, help: String?, on: Boolean, change: (Boolean) -> Unit): SwitchCompat {
        val sw = SwitchCompat(context).apply {
            isChecked = on
            thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt()))
            tints += { l -> trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(l.accent, 0x66FFFFFF)) }
            setOnCheckedChangeListener { _, c -> change(c) }
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = 52.dp
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(label(text, 16f, C.TEXT), LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0f))
                if (help != null) addView(infoDot())
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(sw)
        }
        addView(row)
        if (help != null) addHelp(row, help) else row.setOnClickListener { sw.toggle() }
        return sw
    }

    private fun ctrl(icon: Int, action: String, size: Int) = ImageButton(this).apply {
        setImageResource(icon); setColorFilter(0xFFFFFFFF.toInt()); background = null
        scaleType = ImageView.ScaleType.FIT_CENTER
        val p = (size * 0.26f).toInt().dp; setPadding(p, p, p, p)
        layoutParams = LinearLayout.LayoutParams(size.dp, size.dp)
        setOnClickListener { MediaListener.control(action) }
    }

    /** Hovedknapp i coverets farge, og vanlig knapp i glass. */
    private fun primary(text: String, click: () -> Unit) = pill(text, look.accent, click).apply {
        tints += { l -> background = rounded(l.accent, 22); setTextColor(l.onAccent) }
    }
    private fun second(text: String, click: () -> Unit) = pill(text, 0x1FFFFFFF, click)

    private fun full(top: Int = 0, bottom: Int = 0) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = top.dp; bottomMargin = bottom.dp }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}

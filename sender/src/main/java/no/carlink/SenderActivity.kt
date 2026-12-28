package no.carlink

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Telefonsiden, i fire faner: Home (status, musikk, rute), Sharing (hva som deles med bilen), Logs og Settings (med fem undersider).
 * Her ligger det appen gjør: spørsmålene til Android, tjenesten og hvilken side som vises. Hvordan sidene ser ut, står i *Page.kt.
 */
class SenderActivity : PhoneActivity() {
    private lateinit var sky: Sky
    private lateinit var content: FrameLayout
    private lateinit var tabs: TabBar

    /** Sidene som er laget. De lages første gang de vises. */
    private val pages = HashMap<Any, Page>()
    private var tab = Tab.HOME
    private var sub: Sub? = null
    private var typing = false

    private var accent = Accent.TURQUOISE
    private var art: android.graphics.Bitmap? = null
    private var media: Hub.Media? = null

    override var missing: List<Missing> = emptyList(); private set
    override var devices: List<PhoneAppRules.Device> = emptyList(); private set
    override var direct = false
    override var car: PhoneAppRules.Device? = null; private set
    /** Lista er lest siden Settings sist var fremme: valget lagres når Settings vises. Se [saveCar]. */
    private var carUnsaved = false

    private val bgLocLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { updateSetup(); guide.next() }
    private val projLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val d = r.data
        if (r.resultCode == RESULT_OK && d != null) LinkService.startAudio(this, r.resultCode, d, prefs().getBoolean("mute", true))
        else toast("Audio streaming cancelled")
    }
    private val micLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) askProjection() else toast("CarLink needs audio capture permission to stream the music")
    }
    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { loadDevices(); updateSetup(); guide.next() }
    private val phonePerms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (!PhoneShare.allow(this)) android.widget.Toast.makeText(this, "Connect to the car screen first, then turn it on again", android.widget.Toast.LENGTH_LONG).show()
        changed()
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
    private val guide = SetupGuide(this) { s, yes, no -> Ask.question(this, s, yes, no) }

    /** Tilbake på en underside går til Settings. Ellers gjør Android som før. */
    private val back = object : OnBackPressedCallback(false) { override fun handleOnBackPressed() = open(null) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLog.init(this)
        Updater.apkName = "CarLink-Sender-telefon.apk"
        direct = prefs().getBoolean("hotspot", false)

        // Bakgrunnen går helt ut til kantene, bak statuslinjen – som på bilskjermen
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION") run { window.statusBarColor = 0; window.navigationBarColor = 0 }
        sky = Sky(this); content = FrameLayout(this); tabs = TabBar(this) { show(it) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(content, LinearLayout.LayoutParams(MATCH, 0, 1f)); addView(tabs, LinearLayout.LayoutParams(MATCH, 68.dp))
        }
        // Nyere Android tegner appen under statuslinjen og navigasjonen: hold innholdet unna dem (og tastaturet)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, i ->
            val b = i.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            typing(i.isVisible(WindowInsetsCompat.Type.ime()))
            WindowInsetsCompat.CONSUMED
        }
        // Bakgrunnen har fokus, ikke feltet: ellers står markøren og blinker fra appen åpnes
        setContentView(FrameLayout(this).apply { isFocusableInTouchMode = true; addView(sky, FrameLayout.LayoutParams(MATCH, MATCH)); addView(root, FrameLayout.LayoutParams(MATCH, MATCH)) })
        onBackPressedDispatcher.addCallback(this, back)
        // Snus telefonen, gjelder siden du sto på, ikke den appen ble åpnet med
        if (savedInstanceState != null) { tab = Tab.entries[savedInstanceState.getInt("tab").coerceIn(0, 3)]; sub = Sub.entries.getOrNull(savedInstanceState.getInt("sub", -1)) }
        else tab = Tab.entries[(intent?.getIntExtra("tab", -1) ?: -1).coerceIn(0, 3)]
        render()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { combine(Hub.status, ConnTimeline.last, Hub.connected, LinkService.senderOn) { _, _, _, _ -> }.collect { changed() } }
                launch { Hub.localMedia.collect { if (!demoLook) renderMedia(it) } }
                launch { combine(Updater.available, Updater.status) { _, _ -> }.collect { changed() } }
                launch { Hub.audioStreaming.collect { changed() } }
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
        if (intent?.getBooleanExtra("carlink_audio", false) == true) toggleSound()
        if (intent?.getBooleanExtra("carlink_update", false) == true) update()
        if (intent?.getBooleanExtra("autoconnect", false) == true) connect()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getIntExtra("tab", -1).takeIf { it >= 0 }?.let { show(it) }
        if (intent.getBooleanExtra("carlink_audio", false)) toggleSound()
        if (intent.getBooleanExtra("carlink_update", false)) update()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("tab", tab.ordinal); out.putInt("sub", sub?.ordinal ?: -1)
    }

    override fun onResume() {
        super.onResume()
        if (PhoneShare.on(this) && !Perms.has(this, Manifest.permission.READ_SMS) && !prefs().getBoolean("askedSms", false)) {
            prefs().edit().putBoolean("askedSms", true).apply()
            smsPerm.launch(Manifest.permission.READ_SMS)
        } else if (PhoneShare.on(this) && !Perms.has(this, Manifest.permission.READ_CALENDAR) && !prefs().getBoolean("askedCalendar", false)) {
            prefs().edit().putBoolean("askedCalendar", true).apply()
            calendarPerm.launch(Manifest.permission.READ_CALENDAR)
        }
        loadDevices()
        updateSetup()
        BtTrigger.checkNow(this)
        guide.next()
        if (Updater.autoCheck(this)) lifecycleScope.launch { Updater.check(this@SenderActivity, 3 * 3_600_000L, notify = true) }
    }

    // ---------------------------------------------------------------- hvilken side som vises

    private fun show(i: Int) { tab = Tab.entries[i.coerceIn(0, 3)]; sub = null; render() }
    override fun open(sub: Sub?) { tab = Tab.SETTINGS; this.sub = sub; render() }

    private fun page(): Page = pages.getOrPut(sub ?: tab) {
        when (sub) {
            Sub.PERMISSIONS -> PermissionsPage(this); Sub.START -> StartPage(this); Sub.HOTSPOT -> HotspotPage(this)
            Sub.CONNECTION -> ConnectionPage(this); Sub.UPDATES -> UpdatesPage(this)
            null -> when (tab) { Tab.HOME -> HomePage(this); Tab.SHARING -> SharingPage(this); Tab.LOGS -> LogsPage(this); Tab.SETTINGS -> SettingsPage(this) }
        }.also { p ->
            p.tint(accent); (p as? HomePage)?.media(media)
            content.addView(ScrollView(this).apply {
                isVerticalScrollBarEnabled = false; isFillViewport = true; isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(40.dp); addView(p.view)
            }, FrameLayout.LayoutParams(MATCH, MATCH))
        }
    }

    private fun render() {
        val p = page(); val now = p.view.parent as ScrollView
        back.isEnabled = sub != null
        p.refresh()
        for (i in 0 until content.childCount) content.getChildAt(i).let { it.shown(it === now) }
        if (sub != null && !now.isShown) now.scrollTo(0, 0)
        tabs.select(tab.ordinal); sky.set(p.sky)
        saveCar()
        // Tastaturet bort når du bytter side
        currentFocus?.takeIf { !it.isShown }?.let { f ->
            f.clearFocus()
            getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(f.windowToken, 0)
        }
    }

    /** Noe er endret: vis det på siden som er fremme. De andre leser det som gjelder når de vises igjen. */
    override fun changed() { val p = page(); p.refresh(); sky.set(p.sky) }

    private fun typing(on: Boolean) {
        if (on == typing) return
        typing = on
        tabs.shown(!on); page().typing(on)
    }

    // ---------------------------------------------------------------- oppsettet

    /** Det som mangler i oppsettet, og hva knappen gjør. Tom = alt er klart. */
    private fun findMissing(): List<Missing> = buildList {
        if (!basicPermsOk()) add(Missing(Need.BASIC) { askBasicPerms() })
        if (!MediaListener.isEnabled(this@SenderActivity)) add(Missing(Need.NOTIF) { SetupGuide.openNotificationAccess(this@SenderActivity) })
        if (!batteryOk()) add(Missing(Need.BATTERY) { askBattery() })
        if (autoOn() && !bgLocOk()) add(Missing(Need.PLACE) { askBgLoc() })
    }
    private fun updateSetup() { missing = findMissing(); changed() }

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

    override fun automatic(on: Boolean) {
        prefs().edit().putBoolean("auto", on).apply()
        updateSetup()
        if (on) { BtTrigger.checkNow(this); guide.next() }
    }

    @SuppressLint("MissingPermission")
    private fun loadDevices() {
        devices = try {
            getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices
                ?.map { PhoneAppRules.Device(it.name ?: it.address, it.address) }?.sortedBy { it.name } ?: emptyList()
        } catch (_: SecurityException) { emptyList() }
        val last = prefs().getString("btAddr", null)
        car = devices.firstOrNull { it.address == last }
        carUnsaved = true
        saveCar()
    }

    /**
     * Valget slik lista viser det, lagres når Settings er fremme etter at lista er lest – også «None» når Bluetooth er av (som før 2.63; eier
     * 28. desember 2026: «funksjonelt skal det ikke være noen forskjell»). Etter det som pågår nå, så [BtTrigger.checkNow] i onResume rekker å
     * lese det som var lagret.
     */
    private fun saveCar() {
        if (carUnsaved && tab == Tab.SETTINGS) content.post {
            if (carUnsaved && tab == Tab.SETTINGS) { carUnsaved = false; prefs().edit().putString("btAddr", car?.address ?: "").apply() }
        }
    }

    override fun pickCar(d: PhoneAppRules.Device?) {
        car = d
        prefs().edit().putString("btAddr", d?.address ?: "").apply()
        changed()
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

    // ---------------------------------------------------------------- handlinger

    /** Bruker valgene slik de står, også når Settings aldri er åpnet. «Direct Wi-Fi» lagres her, ikke når bryteren trykkes. */
    override fun connect() {
        val miss = Perms.missing(this, Perms.forRole(true))
        if (miss.isNotEmpty()) { permLauncher.launch(miss.toTypedArray()); return }
        if (!MediaListener.isEnabled(this)) toast("Tip: allow notification access to share music")
        val addr = car?.address
        prefs().edit().putString("btAddr", addr ?: "").putBoolean("hotspot", direct).apply()
        LinkService.startSender(this, addr, direct)
    }
    override fun disconnect() = LinkService.stop(this)

    override fun update() { lifecycleScope.launch { Updater.install(this@SenderActivity) } }
    override fun checkForUpdates() { lifecycleScope.launch { Updater.check(this@SenderActivity) } }

    override fun shareCalls(on: Boolean) {
        if (on == PhoneShare.on(this)) return
        if (on) phonePerms.launch(PhoneShare.perms) else PhoneShare.disallow(this)
    }

    override fun toggleSound() {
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

    // ---------------------------------------------------------------- musikken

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
        media = m
        (pages[Tab.HOME] as? HomePage)?.media(m)
        if (m?.art === art) return
        art = m?.art
        accent = art?.let { Accent.from(it) } ?: Accent.TURQUOISE
        pages.values.forEach { it.tint(accent) }
        tabs.tint(accent)
    }
}

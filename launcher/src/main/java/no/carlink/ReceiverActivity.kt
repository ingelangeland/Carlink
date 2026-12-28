package no.carlink

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import no.carlink.launcher.R

/**
 * Skjermsiden – hjemmeskjermen i bilen.
 * Venstre: meny-skinne. Høyre: 1–2 paneler (musikk / apper) med justerbar fordeling.
 */
class ReceiverActivity : AppCompatActivity() {
    companion object {
        /** CarLink når den er fremme på skjermen (ellers null). */
        @Volatile var front: ReceiverActivity? = null; private set
        /** Hjemmeskjermen, til å ta bilde av den (se JoyMouseService.openHidden). */
        /** Visningen kartsiden sto i. */
        const val MAP_SHOWN = "mapShown"
        /**
         * Åpner CarLink. Finnes skjermen, hentes den samme fram. Finnes den ikke, må den startes som Hjem: startes den ved navn, regner Android den ikke
         * som hjemskjermen og lager en kopi til ved neste trykk på Hjem (oppgave 242 og 243, 27. desember 2026).
         */
        fun intent(ctx: android.content.Context): Intent =
            if (shown?.get()?.let { !it.isFinishing && !it.isDestroyed } == true) Intent(ctx, ReceiverActivity::class.java)
            else Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(ctx.packageName).putExtra(OWN, true)
        private const val OWN = "carlink_own"
        /** CarLinks skjerm finnes ikke da bilen slås av: gjør klart det som skal vises når den lages igjen. */
        fun prepareStart(ctx: android.content.Context) {
            RouteStart.carOff(ctx)
            val v = AtStart.read(ctx.prefs().getString(AT_START, null))
            ctx.prefs().edit().putString("mode", if (v == null) "home" else "map").apply { if (v != null) putString(MAP_SHOWN, v.name) }.apply()
        }
        /** Det som sto framme ([AtStart]). */
        const val AT_START = "atStart"
        @Volatile var shown: java.lang.ref.WeakReference<ReceiverActivity>? = null
        /** Utseendet ble byttet i Settings: åpne samme side når skjermen er bygget på nytt. */
        private var backToLook = false
    }


    private lateinit var split: SplitLayout
    private lateinit var home: HomeView
    private lateinit var drawer: AppDrawer
    private lateinit var recents: RecentsPanel
    private lateinit var phonePanel: PhonePanel
    /** Kalenderen finnes bare mens den vises. */
    private var calendar: CalendarPanel? = null
    private lateinit var content: CoverableFrame
    private lateinit var stack: FrameLayout
    /** Musikksiden (med Google Maps ved siden av). Finnes bare mens den vises. */
    private var page: MusicPage? = null
    private var started = false
    private val onlyMusic get() = panes.size == 1 && panes[0] == PaneType.MUSIC

    /** Kartsiden ble åpnet for kartets skyld, ikke fra coveret: kommer kartet ikke i gang, åpnes vanlig Google Maps. */
    private var mapAsked = false

    /** Kartsiden fram (Maps-knappen, et sted fra telefonen, appen som sto der før). Ryggekameraet dekkes aldri: da venter det. */
    fun openMap(link: Boolean): Boolean {
        if (!::home.isInitialized) return false
        val go = {
            drawer.close(immediate = true); recents.close(immediate = true); settings.close(immediate = true); phonePanel.close(immediate = true); calendar?.close(immediate = true)
            showMap(MapDoor.view(page?.view, link), asked = true)
            if (!Hub.parked.value) page?.carOn()
            if (link) page?.openLink()
        }
        if (Reversing.known) Reversing.whenNot("the map page", { !isFinishing }, go) else go()
        return true
    }
    /** Etter en stopp midt i navigasjonen ([RouteStart], som har sjekket at det ikke rygges). Kommer kartet ikke i gang, er vanlig Maps ikke reserven. */
    fun openMapAfterStart(): Boolean {
        if (!::home.isInitialized || isFinishing || Hub.parked.value) return false
        val failed = MapLink.failedAt?.let { android.os.SystemClock.elapsedRealtime() - it }
        if (!MapDoor.page(MapFieldView.supported(this), failed)) return false
        showMap(MapDoor.view(page?.view, false)); page?.carOn()
        return true
    }
    /** [asked]: eieren ba om kartet nå. Ellers er det visningen som sto der før: da er vanlig Maps aldri reserven. */
    private fun showMap(v: MusicView, asked: Boolean = false) {
        if (split.childCount > 0) { lastWeights = split.weights.copyOf(); split.removeAllViews() }
        split.visibility = View.GONE; rail.visibility = View.GONE; home.visibility = View.GONE
        mapAsked = asked
        openPage(v); page?.go(v)
        prefs().edit().putString("mode", "map").putString(MAP_SHOWN, v.name).apply()
        logUi()
    }

    private fun openPage(start: MusicView? = null) {
        if (page != null) return
        var made: MusicPage? = null
        val p = MusicPage(this, start, { showHome(); AppLog.i("ui", "Google Maps was left → home screen") }, {
            // Under oppbyggingen er siden ikke satt ennå: da er det denne
            val current = page == null && made == null || page === made
            val l = MapLink.linkForField; if (current) MapLink.linkForField = null
            if (MapDoor.normalInstead(mapAsked, started, current)) {
                AppLog.w("map", "the map page did not start the map – normal Google Maps instead")
                Launch.normal(this, l)
            }
        }, { v -> if (prefs().getString("mode", "") == "map") prefs().edit().putString(MAP_SHOWN, v.name).apply(); mapBars(); logUi() })
        page = p; made = p; mapBars()
        if (Hub.parked.value) p.carOff()
        stack.addView(p, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        // Rett etter en ny start av CarLink: hjemmeskjermen, musa og telefonen først, så kartet
        if (android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime() > 10_000) p.visible(started)
        else p.postDelayed({ if (page === p) p.visible(started) }, 4000)
    }
    private fun closePage() { page?.let { page = null; mapAsked = false; it.end(); stack.removeView(it); mapBars() } }

    /** Visningen på kartsiden, null når den ikke er åpen. */
    val pageShows get() = page?.view
    /** Det som vises ved bilstart, til loggen. */
    val startShows get() = page?.let { "the map page ${it.view}" } ?: "the home screen"

    /** Bilen slås av: kartet og hjelperen bort med en gang, og det som skal vises ved neste start, gjøres klart bak skjermspareren. */
    fun carOff() { RouteStart.carOff(this); page?.carOff(); if (::home.isInitialized) atStart("car off") }

    /** Kartvisningen som sto framme da bilen ble slått av, ellers hjemmeskjermen ([AtStart]). Kartet starter først når bilen er på. */
    private fun atStart(why: String) {
        val v = AtStart.read(prefs().getString(AT_START, null))
        if (v != null && page?.view == v && prefs().getString("mode", "") == "map") { page?.carOff(); return }
        if (v == null) {
            if (home.visibility == View.VISIBLE && page == null) return
            drawer.close(immediate = true); recents.close(immediate = true); settings.close(immediate = true); phonePanel.close(immediate = true); calendar?.close(immediate = true)
            showHome()
        } else { showMap(v); page?.carOff() }
        AppLog.i("app", "$why – next at the car start: $startShows")
    }
    fun carOn() {
        page?.carOn()
        RouteStart.carOn(this)
        // Etter avgjørelsen ved starten, og ikke over bilens startbilde
        val wait = (Hub.introUntil - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0)
        window.decorView.postDelayed({ openPlace(place.due(carIsOff(), android.os.SystemClock.elapsedRealtime())) }, wait)
    }

    /** Steder fra telefonen ([PhonePlace]). Første del: en lenke fra «Del», ellers en adresse. Selve stedet skrives aldri til loggen. */
    private val place = PhonePlace<Pair<Boolean, String>>()
    private fun carIsOff() = Hub.parked.value || JoyMouseService.instance?.startPending() == true
    private fun placeCame(link: Boolean, text: String) {
        if (text.isBlank()) return
        RouteStart.newPlace(this)
        linkSearch?.stop(); linkSearch = null       // et nyere sted gjelder
        // En kort lenke følges med en gang den kommer, også når bilen er av: da er telefonen og nettet der
        if (link && MapShareLink.short(text)) findRoute(text) else keepOrOpen(link to text)
    }
    private var linkSearch: ShareLinkResolver.Search? = null
    /** Google Maps må få den egentlige adressen, ellers åpner Googles tjenester vanlig Maps over CarLink. */
    private fun findRoute(text: String) {
        fun say(s: String) = android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_LONG).show()
        linkSearch?.stop()
        linkSearch = ShareLinkResolver.resolve(text, { isDestroyed }, { if (started && !carIsOff() && !Reversing.known) say("Getting the place from the phone…") }) { url, fail ->
            linkSearch = null
            when {
                url != null -> keepOrOpen(true to url)
                carIsOff() -> keepOrOpen(true to text)             // prøves igjen når bilen er på
                else -> {
                    val sorry = { say(if (fail == ShareLinkSearch.Fail.NO_INTERNET) "No internet – the place from the phone could not be opened" else "The place from the phone could not be opened") }
                    // Svaret kan komme 25 s senere: aldri en beskjed over ryggekameraet
                    if (Reversing.known) Reversing.whenNot("the message about the place", { !isDestroyed && linkSearch == null && !Hub.parked.value }, sorry) else sorry()
                }
            }
        }
    }
    private fun keepOrOpen(p: Pair<Boolean, String>) {
        val now = place.came(p, carIsOff(), android.os.SystemClock.elapsedRealtime())
        if (now == null) AppLog.i("map", "a place from the phone while the car is off – kept until the car is on") else openPlace(now)
    }
    /** Ryggekameraet dekkes aldri: stedet venter til bilen er ute av R. Kommer et nytt imens, gjelder det. */
    private fun openPlace(p: Pair<Boolean, String>?) {
        if (p == null || isFinishing) return
        if (p.first && MapShareLink.short(p.second)) { findRoute(p.second); return }
        val open = { if (p.first) Launch.openMapsUrl(this, p.second) else Launch.navigate(this, p.second) }
        latest = p
        if (Reversing.known) Reversing.whenNot("the place from the phone", { !isFinishing && latest === p && !Hub.parked.value }, open) else open()
    }
    private var latest: Pair<Boolean, String>? = null

    /**
     * Tilbake mens Google Maps står på musikksiden. Maps har tastene da, så det som ligger oppå siden, lukkes herfra. true = gjort.
     * Ellers går Tilbake til Maps selv (og til hjemmeskjermen når Maps er forlatt).
     */
    fun backOnMapPage(): Boolean {
        val p = page ?: return false
        if (!p.mapRunning || !started) return false
        if (CarLinkKeyboard.showing) return false
        if (p.listOpen || settings.isOpen || drawer.isOpen || recents.isOpen || phonePanel.isOpen || calendarOpen) { onBackPressedDispatcher.onBackPressed(); return true }
        if (OpenWindows.closeAll() > 0) return true
        p.backSent()
        return false
    }

    private fun openCalendar() {
        if (calendar?.isOpen == true) return
        val t0 = android.os.SystemClock.elapsedRealtime()
        calendar?.let { pointerRoot.removeView(it) }
        val c = CalendarPanel(this, content) { pointerRoot.removeView(it); if (calendar === it) calendar = null }
        calendar = c
        pointerRoot.addView(c, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        c.open()
        AppLog.i("ui", "calendar opened (${android.os.SystemClock.elapsedRealtime() - t0} ms)")
    }
    private val calendarOpen get() = calendar?.isOpen == true

    /** «Skjerm av» uten musetjenesten: svart flate i CarLink, trykk eller tast vekker. */
    private fun blackoutHere() {
        val root = window.decorView as android.view.ViewGroup
        val v = object : android.view.View(this) {
            override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
                if (e.action == android.view.MotionEvent.ACTION_UP) { root.removeView(this); Brightness.blackout(context, false) }
                return true
            }
        }
        v.setBackgroundColor(0xFF000000.toInt())
        root.addView(v, android.view.ViewGroup.LayoutParams(-1, -1))
        Brightness.blackout(this, true)
    }
    private lateinit var settings: SettingsPanel
    private lateinit var rail: View
    private lateinit var pointerRoot: PointerRoot
    private lateinit var statusDot: View
    private lateinit var statusText: TextView
    private val panes = mutableListOf<PaneType>()
    private val countButtons = mutableListOf<TextView>()

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        LinkService.startReceiver(this)
        guide.next()
    }
    private val guide = SetupGuide(this)
    private val homeRole = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { guide.next() }

    private fun isDefaultHome(): Boolean = runCatching {
        if (android.os.Build.VERSION.SDK_INT >= 29)
            getSystemService(android.app.role.RoleManager::class.java).isRoleHeld(android.app.role.RoleManager.ROLE_HOME)
        else packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            ?.activityInfo?.packageName == packageName
    }.getOrDefault(true)

    /** Android's own "use as home screen" prompt (Android 10+), or the home-app settings page on older versions. */
    private fun requestDefaultHome() {
        if (android.os.Build.VERSION.SDK_INT >= 29) runCatching {
            val rm = getSystemService(android.app.role.RoleManager::class.java)
            homeRole.launch(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME)); return
        }
        Launch.start(this, Intent(Settings.ACTION_HOME_SETTINGS))
    }

    private val rehideBars = Runnable { applySystemBars() }

    /** Med kart på siden kan Maps ha fokus, og da gjelder ikke CarLinks andre ønske om å skjule linja (27. desember). Dette flagget gjelder uansett. */
    private fun mapBars() {
        val f = android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN
        val want = page?.view?.hasMap == true && !prefs().getBoolean("showBars", false)
        if (want == (window.attributes.flags and f != 0)) return          // hvert bytte legger ut vinduet på nytt
        if (want) window.addFlags(f) else window.clearFlags(f)
    }

    /** Skjuler status- og navigasjonslinja (valg under Settings → Screen). */
    @Suppress("DEPRECATION")
    private fun applySystemBars() {
        mapBars()
        val show = prefs().getBoolean("showBars", false)
        val c = WindowInsetsControllerCompat(window, window.decorView)
        if (show) {
            c.show(WindowInsetsCompat.Type.systemBars())
            if (android.os.Build.VERSION.SDK_INT < 30) window.decorView.systemUiVisibility = android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            return
        }
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
        if (android.os.Build.VERSION.SDK_INT < 30) {
            // Eldre Android (bilskjermen kjører 9): de klassiske flaggene er mest pålitelige
            window.decorView.systemUiVisibility = (android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                or android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applySystemBars()
    }

    /** Rattknappene (neste/forrige/play/pause) – går til telefonen når den spiller, ellers lokalt. */
    private var lastTab = 0L
    private var tabAccepted = false

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        // Joysticken som mus: bilens Tab/Enter skal ikke flytte markeringen i CarLink
        if (prefs().getBoolean("joyMouse", false) && JoyMouseService.running()) {
            val k = event.keyCode
            val virtualDev = event.device?.isVirtual ?: true
            if (k == android.view.KeyEvent.KEYCODE_TAB ||
                (virtualDev && (k == android.view.KeyEvent.KEYCODE_ENTER || k == android.view.KeyEvent.KEYCODE_DPAD_CENTER))) return true
        }
        // Bilens joystick sender 3–5 «Tab» rett etter hverandre for ett skyv: gjør det til ett steg
        if (event.keyCode == android.view.KeyEvent.KEYCODE_TAB && prefs().getBoolean("joyCollapse", true)) {
            if (event.action == android.view.KeyEvent.ACTION_DOWN) {
                val gap = event.eventTime - lastTab
                lastTab = event.eventTime
                tabAccepted = gap > 200
                if (!tabAccepted) return true
            } else if (!tabAccepted) return true
        }
        val a = MediaKeys.actionFor(event.keyCode)
        if (a != null) {
            if (event.action == android.view.KeyEvent.ACTION_UP) Hub.mediaCommand(a)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    // Med Google Maps på musikksiden har Maps fokus, og CarLink står «på pause» selv om den vises
    override fun onPause() { page?.carlinkFocus(false); if (front === this && page?.mapRunning != true) front = null; super.onPause() }
    override fun onStop() { started = false; page?.visible(false); if (front === this) front = null; super.onStop() }

    override fun onResume() {
        super.onResume()
        JoyMouseService.instance?.pageInFront(packageName)
        front = this
        page?.carlinkFocus(true)
        window.decorView.postDelayed({ SystemFix.healJoystick(this) }, 2500)
        applySystemBars()
        // Neste manglende tillatelse (etter at Androids egne spørsmål er besvart)
        if (Perms.missing(this, Perms.forRole(false)).isEmpty()) guide.next()
        if (::settings.isInitialized) settings.refresh()   // status for tilganger oppdateres når du kommer tilbake
        Perf.step("resume")
    }

    /** Bilenheten bytter dag/natt (ofte med frontlysene): ingen omstart, bare lysstyrken tilpasser seg. */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        DayNight.onSystem(newConfig)
        Brightness.tick(this)
    }

    override fun attachBaseContext(newBase: Context) {
        Perf.step("opening")
        super.attachBaseContext(UiScale.wrap(newBase))
        Perf.step("screen size")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Perf.step("base window")
        AppLog.init(this)
        shown?.get()?.takeIf { it !== this && !it.isDestroyed && !it.isFinishing }?.let { old ->
            AppLog.w("ui", "CarLink was already open in another copy – the old one is closed"); old.closePage(); old.finish()
        }
        shown = java.lang.ref.WeakReference(this)
        OwnPage.root = window.decorView
        Perf.startup("home screen opening")
        SystemFix.apply(this)
        CarIntro.maybeShow(this)
        // Til loggen: hva som vises når noe hakker, og når første bilde er tegnet
        Perf.where = { uiState() }
        Perf.watchFrames(this)
        Perf.reportStart(applicationInfo.sourceDir)
        window.decorView.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                window.decorView.viewTreeObserver.removeOnPreDrawListener(this)
                Perf.step("until measured the first time")
                android.view.Choreographer.getInstance().postFrameCallback { Perf.step("until drawing starts"); Perf.startupFinished("first picture on the screen") }
                return true
            }
        })
        DebugFlags.noVisualizer = intent?.getBooleanExtra("noviz", false) == true
        DebugFlags.noArt = intent?.getBooleanExtra("noart", false) == true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        DayNight.onSystem(resources.configuration)
        // Sjekk dag/natt hvert minutt mens skjermen vises (billig: én liten utregning)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) { Perf.part("light") { DayNight.savePosition(this@ReceiverActivity); Brightness.tick(this@ReceiverActivity) }; kotlinx.coroutines.delay(60_000) }
            }
        }
        // Lydbølger for musikk som spilles på skjermen selv – bare mens CarLink vises
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    kotlinx.coroutines.flow.combine(Hub.connected, Hub.remoteMedia, Hub.localMedia) { c, r, l ->
                        l?.playing == true && !Hub.useRemote(c, r, l)
                    }.collect { Perf.part("sound waves") { LocalViz.update(this@ReceiverActivity, it) } }
                } finally { LocalViz.stop(this@ReceiverActivity) }
            }
        }
        // Look for a new version at start and every 6 hours (a notification appears if there is one)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    if (Updater.autoCheck(this@ReceiverActivity)) Updater.check(this@ReceiverActivity, 6 * 3_600_000L, notify = true)
                    kotlinx.coroutines.delay(6 * 3_600_000L)
                }
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        applySystemBars()
        // Kommer linjene fram (sveip, dialog, annen app), skjules de igjen etter noen sekunder
        @Suppress("DEPRECATION")
        window.decorView.setOnSystemUiVisibilityChangeListener { vis ->
            if (vis and android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION == 0) {
                window.decorView.removeCallbacks(rehideBars)
                window.decorView.postDelayed(rehideBars, 3000)
            }
        }

        Perf.step("preparations")
        // Lag 1: albumcoveret over hele skjermen. Lag 2: meny + innhold (hjem eller delt skjerm).
        val frame = PointerRoot(this).apply { setBackgroundColor(C.BG); refresh() }
        pointerRoot = frame
        // «content» = alt som blir uskarpt bak app-oversikten
        content = CoverableFrame(this)
        frame.addView(content, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        content.addView(Perf.part("background") { ArtBackground(this) }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        // Oppstartsmålingen: hva det koster å måle det som vises (til forskjell fra de skjulte menyene)
        val root = object : LinearLayout(this) {
            override fun onMeasure(w: Int, h: Int) = Perf.part("home measure") { super.onMeasure(w, h) }
        }.apply { orientation = LinearLayout.HORIZONTAL }
        rail = Perf.part("rail") { buildRail() }
        root.addView(rail, LinearLayout.LayoutParams(88.dp, LinearLayout.LayoutParams.MATCH_PARENT))
        stack = FrameLayout(this)
        split = Perf.part("split") { SplitLayout(this) }
        split.onWeightsChanged = { saveState() }
        stack.addView(split, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT).apply {
            setMargins(10.dp, 10.dp, 10.dp, 10.dp)
        })
        val homeActions = object : HomeView.Actions {
            override fun openMaps(from: String) = Launch.maps(this@ReceiverActivity, from)
            override fun openMusic() = setLayout(listOf(PaneType.MUSIC))
            override fun openApps() { drawer.open(); AppLog.i("ui", "app drawer opened") }
            override fun openSplit() {
                if (panes.size < 2) setLayout(listOf(PaneType.MUSIC, PaneType.APPS)) else showSplit()
            }
            override fun openSettings() = showSettings()
            override fun openCalendar() = this@ReceiverActivity.openCalendar()
            override fun openRecents() { recents.open(); AppLog.i("ui", "app switcher opened") }
            override fun openMessages() { phonePanel.show(PhoneCard.Mode.MESSAGES); AppLog.i("ui", "messages opened") }
            override fun openCalls() {
                // Under en samtale med samtalevinduet skjult (Hjem): få det fram igjen i stedet for telefonmenyen (eier, 20. desember 2026)
                if (JoyMouseService.instance?.callWindowBack("phone button") == true) return
                phonePanel.show(PhoneCard.Mode.CALLS); AppLog.i("ui", "calls opened")
            }
            override fun openNotifs() { phonePanel.show(PhoneCard.Mode.NOTIFS); AppLog.i("ui", "notifications opened") }
            override fun screenOff() {
                val svc = JoyMouseService.instance
                if (svc != null) svc.blackout(true) else blackoutHere()
            }
        }
        home = Perf.part("home") { HomeView(this, homeActions) }
        stack.addView(home, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        root.addView(stack, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        content.addView(root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        drawer = Perf.part("app drawer") { AppDrawer(this, content) }
        frame.addView(drawer, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        recents = Perf.part("app switcher") { RecentsPanel(this, content) }
        frame.addView(recents, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        phonePanel = Perf.part("phone menu") { PhonePanel(this, content) }
        frame.addView(phonePanel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        settings = Perf.part("settings") { SettingsPanel(this, content, settingsHost) }
        frame.addView(settings, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        Perf.part("content view") { setContentView(frame) }
        Perf.step("views")
        AppLog.i("look", "look: ${CarLook.themes[CarLook.theme(this)]}, icons ${CarLook.iconTypes[if (CarLook.floatingIcons(this)) 1 else 0]}")
        StartPicture.atActivityStart(this, window.decorView as android.view.ViewGroup)   // ny prosess etter bilstart: bildet før hjemmeskjermen vises

        // Som hjemmeskjerm skal «tilbake» ikke lukke appen.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (calendarOpen) calendar?.close() else if (settings.isOpen) { if (!settings.back()) settings.close() } else if (drawer.isOpen) drawer.close() else if (recents.isOpen) recents.close() else if (phonePanel.isOpen) phonePanel.close()
                else if (page?.back() == true) AppLog.i("ui", "back → one step in the music window")
                // En oversikt i musikkvinduet (Favorites, Songs) lukkes først, ett steg om gangen (eier 22. desember)
                else if (split.visibility == View.VISIBLE && (0 until split.childCount).any { (split.getChildAt(it) as? PaneView)?.back() == true }) AppLog.i("ui", "back → one step in the music window")
                // Ingenting oppå, og kartet/musikken vises: tilbake til hjemmeskjermen (Meny som Tilbake, eier 20. desember)
                else if (::home.isInitialized && home.visibility != View.VISIBLE) { showHome(); AppLog.i("ui", "back → home screen") }
            }
        })

        Perf.part("show") {
            loadState()
            when (prefs().getString("mode", "home")) { "home" -> showHome(); "map" -> showMap(MusicView.read(prefs().getString(MAP_SHOWN, null))); else -> showSplit() }
            // Startet på nytt etter at bilen ble slått av, og starten er ikke avgjort
            if (prefs().getBoolean("carIsOff", false) && prefs().getBoolean(JoyMouseService.START_PENDING, false)) atStart("started again with the car off")
        }

        // Steder fra telefonen: også når en annen app ligger foran CarLink (før ble de borte da)
        lifecycleScope.launch { Hub.navRequests.collect { placeCame(false, it) } }
        lifecycleScope.launch { Hub.mapsLinks.collect { placeCame(true, it) } }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { Ambient.theme.collect { applyChromeTheme(it) } }
                launch {
                    combine(Hub.connected, Hub.status) { c, s -> c to s }.collect { (c, s) ->
                        statusDot.background = rounded(if (c) C.OK else C.WARN, 6)
                        statusText.text = if (c) "Connected" else if (s.startsWith("Waiting")) "Waiting" else "Disconnected"
                    }
                }
            }
        }

        val demo = intent?.getBooleanExtra("demo", false) == true || prefs().getBoolean("demo", false)
        if (!demo) {
            val miss = Perms.missing(this, Perms.forRole(false))
            if (miss.isEmpty()) LinkService.startReceiver(this) else permLauncher.launch(miss.toTypedArray())
        } else DemoFeeder.start(this)
        if (!demo) {
            guide.add(SetupGuide.Step("home", "CarLink as home screen", null,
                done = { isDefaultHome() },
                action = { requestDefaultHome() }))
            guide.add(SetupGuide.Step("notif", "Show music playing on the screen",
                "To show the cover and control music playing on the screen itself (e.g. Tidal in the car), CarLink needs notification access.\n\n" +
                    "Turn on \"CarLink\" on the next page.",
                done = { MediaListener.isEnabled(this) },
                action = { SetupGuide.openNotificationAccess(this) }))
        }
        handleIntent(intent)
        // Etter at hjemmeskjermen er lagt ut: Classic trenger den til det uskarpe bildet bak menyen
        if (backToLook) { backToLook = false; settings.post { settings.showPage("SCREEN", "Look"); settings.open() } }
        Perf.step("connection and first page")
    }

    override fun onStart() {
        super.onStart()
        started = true
        if (android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime() > 10_000) page?.visible(true)
        Perf.step("start (light, sound waves, listeners)")
    }

    // ------------------------------------------------------------- meny-skinne

    private fun buildRail(): View {
        val rail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(0xB308090C.toInt())
            setPadding(0, 14.dp, 0, 14.dp)
        }
        rail.addView(TextClock(this).apply {
            format24Hour = "HH:mm"; format12Hour = "HH:mm"; setTextColor(C.TEXT); textSize = 19f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        statusDot = View(this).apply { background = rounded(C.WARN, 6) }
        rail.addView(statusDot, LinearLayout.LayoutParams(12.dp, 12.dp).apply { topMargin = 8.dp })
        statusText = label("", 10f, C.SUB).apply { gravity = Gravity.CENTER }
        rail.addView(statusText)

        rail.addView(Space(this), LinearLayout.LayoutParams(1, 0, 1f))
        rail.addView(railItem(R.drawable.ic_home, "Home") { showHome() })
        rail.addView(railItem(R.drawable.ic_map, "Maps") { Launch.maps(this, "menu") })
        rail.addView(railItem(R.drawable.ic_music, "Music") { setLayout(listOf(PaneType.MUSIC)) })
        rail.addView(railItem(R.drawable.ic_grid, "Apps") { drawer.open() })
        rail.addView(Space(this), LinearLayout.LayoutParams(1, 0, 1f))

        rail.addView(label("SPLIT", 10f, C.SUB, true).apply { gravity = Gravity.CENTER })
        for (n in 1..PaneType.entries.size) {
            val b = label("$n", 15f, C.TEXT, true).apply {
                gravity = Gravity.CENTER
                setOnClickListener { setCount(n) }
            }
            countButtons += b
            rail.addView(b, LinearLayout.LayoutParams(40.dp, 36.dp).apply { topMargin = 6.dp })
        }
        rail.addView(Space(this), LinearLayout.LayoutParams(1, 0, 1f))
        rail.addView(railItem(R.drawable.ic_tune, "More") { showSettings() })
        // Kan rulles hvis skjermen er for lav til alt (f.eks. 720 px høyde)
        return ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            background = rail.background
            rail.background = null
            addView(rail, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun railItem(icon: Int, text: String, click: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(0, 8.dp, 0, 8.dp)
        isClickable = true
        setOnClickListener { click() }
        isFocusable = false   // ingen markeringsfirkant fra bilens Tab-knapp
        addView(ImageView(context).apply { setImageResource(icon); setColorFilter(C.TEXT) }, LinearLayout.LayoutParams(30.dp, 30.dp))
        addView(context.label(text, 11f, C.SUB).apply { gravity = Gravity.CENTER })
    }

    // ------------------------------------------------------------- paneler

    private fun defaultWeights(n: Int) = when (n) {
        1 -> floatArrayOf(1f)
        else -> floatArrayOf(0.6f, 0.4f)
    }

    private fun loadState() {
        val p = prefs()
        panes.clear(); panes.addAll(PaneRule.read(p.getString("panes", null), PaneType.entries.map { it.name }).map { PaneType.valueOf(it) })
        val w = p.getString("weights", null)?.split(",")?.mapNotNull { it.toFloatOrNull() }?.toFloatArray()
        // Panelene lages først når delt visning faktisk vises → lettere oppstart
        lastWeights = if (w != null && w.size == panes.size) w else null
    }

    private fun saveState() {
        prefs().edit()
            .putString("panes", panes.joinToString(",") { it.name })
            .putString("weights", (if (split.childCount > 0) split.weights else lastWeights ?: split.weights).joinToString(","))
            .apply()
    }

    private fun rebuild(weights: FloatArray? = null) {
        split.removeAllViews()
        panes.forEach { t ->
            split.addView(PaneView(this, t) { pane, newType ->
                val idx = split.indexOfChild(pane)
                if (idx >= 0) { panes[idx] = newType; if (onlyMusic) { saveState(); showSplit() } else { pane.show(newType); saveState() } }
            })
        }
        split.setWeights(weights ?: defaultWeights(panes.size))
        saveState()
        applyChromeTheme(Ambient.theme.value)
    }

    private fun setLayout(list: List<PaneType>) {
        panes.clear(); panes.addAll(list); if (onlyMusic) saveState() else rebuild(); showSplit()
    }

    /** Meny og paneler i delt visning får coverets farger, og coveret synes gjennom. */
    private val pointerColor = Runnable { pointerRoot.refresh(Ambient.theme.value.accent) }

    private fun applyChromeTheme(t: Ambient.Theme) {
        rail.setBackgroundColor(Ambient.alpha(t.dark, 0xCC))
        // Prikken får coverfargen når fargeovergangen er ferdig (ikke for hvert animasjonsbilde)
        pointerRoot.removeCallbacks(pointerColor); pointerRoot.postDelayed(pointerColor, 400)
        for (i in 0 until split.childCount) {
            val pane = split.getChildAt(i)
            pane.background = rounded(Ambient.alpha(t.dark, 0xBF), 22, Ambient.alpha(t.accent, 0x30))
            (pane as? PaneView)?.accent = t.accent
        }
        countButtons.forEachIndexed { i, b ->
            b.background = rounded(if (i + 1 == panes.size) t.accent else Ambient.alpha(0xFFFFFFFF.toInt(), 0x1F), 10)
        }
        statusText.setTextColor(t.accent)
    }

    private var lastWeights: FloatArray? = null

    /** Hva som vises nå, med vanlige ord (til loggen når noe hakker). Kan leses fra andre tråder. */
    private fun uiState(): String = runCatching {
        val base = if (::home.isInitialized && home.visibility == View.VISIBLE) "home"
            else if (page != null) "music page ${page?.view}"
            else "split view " + panes.toList().joinToString("+") { it.name.lowercase() }
        val open = listOfNotNull(
            "settings".takeIf { ::settings.isInitialized && settings.isOpen },
            "app drawer".takeIf { ::drawer.isInitialized && drawer.isOpen },
            "phone window".takeIf { ::phonePanel.isInitialized && phonePanel.isOpen },
            "app switcher".takeIf { ::recents.isInitialized && recents.isOpen },
            "calendar".takeIf { calendarOpen })
        base + open.joinToString("") { ", $it open" }
    }.getOrDefault("")

    private var lastUi = ""
    private fun logUi() {
        val s = uiState()
        if (s != lastUi) { lastUi = s; AppLog.i("ui", s); if (started) JoyMouseService.instance?.rememberShown() }
    }

    private fun showHome() {
        closePage()
        home.visibility = View.VISIBLE
        // Panelene fjernes helt mens hjemmeskjermen vises
        if (split.childCount > 0) { lastWeights = split.weights.copyOf(); split.removeAllViews() }
        split.visibility = View.GONE
        rail.visibility = View.GONE
        prefs().edit().putString("mode", "home").apply()
        logUi()
    }

    /** Det som er åpnet fra hjemmeskjermen: musikksiden når det bare er musikk, ellers delt visning med menylinja. */
    private fun showSplit() {
        if (onlyMusic) {
            if (split.childCount > 0) { lastWeights = null; split.removeAllViews() }
            split.visibility = View.GONE; rail.visibility = View.GONE; home.visibility = View.GONE
            if (page == null) mapAsked = false
            openPage()
            prefs().edit().putString("mode", "split").apply()
            logUi()
            return
        }
        closePage()
        if (split.childCount == 0) rebuild(lastWeights?.takeIf { it.size == panes.size })
        home.visibility = View.GONE
        split.visibility = View.VISIBLE
        rail.visibility = View.VISIBLE
        prefs().edit().putString("mode", "split").apply()
        logUi()
    }

    /** Hjem-knappen på enheten tar deg alltid tilbake til hjemmeskjermen. */
    /** Legg på-knappen på rattet når du ikke er i en samtale: det samme som telefonikonet (og lukker igjen). */
    fun togglePhone(close: Boolean) {
        if (!::phonePanel.isInitialized) return
        drawer.close(); settings.close(); recents.close(); calendar?.close()
        if (close) phonePanel.close() else phonePanel.show(PhoneCard.Mode.CALLS)
    }

    /** «Messages» på Legg på-knappen: det andre som er åpent lukkes som i [togglePhone]. Er telefonmenyen åpen, byttes det i den. */
    fun openMessages(): Boolean {
        if (!::phonePanel.isInitialized) return false
        drawer.close(); settings.close(); recents.close(); calendar?.close()
        phonePanel.show(PhoneCard.Mode.MESSAGES)
        return true
    }
    /** Det telefonmenyen viser, eller null når den er lukket. */
    val phoneMenuShows: PhoneCard.Mode? get() = if (::phonePanel.isInitialized) phonePanel.showing else null

    val phoneMenuOpen get() = ::phonePanel.isInitialized && phonePanel.isOpen
    fun closePhone() { if (phoneMenuOpen) phonePanel.close() }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        JoyMouseService.instance?.pageInFront(packageName)
        // CarLink henter seg selv fram: ikke et trykk på Hjem, så siden som står der, blir stående
        val pressed = intent.hasCategory(Intent.CATEGORY_HOME) && !intent.getBooleanExtra(OWN, false)
        if (pressed && pageShows?.hasMap == true && android.os.SystemClock.elapsedRealtime() - LocalResume.cameBackAt in 0..2000 && LocalResume.cameBackAt > 0)
            AppLog.i("map", "the music start is done – the map page stays")
        else if (pressed) { drawer.close(); settings.close(); recents.close(); phonePanel.close(); calendar?.close(); showHome() }
        handleIntent(intent)
    }

    /**
     * Styring utenfra (brukes av simuleringen): --ez demo true, --es show home|nav|split|music|apps
     */
    private fun handleIntent(i: Intent?) {
        if (i == null) return
        if (i.hasExtra("tunneltest")) DemoFeeder.tunnelTest = i.getBooleanExtra("tunneltest", false)
        if (i.getBooleanExtra("demo", false)) DemoFeeder.start(this)
        if (i.getBooleanExtra("carlink_update", false) && ::settings.isInitialized) {
            settings.showPage("UPDATES"); settings.open(); lifecycleScope.launch { Updater.install(this@ReceiverActivity) }
        }
        // Simuleringen: prøv skiltets plasseringer og størrelser (bare i demomodus)
        if (DemoFeeder.active && i.hasExtra("signpos")) prefs().edit().putInt("speedSignPos", i.getIntExtra("signpos", 0))
            .putInt("speedSignSize", i.getIntExtra("signsize", 2)).apply()
        if (DemoFeeder.active && i.hasExtra("topstatus")) prefs().edit().putInt("topStatusSize", i.getIntExtra("topstatus", 1))
            .putInt("topStatusStyle", i.getIntExtra("topstyle", 0)).apply()
        // Tekststørrelsen fra Settings (eieren bruker 1.15 = Large). Skjermen bygges på nytt og leser det samme ønsket igjen
        if (DemoFeeder.active && i.hasExtra("uiscale") && i.getFloatExtra("uiscale", 1f) != UiScale.factor(this)) {
            prefs().edit().putFloat("uiScale", i.getFloatExtra("uiscale", 1f)).apply()
            setIntent(i); recreate(); return
        }
        // Simuleringen: utseendet (CLASSIC eller SHOWROOM). Bygges på nytt som når det byttes i Settings
        if (DemoFeeder.active && i.hasExtra("look")) AppLog.mirror = true
        if (DemoFeeder.active && i.hasExtra("look") && CarLook.read(i.getStringExtra("look")) != CarLook.of(this)) {
            prefs().edit().putString(CarLook.KEY, CarLook.read(i.getStringExtra("look")).name).apply()
            setIntent(i); recreate(); return
        }
        // Simuleringen: menyen i Classic (0 = den originale, 1 = den nye)
        if (DemoFeeder.active && i.hasExtra("menustyle") && i.getIntExtra("menustyle", 0) != prefs().getInt(CarLook.MENU_STYLE, 0)) {
            prefs().edit().putInt(CarLook.MENU_STYLE, i.getIntExtra("menustyle", 0)).apply()
            setIntent(i); recreate(); return
        }
        // Simuleringen: ikonene øverst (0 = Round, 1 = Floating, -1 = som temaet har)
        if (DemoFeeder.active && i.hasExtra("icontype") && i.getIntExtra("icontype", -1) != prefs().getInt(CarLook.ICON_TYPE, -1)) {
            prefs().edit().putInt(CarLook.ICON_TYPE, i.getIntExtra("icontype", -1)).apply()
            setIntent(i); recreate(); return
        }
        // Simuleringen: valgene for hjemmeskjermen i Showroom, og hva slags cover som vises
        if (DemoFeeder.active) for ((extra, key) in listOf("coverdim" to CarLook.COVER_DIM, "iconcolour" to CarLook.ICON_COLOURS, "iconback" to CarLook.ICON_BACKGROUND, "iconsize" to IconSize.KEY, "roundsize" to IconSize.KEY_ROUND))
            if (i.hasExtra(extra)) prefs().edit().putInt(key, i.getIntExtra(extra, 0)).apply()
        // Måling av All apps i bilen: flere utgaver i samme økt (se ShowroomApps.way). Bare i demomodus og beta
        if (i.hasExtra("appsway") && (DemoFeeder.active || runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty().contains("-beta-")))
            { ShowroomApps.way = i.getIntExtra("appsway", 0); AppLog.i("ui", "all apps: way ${ShowroomApps.way}") }
        if (DemoFeeder.active && i.hasExtra("song")) DemoFeeder.songDemo(i.getStringExtra("song").orEmpty())
        // (med musepekeren på, som i bilen: da ligger varselet i pekerens lag)
        if (DemoFeeder.active && i.getBooleanExtra("mousedemo", false)) prefs().edit().putBoolean("joyMouse", true).apply()
        // Magneten «lys, ikke dra»: av og på for simuleringen (ellers Settings → Joystick → Pointer)
        if (DemoFeeder.active && i.hasExtra("lightmagnet")) {
            AppLog.mirror = true   // så simuleringen ser linja som skrives når den slås på
            prefs().edit().putBoolean(LightMagnet.KEY, i.getBooleanExtra("lightmagnet", false)).apply()
        }
        // «Snap to buttons» (0 Off, 1 Light, 2 Strong). Linja forteller sjekkene hva som gjelder for det som lyser etterpå
        if (DemoFeeder.active && i.hasExtra("snap")) { prefs().edit().putInt("joySnap", i.getIntExtra("snap", 1)).apply(); AppLog.i("ui", "demo: snap ${i.getIntExtra("snap", 1)}") }
        // Musa går over knappene på siden (JoyMouseService.demoWalk). «pageold» og «netoff» slår hver av rettelsene fra 26. desember av
        if (DemoFeeder.active && i.hasExtra("pageold")) OwnPage.old = i.getBooleanExtra("pageold", false)
        if (DemoFeeder.active && i.hasExtra("netoff")) Hover.trusting = i.getBooleanExtra("netoff", false)
        if (DemoFeeder.active && i.hasExtra("stick")) JoyMouseService.instance?.demoStick(i.getBooleanExtra("stick", false))
        if (DemoFeeder.active && i.hasExtra("walk")) window.decorView.postDelayed({ JoyMouseService.instance?.demoWalk(i.getStringExtra("walk").orEmpty(), i.getIntExtra("stops", 12)) }, 900)
        if (DemoFeeder.active && i.hasExtra("dotx")) {
            window.decorView.postDelayed({ JoyMouseService.instance?.demoPoint(i.getIntExtra("dotx", 0).toFloat(), i.getIntExtra("doty", 0).toFloat()) }, 1500)
        }
        // Simuleringen: spill av bilens meldinger fra et opptak (tools/simulate.sh, avspillingstesten)
        if (DemoFeeder.active && i.hasExtra("replay"))
            JoyMouseService.instance?.replay(java.io.File(getExternalFilesDir(null), i.getStringExtra("replay") ?: "replay.txt"))
        if (DemoFeeder.active && i.hasExtra("phonefull")) prefs().edit().putBoolean("phoneUiFull", i.getBooleanExtra("phonefull", false)).apply()
        if (DemoFeeder.active && i.getBooleanExtra("phonewindow", false)) window.decorView.postDelayed({ JoyMouseService.instance?.demoPhone() }, 1500)
        if (DemoFeeder.active && i.getBooleanExtra("markdemo", false)) window.decorView.postDelayed({ JoyMouseService.instance?.demoMark() }, 1500)
        if (DemoFeeder.active && i.getBooleanExtra("homestartdemo", false)) JoyMouseService.instance?.demoHomeAtStart()
        if (DemoFeeder.active && i.hasExtra("doordemo")) Reversing.known = i.getBooleanExtra("doorrev", false)
        if (DemoFeeder.active && i.hasExtra("doordemo")) JoyMouseService.instance?.doorsChanged(i.getIntExtra("doordemo", 0))
        // Simuleringen: åpne en annen app skjult bak CarLink, slik YouTube Music åpnes når den ikke svarer
        if (DemoFeeder.active && i.hasExtra("hidedemo")) window.decorView.postDelayed({
            val pkg = i.getStringExtra("hidedemo").orEmpty()
            JoyMouseService.instance?.openHidden(pkg) { packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        }, 3000)
        val show = i.getStringExtra("show")
        if (show == null) {
            // Simuleringen: bare samtalen, uten at noe som er åpent, lukkes
            if (DemoFeeder.active && i.hasExtra("phonedemo")) DemoFeeder.phoneDemo(i.getStringExtra("phonedemo").orEmpty())
            return
        }
        DemoFeeder.showNav = show == "nav"
        DemoFeeder.longNav = i.getBooleanExtra("navlong", false)
        if (show != "drawer" && ::drawer.isInitialized) drawer.close(immediate = true)
        if (show != "recents" && ::recents.isInitialized) recents.close(immediate = true)
        if (show != "calendar") calendar?.close(immediate = true)
        if (DemoFeeder.active && i.hasExtra("calendardemo")) DemoFeeder.calendarDemo(this, i.getStringExtra("calendardemo").orEmpty())
        if (show != "messages" && show != "calls" && show != "contacts" && show != "notifs" && ::phonePanel.isInitialized) phonePanel.close(immediate = true)
        if (DemoFeeder.active && i.hasExtra("phonedemo")) DemoFeeder.phoneDemo(i.getStringExtra("phonedemo").orEmpty())
        if (show != "menu" && ::settings.isInitialized) settings.close(immediate = true)
        when (show) {
            "home", "nav" -> showHome()
            "map", "maplink" -> openMap(show == "maplink")
            "split" -> setLayout(listOf(PaneType.MUSIC, PaneType.APPS))
            "music" -> setLayout(listOf(PaneType.MUSIC))
            "apps" -> setLayout(listOf(PaneType.APPS))
            "drawer" -> { showHome(); drawer.open() }
            "recents" -> { showHome(); recents.open() }
            "calendar" -> { showHome(); openCalendar() }
            "messages" -> { showHome(); phonePanel.show(PhoneCard.Mode.MESSAGES, i.getStringExtra("conv")?.ifBlank { null }) }
            "calls" -> { showHome(); phonePanel.show(PhoneCard.Mode.CALLS) }
            "notifs" -> { showHome(); phonePanel.show(PhoneCard.Mode.NOTIFS) }
            "contacts" -> { showHome(); phonePanel.contacts(i.getStringExtra("t9").orEmpty()) }
            "menu" -> {
                showHome()
                // Simuleringen: vis lysstyrkevalgene (bare i demomodus slås automatisk lysstyrke på for bildet)
                if (DemoFeeder.active && i.getBooleanExtra("brightdemo", false))
                    prefs().edit().putBoolean("brightAuto", true).putInt("brightCurve", 1).apply()
                i.getStringExtra("menupage")?.let { settings.showPage(it, i.getStringExtra("menusub")) }
                settings.open()
            }
            "joystick" -> startActivity(Intent(this, JoystickActivity::class.java))
        }
    }

    private fun setCount(n: Int) {
        while (panes.size < n) panes += PaneType.entries.firstOrNull { it !in panes } ?: PaneType.APPS
        while (panes.size > n) panes.removeAt(panes.lastIndex)
        if (onlyMusic) saveState() else rebuild(); showSplit()
    }

    // ------------------------------------------------------------- innstillinger

    private fun showSettings() { settings.open(); AppLog.i("ui", "settings opened") }

    private val settingsHost = object : SettingsPanel.Host {
        override fun restartLink() { LinkService.startReceiver(this@ReceiverActivity, force = true) }
        override fun systemBarsChanged() { applySystemBars(); SystemBars.everywhere(this@ReceiverActivity) }
        override fun joyMouseChanged(on: Boolean) {
            prefs().edit().putBoolean("joyMouse", on).apply()
            if (!on && !JoyMouseService.homeOnly(this@ReceiverActivity)) return
            if (JoyMouseService.running()) return
            lifecycleScope.launch {
                val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    Root.enableAccessibility(MouseRescue.component(this@ReceiverActivity))
                }
                if (!ok) {
                    android.widget.Toast.makeText(this@ReceiverActivity,
                        "Couldn't switch it on automatically – turn on «CarLink» under Accessibility", android.widget.Toast.LENGTH_LONG).show()
                    runCatching { startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                }
            }
        }
        override fun systemAnimationsChanged(level: Int) {
            val scale = when (level) { 1 -> "0.5"; 2 -> "0"; else -> "1" }
            lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val ok = Root.run("""
                    settings put global window_animation_scale $scale
                    settings put global transition_animation_scale $scale
                    settings put global animator_duration_scale $scale
                """.trimIndent()) != null
                if (!ok) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    android.widget.Toast.makeText(this@ReceiverActivity, "Needs root – set it under Developer options instead", android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
        override fun closeSettings() { if (::settings.isInitialized) settings.close() }
        override fun sendLog() {
            android.widget.Toast.makeText(this@ReceiverActivity, "Collecting log …", android.widget.Toast.LENGTH_SHORT).show()
            lifecycleScope.launch {
                val msg = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { LogSender.send(this@ReceiverActivity) }
                android.widget.Toast.makeText(this@ReceiverActivity, msg, android.widget.Toast.LENGTH_LONG).show()
            }
        }
        override fun systemReport() {
            android.widget.Toast.makeText(this@ReceiverActivity, "Making system report …", android.widget.Toast.LENGTH_SHORT).show()
            lifecycleScope.launch {
                val msg = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { SystemReport.runAndSend(this@ReceiverActivity) }
                android.widget.Toast.makeText(this@ReceiverActivity, msg, android.widget.Toast.LENGTH_LONG).show()
            }
        }
        override fun makeDefaultHome() = requestDefaultHome()
        override fun openJoystickTraining() { settings.close(immediate = true); startActivity(Intent(this@ReceiverActivity, JoystickActivity::class.java)) }
        override fun mockGpsChanged(on: Boolean) { if (on) explainMockGps() }
        override fun uiScaleChanged() = recreate()
        override fun lookChanged() { backToLook = true; recreate() }
        override fun demoChanged(on: Boolean) {
            if (on) { LinkService.stop(this@ReceiverActivity); prefs().edit().putBoolean("demo", true).apply(); DemoFeeder.start(this@ReceiverActivity) }
            else { DemoFeeder.stop(); prefs().edit().putBoolean("demo", false).apply(); LinkService.startReceiver(this@ReceiverActivity, force = true) }
        }
        override fun pointerChanged() = pointerRoot.refresh()
        override fun openNotificationAccess() = SetupGuide.openNotificationAccess(this@ReceiverActivity)
        override fun openAndroidSettings() { Launch.start(this@ReceiverActivity, Intent(Settings.ACTION_SETTINGS)) }
        override fun openBluetoothSettings() { Launch.start(this@ReceiverActivity, Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
        override fun openAppPermissions() {
            Launch.start(this@ReceiverActivity, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")))
        }
        override fun openDeveloperOptions() { Launch.start(this@ReceiverActivity, Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
        override fun isDefaultHome() = this@ReceiverActivity.isDefaultHome()
        override fun checkUpdates() { lifecycleScope.launch { Updater.check(this@ReceiverActivity) } }
        override fun installUpdate() { lifecycleScope.launch { Updater.install(this@ReceiverActivity) } }
        override fun makeDiscoverable() {
            Launch.start(this@ReceiverActivity, Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300))
        }
    }

    /** Forklarer engangsoppsettet for «telefonens GPS i alle apper». */
    private fun explainMockGps() {
        run {
            OpenWindows.track(AlertDialog.Builder(this)
                .setTitle("Phone GPS in all apps")
                .setMessage(
                    "Once: Settings → About device → tap \"Build number\" 7 times to enable developer options. " +
                        "Then go to Developer options → \"Select mock location app\" → CarLink.\n\n" +
                        "Google Maps and other apps on the screen then use the phone's location."
                )
                .setPositiveButton("Open developer options") { _, _ ->
                    Launch.start(this, Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                }
                .setNegativeButton("OK", null)
                .show())
        }
    }

    /** Står hjemmeskjermen fremme uten noe oppå (innstillinger, appmenyen, app-veksleren, telefonmenyen, en meny)? */
    fun atHomeScreen(): Boolean =
        ::home.isInitialized && home.visibility == View.VISIBLE &&
            !(::settings.isInitialized && settings.isOpen) && !(::drawer.isInitialized && drawer.isOpen) &&
            !(::recents.isInitialized && recents.isOpen) && !(::phonePanel.isInitialized && phonePanel.isOpen) && !calendarOpen && !OpenWindows.anyShowing()

    /** Hjem-knappen: lukk alt som ligger oppå hjemmeskjermen. Gir navnene på det som ble lukket (til loggen). */
    fun closeAllWindows(): List<String> {
        val closed = ArrayList<String>()
        if (::settings.isInitialized && settings.isOpen) { settings.close(); closed += "settings" }
        if (::drawer.isInitialized && drawer.isOpen) { drawer.close(); closed += "all apps" }
        if (::recents.isInitialized && recents.isOpen) { recents.close(); closed += "app switcher" }
        if (::phonePanel.isInitialized && phonePanel.isOpen) { phonePanel.close(); closed += "phone menu" }
        if (calendarOpen) { calendar?.close(); closed += "calendar" }
        OpenWindows.closeAll().takeIf { it > 0 }?.let { closed += "$it menu(s)" }
        return closed
    }
}

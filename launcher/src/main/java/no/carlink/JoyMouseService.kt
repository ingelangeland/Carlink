package no.carlink

import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.InputDevice
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Lexus Remote Touch som mus i alle apper.
 *
 * Canbus-boksen sender joystickens posisjon (0–255 i hver retning) til systemappen
 * CarInfoService, som skriver hver melding i systemloggen og selv bare lager Tab/Enter.
 * Her leses posisjonen fra loggen (med root), en prikk tegnes over alle apper, trykk blir
 * klikk og hold-og-dra blir rulling. Tab/Enter fra bilen blokkeres mens dette er på.
 *
 * Åpen bare for [BackupMouse]: samme mus under et annet tjenestenavn. Bare én av dem er i gang om gangen (se [onServiceConnected]).
 */
open class JoyMouseService : AccessibilityService() {

    companion object {
        /** Merke på CarLinks vinduer som ikke tar trykk (prikken, dempingen): magneten ser forbi dem. */
        const val PASSIVE = "carlink-passive"
        /** Skjult i Androids egne filer (WindowManager.LayoutParams, Android 9). Krever ingen rettighet på en åpen skjerm. */
        private const val TYPE_PRESENTATION = 2037
        /** «Fast response» – av som standard (eieren slår det på og sammenligner). */
        const val FAST = "joyFast"
        /** Holde-rulling på rulleknappen – på som standard (eier ba om det). */
        const val SCROLL_HOLD = "scrollHold"
        /** Joystick-treningen: får hver melding fra bilen (joystick, knapper) mens opptaket går. */
        @Volatile var frameTap: ((String) -> Unit)? = null
        @Volatile var instance: JoyMouseService? = null
        /** Bilens Tab/Enter stoppet av laget mens tastaturet var oppe (til loggen, bare skjermtråden). */
        var typingStopped = 0
        @Volatile var lastFrameAt = 0L
        const val CAR_SYSTEM = "com.spd.xhsntg"
        /** Bilskjermens egen telefonapp. Brukes ikke (samtaler går i bilens eget system), men rattknappene åpner den. */
        const val PHONE_APP = "com.spd.bt"
        /** Bilen har vært av, og det er ikke avgjort hva som skal vises ved starten. */
        const val START_PENDING = "startPending"
        @Volatile private var phoneUserAt = -1_000_000L
        fun phoneOpenedByUser() { phoneUserAt = SystemClock.elapsedRealtime() }
        fun phoneBlock(ctx: Context) = ctx.prefs().getBoolean("phoneBlock", true)
        fun wanted(ctx: Context) = ctx.prefs().getBoolean("joyMouse", false)
        /** Bilens eget system bare ved dobbeltklikk på Hjem (scrolleknappene ruller i stedet). */
        fun homeOnly(ctx: Context) = ctx.prefs().getBoolean("carHomeOnly", true)
        /** Hjem lukker alle CarLinks vinduer, unntatt samtalen og dørvarselet (eier, 20. desember 2026). */
        fun homeClosesAll(ctx: Context) = ctx.prefs().getBoolean("homeClosesAll", true)
        /** Ett trykk på Meny = Tilbake utenfor hjemmeskjermen, uten venting (eier, 20. desember 2026). */
        fun menuBack(ctx: Context) = ctx.prefs().getBoolean("menuBack", true)
        fun running() = instance != null
        // Faste tallsett for lesingen av bilens meldinger: laget én gang (før: nye sett for hver melding, mange i sekundet)
    }

    private val main = Handler(Looper.getMainLooper())
    var learn: JoyLearn? = null; private set
    @Volatile private var currentPkg: String? = null
    private var wm: WindowManager? = null
    private var overlay: FrameLayout? = null
    private var dot: DotView? = null
    private var screenW = 1920f
    private var screenH = 720f

    // Ønsket posisjon (fra bilen) og tegnet posisjon (glidende mot ønsket)
    @Volatile private var tx = -1f
    @Volatile private var ty = -1f
    private var cx = -1f
    private var cy = -1f
    private var lastMoveAt = 0L
    private var animating = false

    // Trykk og dra
    private var pressed = false
    private var downX = 0f
    private var downY = 0f
    private var downAt = 0L
    private var dragging = false
    private var stroke: GestureDescription.StrokeDescription? = null
    private var strokeBusy = false
    private var strokeX = 0f
    private var strokeY = 0f
    private var releasePending = false

    // Hover
    private var lastHoverCheck = 0L
    private var hoverKey: String? = null

    @Volatile private var readerOn = false

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "joyMouse" || key == "joyInvertY" || key == "pointer" || key == "carHomeOnly" || key == "phoneBlock" || key == "phoneUiStay" || key == "showBars" || key == "doorCard" || key == "replaceFactoryHome" ||
            MenuButton.Press.entries.any { it.key == key }) main.post { apply() }
        else if (key == LightMagnet.KEY) main.post { lightSetup() }
    }

    override fun onServiceConnected() {
        // Aldri to mus: reserven viker for den vanlige, også hvis den vanlige kommer sent (skjermtråden, så de kan ikke krysse hverandre)
        val other = instance
        if (other != null && (this is BackupMouse) != (other is BackupMouse)) {
            AppLog.w("joystick", "both mouse services connected – the backup steps down")
            if (this is BackupMouse) { disableSelf(); return }
            other.release(); other.main.removeCallbacksAndMessages(null); other.disableSelf()
        }
        started = true
        instance = this
        linkAtStart = startPending()
        Hub.onCall = { on -> main.post { callChanged(on) } }
        AppLog.init(this); AppLog.i("joystick", "mouse service connected${if (this is BackupMouse) " (backup)" else ""}"); MouseRescue.connected(this); Perf.startup("mouse service connected")
        learn = JoyLearn(this)
        DayNight.onSystem(resources.configuration)
        main.postDelayed(brightTick, 3000)
        // Tjenesten starter ofte etter at bilen allerede er slått på: se hva som vises nå
        main.postDelayed({
            val front = frontPkg()
            if (front != null) currentPkg = front
            AppLog.i("app", "in front when the mouse service started: $front")
            // Før merket tas bort like under. Er bilstarten alt avgjort, er dette en omstart under kjøring
            if (prefs().getBoolean("carIsOff", false) && startPending() || !lit()) atStart.carOff()
            if (front != SCREEN_SAVER) StartPicture.atServiceStart(this, wm)
            // Bilen ble slått på samtidig som skjermen startet CarLink på nytt (21:08-loggen 13. desember): sist vi visste var bilen av
            if (front != null && front != SCREEN_SAVER && prefs().getBoolean("carIsOff", false)) {
                prefs().edit().putBoolean("carIsOff", false).apply()
                StartPicture.atCarOn(this, wm)
            }
            // Hvileskjermen står: bilen er av – da merkes neste vindu som bilstart
            if (front == SCREEN_SAVER && accOffAt == 0L) { accOffAt = SystemClock.uptimeMillis(); offStartedAt = accOffAt - 10_000 }
            // Bilskjermen stopper CarLink når bilen slås av, og noe starter det igjen litt etter.
            // Står hvileskjermen da, er bilen av: slipp alt.
            if (front == SCREEN_SAVER) setParked(true)
            if (front == CAR_SYSTEM) startupCarSystem(delayMs0 = 500)
            else if (front != null && front in otherHomes) otherHomeShown(front)
            if (front != SCREEN_SAVER) frontAtStart(front)      // null = ikke kjent ennå: se en gang til (27. desember 15:44:59)
        }, 1200)
        runCatching {
            contentResolver.registerContentObserver(android.provider.Settings.System.getUriFor(android.provider.Settings.System.SCREEN_BRIGHTNESS), false,
                object : android.database.ContentObserver(main) {
                    override fun onChange(selfChange: Boolean) { if (started) Brightness.systemChanged(this@JoyMouseService) }
                })
        }
        // Bilens lys-signal (bilskjermens egen innstilling) – reager med en gang det endrer seg
        runCatching {
            contentResolver.registerContentObserver(android.provider.Settings.System.getUriFor("SETTING_SCREEN_ILL"), false,
                object : android.database.ContentObserver(main) {
                    override fun onChange(selfChange: Boolean) {
                        if (!started) return
                        AppLog.i("light", "car lights ${if (Brightness.carLights(this@JoyMouseService)) "on" else "off"}")
                        Brightness.carLightsChanged(this@JoyMouseService)
                    }
                })
        }
        wm = getSystemService(WindowManager::class.java)
        callWindow = CallWindow(this, wm!!) { overlay as? FrameLayout }
        noiseCover = NoiseCover(this, wm!!)
        backCover = BlackCover(this, wm!!, main)
        cameraCover = CameraCover(this, wm!!)
        doorWindow = DoorWindow(this, wm!!) { overlay as? FrameLayout }
        notifWindow = NotifWindow(this, wm!!)
        Hub.clockChanged = { main.post { Brightness.tick(this) } }
        phoneScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main).also { s ->
            s.launch { CarPhone.call.collect { showCall(it) } }
            s.launch { CarNotifs.incoming.collect { showNotif(it) } }
            s.launch { Hub.localMedia.collect { musicSeen(it) } }
        }
        prefs().registerOnSharedPreferenceChangeListener(prefListener)
        listenScreen(true)
        apply()
    }

    private var started = false

    override fun onDestroy() { release(); super.onDestroy() }

    /** Slipp alt. Gjør ingenting for en som aldri kom i gang, eller som alt har sluppet. */
    private fun release() {
        if (!started) return
        started = false
        listenScreen(false)
        prefs().unregisterOnSharedPreferenceChangeListener(prefListener)
        learn?.save()
        stop()
        stopGuard()
        PanelOff.on(this)
        Hub.onCall = null
        phoneScope?.cancel(); phoneScope = null
        callWindow?.show(null); callWindow = null
        notifWindow?.hide(); notifWindow = null
        main.removeCallbacks(phoneLater); phoneWindow?.close(now = true); phoneWindow = null
        markWindow?.close(MarkSession.End.STOPPED, now = true); markWindow = null
        doorWindow?.hide(now = true); doorWindow = null
        noiseCover?.hide(); noiseCover = null
        backCover?.release(); backCover = null
        cameraCover?.release(); cameraCover = null
        uncover()
        magnetThread?.quitSafely(); magnetThread = null; magnet = null
        tapThread?.quitSafely(); tapThread = null; tapCheck = null
        if (instance === this) instance = null
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        DayNight.onSystem(newConfig)
        Brightness.tick(this)
    }

    // ---- Fabrikkens hjemmeskjerm dukker opp (f.eks. når bilen startes igjen): vis CarLink i stedet
    private val otherHomes: Set<String> by lazy {
        runCatching {
            packageManager.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN)
                .addCategory(android.content.Intent.CATEGORY_HOME), 0)
                .map { it.activityInfo.packageName }
                .filter { it != packageName && it != "com.android.settings" }.toSet()
        }.getOrDefault(emptySet())
    }
    private var homeRedirectAt = 0L
    /** Androids egen app-veksler vises. */
    private var androidRecents = false
    private var accOffAt = 0L
    /** Da skjermspareren kom første gang denne gangen bilen ble slått av. */
    private var offStartedAt = 0L
    @Volatile private var accOnAt = 0L

    /** Like etter at bilen er slått på (eller tjenesten nettopp startet). */
    private fun justStarted(): Boolean {
        val now = SystemClock.uptimeMillis()
        return (accOnAt > 0 && now - accOnAt < 45_000) || now - serviceStartedAt < 45_000
    }
    private var serviceStartedAt = SystemClock.uptimeMillis()

    /**
     * Bilskjermen viser bilens eget bilde når bilen slås på. La det stå noen sekunder (bilens egen
     * oppstartsskjerm), og vis så CarLink – med mindre du selv har bedt om bilens system (dobbeltklikk).
     */
    fun frontPackage(): String? = currentPkg ?: frontPkg()
    private fun frontPkg(): String? = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()

    private fun startupCarSystem(delayMs0: Long = 500) {
        if (!justStarted() || !prefs().getBoolean("replaceFactoryHome", true)) return
        if (SystemClock.elapsedRealtime() < allowCarUntil) return
        // Bilens startbilde: la det stå valgt tid (bare første gang etter oppstart)
        val delayMs = maxOf(delayMs0, CarIntro.fromCarSystem(this))
        main.postDelayed({
            if (SystemClock.elapsedRealtime() < Hub.introUntil) return@postDelayed   // bilens startbilde vises med vilje
            Reversing.whenNot("CarLink at startup", { currentPkg == CAR_SYSTEM && SystemClock.elapsedRealtime() >= allowCarUntil }) {
                AppLog.i("app", "car system at startup – showing CarLink")
                bringCarLink()
            }
        }, delayMs)
    }

    private fun bringCarLink() {
        runCatching {
            startActivity(ReceiverActivity.intent(this)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
    }

    // ---- Bilskjermens innstillinger lå åpne da bilen ble slått av: hjemmeskjermen fram ved bilstart (PLAN 2.23, reglene i HomeAtStart)
    private var atStart = HomeAtStart()
    private fun lit() = getSystemService(android.os.PowerManager::class.java).isInteractive

    /** Bilen er på vei av: vinduer som dukker opp like etter skjermspareren, er ingen bilstart. */
    private fun goingOff() = accOffAt > 0 && accOnAt == 0L && SystemClock.uptimeMillis() - offStartedAt < 8_000

    // Skjermen tennes og slukkes. Ligger samme app foran når den tennes, kommer det ikke alltid noen vindushendelse: uten dette ble
    // regelen aldri spurt, og CarLink ble liggende i hvile (uten mus) til noe annet åpnet seg. Bare hendelser, ingen fast lesing.
    private val screenEvents = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: Context, i: android.content.Intent) {
            if (!started) return
            if (i.action == android.content.Intent.ACTION_SCREEN_ON) lookInFront("screen on")
            else {
                atStart.dark()
                if (demoCarOff) { atStart.carOff(); AppLog.i("app", "screen off – marked as car off (simulation)") }
            }
        }
    }
    private var screenListening = false
    private fun listenScreen(on: Boolean) {
        if (on == screenListening) return
        screenListening = on
        runCatching {
            if (on) registerReceiver(screenEvents, android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_ON).apply { addAction(android.content.Intent.ACTION_SCREEN_OFF) })
            else unregisterReceiver(screenEvents)
        }.onFailure { AppLog.caught("app: screen on/off", it) }
    }

    /** [currentPkg] ble satt av [lookInFront], uten vindushendelse. Den neste hendelsen skal behandles som om det ikke var gjort. */
    private var pkgFromLook = false
    private var pkgBeforeLook: String? = null

    /** Hva ligger foran nå? Er det en app, våkner CarLink av hvilen – samme vilkår som for en vindushendelse. */
    private fun lookInFront(why: String) {
        val pkg = topApp(); val lit = lit(); val resting = Hub.parked.value
        if (lit && HomeAtStart.known(pkg)) {
            // Først appen, så våkne: står skjermspareren igjen som den siste, legger carSilent CarLink i hvile igjen
            if (currentPkg != pkg) {
                if (!pkgFromLook) { pkgFromLook = true; pkgBeforeLook = currentPkg }
                currentPkg = pkg
            }
            if (resting) setParked(false)
        }
        val seen = if (goingOff()) null else frontAtStart(pkg)
        AppLog.i("app", "$why: ${pkg ?: "unknown app"} in front, lit $lit, resting $resting – car start: ${seen ?: "not yet, just switched off"}")
    }

    /** Bilen har vært av, og starten er ikke avgjort. Lagres: prosessen startes ofte på nytt mens bilen er av, eller idet den slås på. */
    fun startPending() = prefs().getBoolean(START_PENDING, prefs().getBoolean("carIsOff", false))
    private fun startPending(on: Boolean) { if (startPending() != on) { prefs().edit().putBoolean(START_PENDING, on).apply(); tellGuard(mapsFlag(on)) } }

    /** Det som står framme, lagres når det endres: ved neste bilstart kommer samme kartvisning, ellers hjemmeskjermen (PLAN 2.26 d). */
    private var remembered: String? = null
    fun rememberShown(front: String? = currentPkg) {
        if (!AtStart.remember(front, startPending(), Reversing.known || reverseNow)) return
        val v = AtStart.write(AtStart.shown(front, ReceiverActivity.shown?.get()?.takeIf { !it.isFinishing }?.pageShows, packageName))
        if (v != remembered) { remembered = v; prefs().edit().putString(ReceiverActivity.AT_START, v).apply() }
    }

    private fun frontAtStart(pkg: String?): HomeAtStart.Seen {
        if (!atStart.carWasOff && !atStart.watching) return HomeAtStart.Seen.NOTHING   // nesten alltid: ingen spørsmål til Android for hvert vindu
        val seen = atStart.seen(pkg, lit(), SystemClock.elapsedRealtime(), HomeAtStart.ordinary(pkg, packageName, otherHomes))
        if (!atStart.carWasOff && !atStart.waiting) { startPending(false); ReceiverActivity.shown?.get()?.carOn() }
        when (seen) {
            HomeAtStart.Seen.SETTINGS, HomeAtStart.Seen.APP -> if (DemoFeeder.active) main.post { carSignalAtStart() }   // emulatoren har ingen bil som melder seg
            HomeAtStart.Seen.LOOK_AGAIN -> {
                // Bare Google Maps avgjøres tidlig. Alt annet venter til det andre blikket, som før
                for (ms in MapsAtStart.EARLY_LOOKS_MS) main.postDelayed({ if (started && atStart.carWasOff && lit() && topApp() == Launch.MAPS) lookInFront("early look") }, ms)
                main.postDelayed({ if (started) lookInFront("second look") }, HomeAtStart.LOOK_MS)
            }
            HomeAtStart.Seen.OTHER -> if (pkg!!.startsWith("com.spd.") && pkg != CAR_SYSTEM && pkg !in otherHomes)
                AppLog.i("app", "in front when the car was switched on: $pkg – left alone (the car's own picture)")
            HomeAtStart.Seen.NOTHING -> Unit
        }
        return seen
    }

    /** CarLink ble startet på nytt mens bilen var av eller idet den ble slått på: koblingen til telefonen er ikke i gang. */
    @Volatile private var linkAtStart = false
    /**
     * Koblingen til telefonen (og musikken, som går i den) startes av CarLinks skjerm. Kom den ikke fram, sto begge stille til Hjem ble trykket
     * (27. desember 18:18–18:22). Finnes skjermen fortsatt ikke 3 s etter bilens første melding, startes koblingen herfra. Bare ved bilstart.
     */
    private fun startLinkLater() {
        main.postDelayed({
            if (!started || ReceiverActivity.shown?.get() != null) return@postDelayed
            if (!lit() || Hub.parked.value) { linkAtStart = true; return@postDelayed }         // bilen er ikke på ennå
            if (prefs().getBoolean("demo", false) || Perms.missing(this, Perms.forRole(false)).isNotEmpty()) return@postDelayed
            AppLog.i("app", "CarLink's screen is not open yet – starting the phone connection and the music without it")
            runCatching { LinkService.startReceiver(this) }.onFailure { AppLog.w("app", "could not start the phone connection: ${it.javaClass.simpleName}") }
        }, 3000)
    }

    /** Bilens første melding etter starten: bilen er på. */
    private fun carSignalAtStart() {
        if (!atStart.waiting) return
        val what = if (atStart.over == HomeAtStart.SETTINGS || demoCarOff) "the screen's settings were in front when the car was switched on" else "${atStart.over} was in front when the car was switched on"
        startPending(false); ReceiverActivity.shown?.get()?.carOn()
        if (!atStart.signal(SystemClock.elapsedRealtime())) { AppLog.i("app", "$what – left alone: no signal from the car in time"); return }
        showAtStart(what, SystemClock.elapsedRealtime())
    }

    private fun showAtStart(what: String, since: Long) {
        fun ask() = atStart.decide(topApp(), currentPkg, SystemClock.elapsedRealtime() - since) { front ->
            val now = SystemClock.elapsedRealtime()
            atStart.leave(front, lit(), Hub.parked.value, callOn || carCall || CarPhone.call.value != null, now < Hub.introUntil,
                now < allowCarUntil, prefs().getBoolean("replaceFactoryHome", true), Hub.userActiveAt, LocalResume.openedPlayer)
        }
        val first = ask()
        if (first.what == HomeAtStart.What.WAIT) { main.postDelayed({ if (started) showAtStart(what, since) }, HomeAtStart.AGAIN_MS); return }
        if (first.what == HomeAtStart.What.LEAVE) { AppLog.i("app", "$what – left alone: ${first.why}"); return }
        // Ukjent akkurat idet det spørres på nytt, stopper det ikke: appen var kjent nettopp
        Reversing.whenNot("CarLink at the start", { ask().let { a -> a.what != HomeAtStart.What.LEAVE || run { AppLog.i("app", "$what – left alone: ${a.why}"); false } } }) {
            if (Reversing.known) AppLog.i("app", "$what – left alone: reversing")
            else {
                AppLog.i("app", "$what – showing CarLink (${ReceiverActivity.shown?.get()?.startShows ?: "not open yet"}), ${(SystemClock.elapsedRealtime() - atStart.startAt) / 100 / 10.0} s after the start was seen")
                bringCarLink()
            }
        }
    }

    private var demoCarOff = false
    /** Simuleringen (bare demomodus): Androids innstillinger i stedet for bilskjermens, og bilen regnes som av når skjermen slukkes. */
    fun demoHomeAtStart() {
        if (!DemoFeeder.active) return
        AppLog.mirror = true
        atStart = HomeAtStart("com.android.settings")
        demoCarOff = true
    }

    private fun otherHomeShown(pkg: String) {
        if (SystemClock.elapsedRealtime() < Hub.introUntil) return   // bilens startbilde vises med vilje
        if (!prefs().getBoolean("replaceFactoryHome", true)) return
        // Rygger du, er ryggekameraet på vei fram: la det komme, og prøv igjen straks etterpå. Ellers tar CarLink over med
        // en gang – originalskjermen er ikke ryggekameraet, så det er ingenting å vente på.
        if (Reversing.known) { main.postDelayed({ if (currentPkg == pkg) otherHomeShown(pkg) }, 1500); return }
        val now = SystemClock.uptimeMillis()
        if (now - homeRedirectAt < 3000) return
        homeRedirectAt = now
        AppLog.i("app", "factory home ($pkg) came up – showing CarLink")
        val show = {
            runCatching {
                startActivity(ReceiverActivity.intent(this)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
            }
            Unit
        }
        show()
        main.postDelayed({ SystemFix.clearOtherHomes(this) }, 4000)
        // Like etter start kan meldingen om revers ha kommet før CarLink: sjekk etterpå, og hent fram bilens bilde igjen
        if (justStarted()) Reversing.ifReversing {
            if (currentPkg != CAR_SYSTEM) { AppLog.i("app", "reversing at startup – showing the car's own picture"); openCarSystemNow() }
        }
    }

    // ---- Bilen av: hvilemodus. CarLink stopper alt som går i bakgrunnen til bilen slås på igjen.
    private val SCREEN_SAVER = "com.spd.screen.saver"

    private fun setParked(on: Boolean) {
        if (Hub.parked.value == on) return
        Hub.parked.value = on
        Perf.paused = on
        if (on) {
            atStart.carOff()
            ReceiverActivity.shown?.get()?.carOff()
            AppLog.i("app", "car off – CarLink is resting (joystick, light and phone search paused)")
            // Bilens siste melding, ikke «nå»: dette kan kjøre idet skjermen våkner igjen
            if (guardOk) tellGuard("REST ${bus.lastLineAt.takeIf { it > 0 } ?: SystemClock.elapsedRealtime()}\n")
            stop(); restGuard(); LightHold.release(); hideBlack(); uncover(); mute.reset(); CarPhone.forget(); doorWindow?.hide(now = true); doorMask = -1; noiseCover?.hide(); backCover?.away("the car being off"); backCover?.drop(); cameraCover?.away("the car being off"); main.removeCallbacks(cameraUnseen)
            markWindow?.close(MarkSession.End.CAR_OFF, now = true); hangUp.forget(); hangUpOpen.forget()
        } else {
            AppLog.i("app", "car on – CarLink awake again")
            apply()
            // Et løst vindu rett etter at bilen ble slått av er ikke en bilstart: da starter ikke kartet
            if (accOffAt == 0L || accOnAt != 0L) ReceiverActivity.shown?.get()?.carOn()
        }
    }

    private val brightTick = object : Runnable {
        override fun run() {
            if (Hub.parked.value) { main.postDelayed(this, 10_000); return }
            Brightness.tick(this@JoyMouseService)   // hvert 10. sekund: jevn overgang i skumringen
            Brightness.watchHardware(this@JoyMouseService)                    // hvert 10. sekund
            main.postDelayed(this, 10_000)
        }
    }

    /** Appen som faktisk vises øverst – uten CarLinks egne lag (museprikk, varsler), som også er vinduer. */
    private fun topApp(): String? = runCatching {
        val ws = windows
        val top = ws.filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }.maxByOrNull { it.layer }
        val root = top?.root
        val pkg = root?.packageName?.toString()
        root?.recycle(); ws.forEach { it.recycle() }
        pkg
    }.getOrNull()

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!started) return
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            // Google Maps i feltet på musikksiden er en del av CarLink: ellers kom vanlig Maps i hele skjermen etter rygging (27. desember 15:41:38)
            val pkg = MapField.front(event.packageName?.toString(), MapLink.inField, packageName)
            // CarLinks egne lag (museprikken, dørvarselet) melder seg som «CarLink er fremme». Da husket CarLink feil app,
            // og to trykk på Hjem førte ikke tilbake fra bilens system (loggen 10. desember 16:05).
            val ownLayer = pkg == packageName && event.className?.endsWith("Activity") != true
            val top = if (ownLayer) topApp() else null
            // Før returen under: pekerens lag kan være det eneste som melder seg når skjermen våkner. Ikke mens bilen er på vei av.
            if (pkg != null && pkg != SCREEN_SAVER && !goingOff()) {
                val seen = frontAtStart(HomeAtStart.under(pkg, ownLayer, top))
                if (DemoFeeder.active && seen != HomeAtStart.Seen.NOTHING) AppLog.i("app", "window event: $pkg, under it $top – car start: $seen")
            }
            if (ownLayer && top != null && top != packageName) return
            // Meldinger (Toast) o.l. kommer også fra andre apper: spør hva som virkelig står framme
            if (!ownLayer && typing.left(CarLinkKeyboard.showing, typingApp(), pkg) && topApp() == pkg) pageInFront(pkg)
            if (pkg == CAR_SYSTEM) { cameraCover?.camera(); cameraSeen.reported() }
            if (pkgFromLook && pkg != null && pkg != "com.android.systemui") { pkgFromLook = false; currentPkg = pkgBeforeLook }
            // Bilens egne bilder (f.eks. ryggekamera) kommer opp mens skjermen er slått av: vis dem
            if (black != null && pkg != null && pkg != blackPkg && (pkg.startsWith("com.spd.") || pkg.contains("camera")) &&
                SystemClock.uptimeMillis() - blackAt > 1500) { AppLog.i("screen", "waking: $pkg came up"); hideBlack() }
            coverEvent(pkg, event.className?.toString())
            reverseShown(pkg)
            if (pkg == PHONE_APP && currentPkg != PHONE_APP) phoneAppShown()
            if (pkg == CAR_SYSTEM && currentPkg != CAR_SYSTEM) {
                if (SystemClock.elapsedRealtime() >= allowCarUntil) { carCameAt = SystemClock.elapsedRealtime(); beforeCar = currentPkg }
                if (callOn && CarPhone.stayOn(this)) main.postDelayed({ if (callOn) leavePhone() }, 250)
            }
            if (pkg == CAR_SYSTEM) { LocalResume.carSystemShown(); carSystemShown() }
            // Statuslinja / nedtrekksmenyen kom fram: hva var fremme, og holdt du joysticken nede? (eier: skal bare komme ved hold-og-dra)
            val sysCls = event.className?.toString().orEmpty()
            if (pkg == "com.android.systemui" && currentPkg != "com.android.systemui" && !sysCls.contains("olume") && !sysCls.contains("Toast")) {
                AppLog.i("app", "status bar pulled down over ${currentPkg ?: "?"} (joystick held: ${if (pressed) "yes, ${dragHeldMs} ms before dragging" else "no"}, ${sysCls.substringAfterLast('.')})")
                undoTopTap()
            }
            if (pkg == packageName && currentPkg != packageName) carLinkShown(event.className?.toString())
            if (pkg == SCREEN_SAVER) {
                if (accOffAt == 0L || accOnAt != 0L) offStartedAt = SystemClock.uptimeMillis()   // første gang skjermspareren kom denne gangen
                if (!prefs().getBoolean("carIsOff", false)) prefs().edit().putBoolean("carIsOff", true).apply()
                startPending(true); remembered = null
                StartPicture.atCarOff()   // bildet legges klart bak skjermspareren
                accOffAt = SystemClock.uptimeMillis(); accOnAt = 0L
                atStart.carOff()
                ReceiverActivity.shown?.get()?.carOff() ?: ReceiverActivity.prepareStart(this)
                LocalResume.carOff(this)
                if (SystemClock.uptimeMillis() - serviceStartedAt < 30_000) setParked(true)
            } else if (pkg != null && accOffAt > 0 && accOnAt == 0L && SystemClock.uptimeMillis() - offStartedAt < 8_000) {
                // Rett etter at skjermspareren kom (bilen slås av): statuslinja o.l. som dukker opp da, er ikke en bilstart (17:49:37-loggen 13. desember)
                AppLog.i("app", "$pkg came up ${(SystemClock.uptimeMillis() - offStartedAt) / 1000} s after the car was switched off – not a start")
            } else if (pkg != null && accOffAt > 0 && accOnAt == 0L) { accOnAt = SystemClock.uptimeMillis(); AppLog.i("app", "car switched on (first: $pkg)"); ReceiverActivity.shown?.get()?.carOn(); prefs().edit().putBoolean("carIsOff", false).apply(); StartPicture.atCarOn(this, wm) }
            if (pkg != null && pkg != SCREEN_SAVER && pkg != "com.android.systemui" && Hub.parked.value) setParked(false)
            // Androids egen app-veksler ligger i samme app som fabrikkens hjemmeskjerm: den skal få stå
            val cls = event.className?.toString().orEmpty()
            if ("Recents" in cls) androidRecents = true
            else if (pkg != null && pkg !in otherHomes && pkg != "com.android.systemui" || cls.endsWith(".Launcher")) androidRecents = false
            if (pkg != null && pkg in otherHomes && !androidRecents) otherHomeShown(pkg)
            if (pkg == CAR_SYSTEM) startupCarSystem()
            lastHoverCheck = 0L   // nytt vindu: hent knappene på nytt ved neste bevegelse
            if (pkg != null && pkg != "com.android.systemui" && pkg != packageName + ".none") {
                if (pkg != CAR_SYSTEM && pkg != packageName && pkg !in otherHomes) { lastAppPkg = pkg; lastAppAt = SystemClock.elapsedRealtime() }
                currentPkg = pkg
                rememberShown()
                coverNoise()
                if (pkg != CAR_SYSTEM && flow.active && cameraSeen.other()) { main.removeCallbacks(cameraStill); main.post(cameraStill) }
            }
        }
    }
    override fun onInterrupt() {}

    // ---- Musikkappen må noen ganger åpnes for å komme i gang: et bilde av CarLink ligger foran så lenge, så du ikke ser den
    private var cover: View? = null
    private var coverPkg: String? = null
    private val coverLimit = Runnable { uncover() }

    fun openHidden(pkg: String, open: () -> Unit) {
        uncover()
        val w = wm; val act = ReceiverActivity.shown?.get()
        // Svart skjerm: den skjuler alt fra før. Rygging: ryggekameraet skal aldri dekkes (og appen skal ikke åpnes da).
        if (Reversing.known) { AppLog.i("music", "reversing – not opening $pkg"); return }
        if (w == null || black != null || act == null || act.isFinishing || act.isInMultiWindowMode || Build.VERSION.SDK_INT < 26 || currentPkg != packageName) { open(); return }
        val d = act.window.decorView
        if (d.width <= 0 || d.height <= 0) { open(); return }
        val bmp = runCatching { android.graphics.Bitmap.createBitmap(d.width, d.height, android.graphics.Bitmap.Config.ARGB_8888) }.getOrNull() ?: run { open(); return }
        var done = false
        fun once(ok: Boolean) {
            if (done) return
            done = true
            if (Reversing.known) return
            if (ok) addCover(w, bmp, pkg) else AppLog.i("music", "could not hide $pkg behind CarLink")
            // La bildet rekke å komme på skjermen først
            main.postDelayed({ if (!Reversing.known) open() }, if (cover != null) 150 else 0)
        }
        runCatching { android.view.PixelCopy.request(act.window, bmp, { r -> once(r == android.view.PixelCopy.SUCCESS) }, main) }.onFailure { once(false) }
        main.postDelayed({ once(false) }, 1500)
    }

    private fun addCover(w: WindowManager, bmp: android.graphics.Bitmap, pkg: String) {
        val v = android.widget.ImageView(this).apply {
            setImageBitmap(bmp); scaleType = android.widget.ImageView.ScaleType.FIT_XY; setBackgroundColor(0xFF000000.toInt())
            // Trykker du på skjermen, vil du bruke CarLink: fram med den med en gang
            setOnClickListener { backFromHidden() }
        }
        @Suppress("DEPRECATION") run { v.systemUiVisibility = barsFlags() }
        val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.OPAQUE)
        if (runCatching { w.addView(v, lp) }.isFailure) return
        cover = v; coverPkg = pkg
        AppLog.i("music", "$pkg is opened hidden behind CarLink")
        if (overlay != null) { removeOverlay(); addOverlay(); dot?.refresh() }   // musepekeren øverst
        main.postDelayed(coverLimit, 18_000)
    }

    private fun backFromHidden() {
        runCatching { startActivity(ReceiverActivity.intent(this)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION)) }
        main.postDelayed({ uncover() }, 600)
    }

    private fun uncover() {
        main.removeCallbacks(coverLimit)
        val v = cover ?: return
        cover = null; coverPkg = null
        runCatching { wm?.removeView(v) }
    }

    /** Noe annet kom fram (bilens system, kamera, en samtale …): bildet bort med en gang. CarLink selv: når den er tegnet. */
    private fun coverEvent(pkg: String?, cls: String?) {
        if (cover == null || pkg == null || pkg == coverPkg || pkg == "com.android.systemui") return
        if (pkg != packageName) { uncover(); return }
        if (currentPkg == coverPkg && cls?.endsWith("Activity") == true) main.postDelayed({ uncover() }, 400)
    }

    // ---- Vakten som stopper bilens system før det åpner seg (se StartGuard)
    @Volatile private var guard: Process? = null
    @Volatile private var guardOk = false

    @Volatile private var guardWanted = false
    private fun startGuard() {
        guardWanted = true
        if (guard != null) return
        val apk = applicationInfo.sourceDir
        Thread({
            runCatching {
                val p = ProcessBuilder("su", "-c", "sh").redirectErrorStream(true).start()
                guard = p
                p.outputStream.write(("for f in /dev/cpuset/foreground/tasks /dev/stune/foreground/tasks /dev/cpuctl/tasks; do echo \$\$ > \$f; done 2>/dev/null\n" +
                    "CLASSPATH=$apk exec app_process /system/bin no.carlink.StartGuard\n").toByteArray())
                p.outputStream.flush()   // holdes åpen: når CarLink stopper, stopper vakten også
                p.inputStream.bufferedReader().useLines { lines ->
                    for (l in lines) {
                        if (l.contains("GUARD-OK")) { guardOk = true; AppLog.i("joystick", "start guard active"); if (Hub.parked.value) restGuard() else sendGuardFlags() }
                        if (l.contains("GUARD-FAIL")) { guardOk = false; AppLog.i("joystick", "start guard failed: $l") }
                        if (l.startsWith("MISSED-REVERSE")) { AppLog.i("joystick", "reversing during a call – showing the car's own picture"); main.post { openCarSystemNow() } }
                        if (l.startsWith("REVERSE")) { val on = l.trim().endsWith("1"); if (on) backCover?.reverse() else backCover?.out(); Reversing.known = on; main.post { cameraSays(on) } }
                        if (l.startsWith("RESTED")) { Reversing.known = false; AppLog.i("app", "the car was switched off in reverse – forgotten until the next message") }
                        if (l.startsWith("OTHER-HOME")) {
                            AppLog.i("app", "the car screen's own home screen was stopped before it opened (${l.substringAfter("OTHER-HOME").trim()})")
                            main.post {
                                if (!Reversing.known) runCatching { startActivity(ReceiverActivity.intent(this)
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) }
                            }
                        }
                        if (l.contains("CALL-BLOCKED")) AppLog.i("joystick", "the car's own system was stopped during the call")
                        if (l.startsWith("MAPS-BLOCKED")) AppLog.i("app", "the screen's own start of Google Maps was stopped before it opened")
                        if (l.contains("PHONE-BLOCKED")) AppLog.i("joystick", "the car screen's own phone app was stopped before it opened (${l.substringAfter("PHONE-BLOCKED").trim()})")
                        if (l.contains("HOME-BLOCKED")) AppLog.i("joystick", "Home button: the car's own Home was stopped – CarLink does the chosen action")
                        if (l.startsWith("DUCK-")) duckSaid(l.substring(5).trim())
                        // 3.3.3 (til bil-økten): bilens eget system startet uten at et pilknapp-trykk var sett like før – slik oppstår hoppene
                        if (l.startsWith("CAR-LET-THROUGH")) AppLog.i("joystick", "start guard let the car's own system through (${l.substringAfter("CAR-LET-THROUGH").trim()})")
                    }
                }
            }
            guardOk = false; guard = null; Reversing.known = false
            AppLog.i("joystick", "start guard stopped – restarting")
            main.postDelayed({ if (guardWanted && guard == null && instance != null) startGuard() }, 3000)
        }, "carlink-guard").apply { isDaemon = true; start() }
    }

    private fun stopGuard() {
        guardWanted = false
        runCatching { guard?.outputStream?.close(); guard?.destroy() }
        guard = null; guardOk = false
    }

    /**
     * Bilen er av: vakten står, men stopper bare bilskjermens egen start av Google Maps. Startes den først når bilen slås på, kommer den 3 s for sent.
     * Den venter bare på linjer og på Android, holder ingenting våkent, og slutter når CarLink slutter.
     */
    private fun restGuard() { if (guardOk) tellGuard("CARBLOCK 0\nHOMEBLOCK 0\nPHONEBLOCK 0\nCALLBLOCK 0\nOTHERHOME 0\n" + mapsFlag(startPending())) }     // er den på vei i gang, sendes dette når den er klar

    private fun mapsFlag(on: Boolean) = "MAPSBLOCK ${if (on && prefs().getBoolean("replaceFactoryHome", true)) 1 else 0}\n"
    /** Én tråd, så linjene kommer i rekkefølge. */
    private val guardTalk = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "carlink-guard-talk").apply { isDaemon = true } }
    private fun tellGuard(lines: String) {
        val g = guard ?: return
        runCatching { guardTalk.execute { runCatching { g.outputStream.write(lines.toByteArray()); g.outputStream.flush() } } }
    }

    /** Fortell vakten hva den skal stoppe: bilens system etter rulleknappene, og/eller bilens eget «Hjem». */
    private fun sendGuardFlags() {
        if (guard == null) return
        val car = homeOnly(this); val home = MenuButton.homeBlockWanted(this)
        tellGuard("CARBLOCK ${if (car) 1 else 0}\nHOMEBLOCK ${if (home) 1 else 0}\nPHONEBLOCK ${if (phoneBlock(this)) 1 else 0}\nCALLBLOCK ${if (callOn && CarPhone.stayOn(this)) 1 else 0}\nOTHERHOME ${if (SystemFix.homesAway(this)) 1 else 0}\n" + mapsFlag(startPending()))
        AppLog.i("joystick", "start guard: car system after arrows ${if (car) "stopped" else "allowed"}, car's own Home after the Home button ${if (home) "stopped" else "allowed"}")
    }

    private fun apply() {
        if (Hub.parked.value) { stop(); restGuard(); return }
        val homeBlock = MenuButton.homeBlockWanted(this)
        if (homeOnly(this) || homeBlock || phoneBlock(this) || CarPhone.stayOn(this) || SystemFix.homesAway(this)) { startGuard(); if (guardOk) sendGuardFlags() } else stopGuard()
        if (wanted(this) || homeOnly(this) || homeBlock || buttonsChanged() || Doors.on(this)) start() else stop()
        if (wanted(this)) addOverlay() else removeOverlay()
        mapKeys()
        dot?.refresh()
    }

    // ------------------------------------------------------------------ knappene ved joysticken

    @Volatile private var scrollKeyAt = 0L
    @Volatile private var allowCarUntil = 0L

    /** Scrolleknappen (0x32 opp / 0x33 ned) og Hjem (0x34: 1 ned, 2 holdes, 0 slipp). */
    private fun onCarButton(code: Int, state: Int) {
        if (code == 0x34 && phoneWindow?.isOpen == true) main.post { phoneWindow?.close() }
        if (state == 1 && (code == 0x34 || code == 0x2a)) { main.removeCallbacks(phoneLater); main.post { hangUp.otherButton(); hangUpOpen.forget() } }     // Hjem og Meny gjelder det siste du ba om
        val now = SystemClock.elapsedRealtime()
        Hub.userActiveAt = now
        when (code) {
            // På hovedtråden, som tidtakeren for ett/to trykk (kodegjennomgang 13. desember)
            0x2a -> main.post { if (state == 1) recent.add(now, "Menu"); if (!wakePress(0x2a, state)) onMenu(state) else if (state == 0) menuButton.forget() }
            0x32, 0x33 -> {
                scrollKeyAt = now
                if (state == 1) main.post { recent.add(now, if (code == 0x32) "scroll up" else "scroll down") }
                if (state == 1 && wanted(this)) main.post { scroll(ScrollQueue.Swipe(code == 0x32, 0.3f)); scrollHoldStart(code == 0x32) }
                if (state == 0) main.post { scrollHoldStop() }
            }
            // Hjem: ett trykk, to trykk og hold – fritt valgt (Settings → Joystick → Car buttons)
            0x34 -> { homeKeyAt = now; main.post {
                if (state == 1) { recent.add(now, "Home"); lightEnd("Home"); markWindow?.close(MarkSession.End.HOME) }
                if (!wakePress(0x34, state)) { if (state == 1) { homeInReverse = reverseNow; homeInTail = flow.early && Reversing.camera; homeClosesWindows() }; homeButton.on(state) } else if (state == 0) homeButton.forget()
            } }
        }
    }

    /**
     * Hjem trykket ned: lukk alt CarLink viser oppå – innstillinger, appmenyen, app-veksleren, telefonmenyen (også over andre apper),
     * varsel-vinduet og menyer. Dørvarselet får stå (eier, 20. desember 2026). Samtalevinduet skjules under en samtale, men ikke
     * mens det ringer (eier, 20. desember 2026, 3.1.6); telefonknappen på hjemmeskjermen eller svarknappen på rattet henter det.
     * Hjem gjør ellers det samme som før.
     */
    private fun homeClosesWindows() {
        if (!homeClosesAll(this)) return
        val closed = ArrayList<String>()
        if (callWindow?.hideDuringCall() == true) closed += "call window (the call goes on)"
        if (phoneWindow?.isOpen == true) { phoneWindow?.close(); closed += "phone window" }
        if (notifWindow?.showing == true) { notifWindow?.hide(); closed += "notification" }
        ReceiverActivity.shown?.get()?.takeIf { !it.isFinishing }?.let { closed += it.closeAllWindows() }
        if (closed.isNotEmpty()) AppLog.i("joystick", "Home closed: ${closed.joinToString()}")
    }

    /**
     * Skal ett trykk på Meny være Tilbake? Ja i andre apper og når noe ligger oppå CarLinks hjemmeskjerm (eller kartet/musikken vises);
     * nei på selve hjemmeskjermen – der virker Meny som før (eier, 20. desember 2026) – og i bilens eget system ([ButtonRules.menuIsCars]).
     */
    private fun menuIsBack(pkg: String?): Boolean = ButtonRules.menuIsBack(menuBack(this), pkg, packageName,
        popupOpen = markWindow?.isOpen == true || phoneWindow?.isOpen == true || notifWindow?.showing == true,
        carlinkAtHome = if (pkg == packageName) ReceiverActivity.shown?.get()?.takeIf { !it.isFinishing }?.atHomeScreen() else null)

    /** Meny som Tilbake: CarLinks egne vinduer over andre apper lukkes først, ellers Androids egen Tilbake. */
    private fun menuBackNow(from: String?) {
        val what = when {
            markWindow?.isOpen == true -> { markWindow?.back(); "one step back in «What is wrong?»" }
            phoneWindow?.isOpen == true -> { phoneWindow?.close(); "closed the phone window" }
            notifWindow?.showing == true -> { notifWindow?.hide(); "closed the notification" }
            else -> { sendBack(); "Back" }
        }
        AppLog.i("joystick", "Menu button: one press in ${from ?: "?"} (not the home screen) → $what")
    }

    /** Bilens system på forespørsel. */
    fun openCarSystemNow() {
        allowCarUntil = SystemClock.elapsedRealtime() + 6000
        openCarSystem()
    }

    /** Har knappene fått andre valg enn standard? Da må knappene leses selv om musa og vakten er av. */
    private fun buttonsChanged() = MenuButton.Press.entries.any { MenuButton.get(this, it) != it.default }

    /** «Tilbake» – som Androids egen tilbakeknapp. */
    fun back() = main.post { sendBack() }

    private var noFocusUntil = 0L
    private var backAt = -1_000_000L
    /**
     * Tilbake går til vinduet som har fokus. Mens joysticken brukes er det musas eget lag, som sendte det videre – til seg selv:
     * Tilbake gikk i ring, og det siste traff appen (loggen 11. desember 14:56). Laget slipper derfor fokus først.
     */
    private fun sendBack() {
        val now = SystemClock.uptimeMillis()
        if (now - backAt < 250) return
        backAt = now; noFocusUntil = now + 350
        lightEnd("went back")
        if (ReceiverActivity.shown?.get()?.takeIf { !it.isFinishing }?.backOnMapPage() == true) return
        main.removeCallbacks(dropFocus)
        val map = mapHeld
        if (!keyFocus && !map) { performGlobalAction(GLOBAL_ACTION_BACK); return }
        // Maps på musikksiden: tastevinduet slipper, Tilbake når Maps, og så tar det tastene igjen
        if (map) { mapBackAt = now; mapKeys(); main.postDelayed({ mapKeys() }, MapField.BACK_MS + 20) }
        if (keyFocus) setKeyFocus(false)
        main.postDelayed({ performGlobalAction(GLOBAL_ACTION_BACK) }, 120)
    }

    /** Bilens system, eller – er du allerede der (da knappen ble trykket) – tilbake til CarLink. */
    fun toggleCarSystem() {
        homeAsked = false                  // to trykk er et nyere ønske enn ett trykk under ryggingen
        if (buttonFromPkg == CAR_SYSTEM) {
            AppLog.i("joystick", "from the car system → CarLink")
            runCatching {
                startActivity(ReceiverActivity.intent(this)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    .putExtra("show", "home"))
            }
        } else {
            AppLog.i("joystick", "from ${buttonFromPkg ?: "?"} → the car system")
            allowCarUntil = SystemClock.elapsedRealtime() + 6000
            // Bilen kan ha sendt «Hjem» i samme øyeblikk – åpne bilens system rett etter
            main.postDelayed({ openCarSystem() }, 350)
        }
    }

    /** Appen som var fremme da knappen ble trykket ned (før bilens eget «Hjem» rakk å bytte). */
    @Volatile private var buttonFromPkg: String? = null

    /**
     * Meny- og Hjem-knappen: ett trykk, to trykk (innen 0,45 s) eller hold (bilens «holdes»-signal, eller
     * inne i over 0,65 s). Ett trykk venter 0,45 s for å se om det kommer et til – bare hvis to trykk har
     * en funksjon. Hvert trykk skrives i loggen med hvor lenge knappen var inne og om bilen sendte
     * «holdes»-signalet, så det kan ses hva bilen faktisk sender.
     */
    private var wakeCode = 0
    /**
     * Trykket som vekker den svarte skjermen, skal bare vekke. Da må også slippet av samme knapp overses – ellers ble
     * det regnet som «holdt inne» siden forrige trykk (loggen 9. desember: «held 38113 ms»).
     */
    private fun wakePress(code: Int, state: Int): Boolean {
        if (state == 1) wakeCode = 0
        if (black != null) {
            // Bare et nytt trykk vekker – ikke slippet av knappen som nettopp slo skjermen av («hold inne» = Screen off)
            if (state == 1) { wakeCode = code; main.post { hideBlack() } }
            return true
        }
        if (wakeCode != code) return false
        if (state == 0) wakeCode = 0
        return true
    }

    // Meny- og Hjem-knappen: se CarButton (flyttet ut i 3.3.3, oppdeling R2c – uendret)
    private val buttonHost = object : CarButton.Host {
        override val ctx get() = this@JoyMouseService
        override val main get() = this@JoyMouseService.main
        override fun front(): String? = topApp() ?: currentPkg ?: frontPkg()
        override fun menuIsBack(pkg: String?) = this@JoyMouseService.menuIsBack(pkg)
        override fun menuBackNow(from: String?) = this@JoyMouseService.menuBackNow(from)
        override fun pressedIn(pkg: String?) { buttonFromPkg = pkg }
        override fun run(v: String) = MenuButton.run(this@JoyMouseService, v, this@JoyMouseService)
        override fun homeLeftToCar() = this@JoyMouseService.homeWhileReversing()
        override fun cameraStays() = reverseNow || Reversing.known && !flow.early || flow.inR
        override fun menuIsCars(pkg: String?) = ButtonRules.menuIsCars(pkg, CAR_SYSTEM, windowOver = windowOpen() || callWindow?.showing == true)
        override fun windowOpen() = markWindow?.isOpen == true || phoneWindow?.isOpen == true || notifWindow?.showing == true
    }
    private val menuButton = CarButton(buttonHost, "Menu", MenuButton.Press.SHORT, MenuButton.Press.DOUBLE, MenuButton.Press.LONG, backOutsideHome = true)
    private val homeButton = CarButton(buttonHost, "Home", MenuButton.Press.HOME_SHORT, MenuButton.Press.HOME_DOUBLE, MenuButton.Press.HOME_LONG)

    private fun onMenu(state: Int) = menuButton.on(state)

    private fun openCarSystem() {
        allowCarUntil = SystemClock.elapsedRealtime() + 6000
        runCatching {
            val i = packageManager.getLaunchIntentForPackage(CAR_SYSTEM) ?: return
            startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    // Appen du var i sist (ikke CarLinks hjemskjerm, ikke bilens system)
    @Volatile private var lastAppPkg: String? = null
    @Volatile private var lastAppAt = 0L
    @Volatile private var homeKeyAt = 0L

    /** Gå tilbake til appen du var i (brukes når en pilknapp ved et uhell sendte deg ut av den). */
    private fun backToLastApp(why: String): Boolean {
        val app = lastAppPkg ?: return false
        val i = packageManager.getLaunchIntentForPackage(app) ?: return false
        AppLog.i("joystick", "$why → back to $app")
        if (Launch.mapPageFor(this, app, "back to the app before")) return true
        runCatching {
            startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        return true
    }

    // ---- Telefonsamtaler: de tas i bilens eget system, så bilskjermens telefonapp skal ikke bli liggende på skjermen

    private var phoneScope: kotlinx.coroutines.CoroutineScope? = null
    private var callWindow: CallWindow? = null
    private var notifWindow: NotifWindow? = null

    /** Samtalevinduet (hvem, Svar / Legg på) over alt annet. Museprikken legges øverst igjen, så den ikke havner bak. */
    // ---- Åpen dør eller bagasjeluke
    private var doorWindow: DoorWindow? = null
    private var doorMask = -1

    /** Bilen melder hvilke dører som er åpne (0 = alle lukket). */
    fun doorsChanged(mask: Int) {
        if (mask == doorMask) return
        val before = maxOf(doorMask, 0)
        doorMask = mask
        AppLog.i("app", "doors: ${Doors.names(mask).joinToString().ifEmpty { "all closed" }}")
        val w = doorWindow ?: return
        if (mask == 0 || !Doors.on(this)) { w.hide(); return }
        if (black != null || Hub.parked.value) return
        if (mask and before.inv() != 0) markWindow?.close(MarkSession.End.DOOR)        // dørvarselet har første prioritet
        showDoors(mask and before.inv(), Reversing.known)
        // Like etter start kan meldingen om revers ha kommet før CarLink: bytt til den lille stripen hvis du rygger
        if (justStarted() && !Reversing.known) Reversing.ifReversing { if (doorMask > 0 && !w.strip) showDoors(0, true) }
    }

    private fun showDoors(opened: Int, reversing: Boolean) {
        if (doorMask <= 0 || !Doors.on(this)) return
        backCover?.away("the door message"); cameraCover?.away("the door message")
        doorWindow?.show(doorMask, opened, reversing) { if (overlay != null) { removeOverlay(); addOverlay(); dot?.refresh() } }
    }

    // ---- Revers: ryggekameraet får stå, og CarLink er tilbake med en gang bilen er ute av revers
    private var reverseNow = false
    /** Bilens eget system sto framme allerede før du rygget: da skal det stå etterpå også. */
    private var carBeforeReverse = false
    /** Hjem ble trykket ned mens det ble rygget. Bilen sender ikke «Hjem» til Android da (loggen 23. desember 15:54:28 og :35). */
    private var homeInReverse = false
    /** Ett trykk på Hjem over ryggekameraet: CarLinks hjemmeskjerm så snart bilen er ute av revers. */
    private var homeAsked = false
    /** Hjem ble trykket rett etter en tidlig retur: bilen svelger det fortsatt (kameraprogrammet er ikke ferdig). */
    private var homeInTail = false
    private val reverseTrace = ReverseTrace()
    private val flow = ReverseFlow()
    // Siste gir og reverssignal på lesetråden: bare endringer sendes til skjermtråden
    private var lastGear = 0
    private var lastSignal: Boolean? = null
    /** Sikringen passer på eller viser kameraet: da skal også et uendret gir (sendes når bremsen endres og hvert 17. sekund) til skjermtråden. */
    @Volatile private var gearRepeats = false
    /** Bremsepedalen i siste melding. null = ukjent. */
    @Volatile private var brake: Boolean? = null

    /** Ett trykk på Hjem i bilens eget bilde. Kameraet dekkes aldri: rygges det fortsatt, huskes trykket. */
    private fun homeWhileReversing() {
        if (homeInTail && !reverseNow && !flow.active) { AppLog.i("app", "Home pressed right after reversing → CarLink's home screen"); showHome(); return }
        if (!homeInReverse || buttonFromPkg != CAR_SYSTEM) return
        if (reverseNow || Reversing.known && !flow.early) {
            homeAsked = true
            AppLog.i("app", "Home pressed while reversing – the camera stays, CarLink's home screen comes when the car is out of reverse")
        } else { AppLog.i("app", "Home pressed just before the car was out of reverse → CarLink's home screen"); showHome() }
    }

    private fun showHome() = runCatching {
        startActivity(ReceiverActivity.intent(this)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION)
            .putExtra("show", "home"))
    }

    // Tre kilder, én avgjørelse (ReverseFlow, PLAN 2.39)
    private fun cameraSays(on: Boolean) {
        // I revers igjen før «ute av revers» rakk hit: kameraet skal stå, og ryggingen regnes som den samme
        if (!on && Reversing.camera) { AppLog.i("app", "out of reverse and straight in again – the camera stays"); return }
        val tail = flow.early
        val d = flow.camera(on)
        if (!on && tail) {
            AppLog.i("app", "camera program out of reverse, CarLink was already asked back: ${reverseTrace.cameraOut(SystemClock.elapsedRealtime())}")
            // Kom en dør eller en samtale i mellomtiden, ble den vist som under rygging ([Reversing.known])
            callWindow?.reversing = false
            doorsAfterReverse()
        }
        reverseDo(d)
    }

    /** [late]: meldingen er gammel. «R» er trygt å følge likevel, «ute av R» ikke. */
    private fun gearSays(g: Int, at: Long, late: Boolean) {
        reverseTrace.gear(g, at)?.let { AppLog.i("app", it) }
        reverseDo(flow.gear(if (late && g != CarFrames.GEAR_R) 0 else g), "the gear lever")
        if (flow.sure) steering.confirmed(SystemClock.elapsedRealtime())
    }

    /** Ute av revers: stripen bort. Er noe fortsatt åpent, kommer det vanlige varselet. */
    private fun doorsAfterReverse() { if (doorWindow?.strip == true) { if (doorMask > 0) showDoors(0, false) else doorWindow?.hide() } }

    private fun signalSays(on: Boolean, at: Long, late: Boolean) {
        if (on) blackUntilCamera(opening = false)          // kameraprogrammet åpner det selv nå
        reverseTrace.signal(on, at)?.let { AppLog.i("app", it) }
        reverseDo(flow.signal(if (late && !on) null else on), "the reverse signal")
    }

    /** Sikringen mot en feil eller tapt girmelding: er reverssignalet fortsatt på etter turen tilbake, og kan bilen være i R, vises kameraet igjen. */
    private val gearWrong = object : Runnable {
        override fun run() {
            if (!started || Hub.parked.value || !flow.watch || flow.active || flow.sure) return
            val since = SystemClock.elapsedRealtime() - gearLeftAt
            val on = brake
            val d = flow.overdue(on, since)
            if (d == ReverseFlow.Do.NOTHING) main.postDelayed(this, ReverseFlow.AGAIN_MS)
            else reverseDo(d, "the check after $since ms, brake ${if (on == null) "unknown" else if (on) "on" else "off"}")
        }
    }
    private var gearLeftAt = 0L
    private val steering = ReverseSteering()
    /** Rattvinkelen, mens sikringen passer på. */
    private fun steeringSays(at: Long, same: Boolean) {
        if (flow.watch && !flow.active && steering.message(at, same, flow.sure)) reverseDo(flow.beats(), steering.why(flow.sure))
    }
    /** Forrige rattvinkel (bare lesetråden). */
    private var lastAngle = -1

    /** [by]: hva som utløste det, til loggen. */
    private fun reverseDo(d: ReverseFlow.Do, by: String = "the camera program") {
        // Først av alt: ingenting svart over kameraet
        if (d == ReverseFlow.Do.BEGIN || d == ReverseFlow.Do.REOPEN || d == ReverseFlow.Do.KEEP) backCover?.reverse()
        if (d == ReverseFlow.Do.BACK || d == ReverseFlow.Do.BACK_EARLY) cameraCover?.away("the car being out of reverse")
        Reversing.held = flow.held
        gearRepeats = flow.rescue || flow.watch
        if (d != ReverseFlow.Do.NOTHING) { main.removeCallbacks(gearWrong); main.removeCallbacks(cameraUnseen) }
        if (d != ReverseFlow.Do.NOTHING && flow.watch) {
            gearLeftAt = SystemClock.elapsedRealtime(); steering.left(gearLeftAt)
            main.postDelayed(gearWrong, ReverseFlow.RESCUE_MS)
        }
        when (d) {
            ReverseFlow.Do.NOTHING -> Unit
            ReverseFlow.Do.BEGIN -> { cameraSeen.forget(); reverseChanged(true); main.postDelayed(cameraUnseen, CameraSeen.UNSEEN_MS) }
            ReverseFlow.Do.BACK_EARLY -> reverseChanged(false, by)
            ReverseFlow.Do.BACK -> reverseChanged(false, by)
            ReverseFlow.Do.REOPEN -> {
                if (flow.rescue && by != "the reverse signal") AppLog.w("app", "SAFETY: the gear says out of reverse, but the car's reverse signal is on (${reverseTrace.since(SystemClock.elapsedRealtime())}) – opening the camera again ($by)")
                else AppLog.i("app", "in reverse again before the camera program was done ($by) – opening the camera")
                reverseChanged(true, again = true)
                openCamera(force = true)
            }
            ReverseFlow.Do.KEEP -> {
                AppLog.i("app", "the camera program says out of reverse, but the car is still in R – the camera stays")
                openCamera(force = true)           // kameraprogrammet lukker sitt vindu selv samtidig
            }
        }
        coverNoise()
        if (d == ReverseFlow.Do.BEGIN || d == ReverseFlow.Do.REOPEN) backCover?.prepare()
        if (d == ReverseFlow.Do.BACK || d == ReverseFlow.Do.BACK_EARLY) backCover?.drop()      // ble den ikke brukt, trengs den ikke
        if (flow.held) { main.removeCallbacks(heldCheck); main.postDelayed(heldCheck, 1000) }
    }

    private var noiseCover: NoiseCover? = null
    /** Svart fra kameraet slås av til CarLink er tegnet (PLAN 2.41). */
    @Volatile private var backCover: BlackCover? = null
    /** Bare når CarLink selv hentes, og ikke når en samtale eller en åpen dør alt vises der: de skal aldri dekkes. */
    private fun blackUntilCarLink() { if (!callShown && !(doorMask > 0 && Doors.on(this))) backCover?.show() }
    /** Svart fra reverssignalet til ryggekameraet er framme. */
    @Volatile private var cameraCover: CameraCover? = null
    /** Ikke når bilens bilde alt står der, mens bilens startbilde vises, med svart skjerm, eller når en samtale eller en åpen dør vises: de skal aldri dekkes. */
    private fun blackUntilCamera(opening: Boolean) {
        if (currentPkg == CAR_SYSTEM || SystemClock.elapsedRealtime() < Hub.introUntil || Hub.parked.value || black != null || callShown || doorMask > 0 && Doors.on(this)) return
        cameraCover?.show(opening)
    }
    /** Støyen øverst i ryggebildet (PLAN 2.40): spørres når ryggingen eller appen som er framme, endrer seg. */
    private fun coverNoise() { noiseCover?.update(flow.active && Reversing.known && !Hub.parked.value, cameraInFront()) }

    private val cameraSeen = CameraSeen()
    /** Står bilens vindu fremme? [currentPkg] alene kan ta feil når CarLink selv åpnet kameraet, se [CameraSeen]. */
    private fun cameraInFront() = cameraSeen.inFront(currentPkg == CAR_SYSTEM)

    /** Noe meldte et vindu mens kameraet CarLink åpnet, står der: er det over eller under? */
    private val cameraStill = Runnable {
        if (!flow.active || currentPkg == CAR_SYSTEM || !cameraSeen.other()) return@Runnable
        if (topApp() == CAR_SYSTEM) { AppLog.i("app", "$currentPkg was reported, but the camera is still in front"); currentPkg = CAR_SYSTEM }
        else { cameraSeen.covered(); coverNoise() }
    }

    /** Vanlig rygging, og hendelsen om kameravinduet uteble: se etter én gang. Åpner aldri kameraet og henter aldri fram noe. */
    private val cameraUnseen = Runnable {
        if (!started || !flow.active || Hub.parked.value || !cameraSeen.missing(currentPkg == CAR_SYSTEM)) return@Runnable
        val top = topApp()
        if (top == CAR_SYSTEM) { cameraSeen.foundUnseen(); cameraWithoutEvent() }
        else AppLog.w("app", "reversing, but the camera's window was neither reported nor found (in front: ${top ?: "?"}) – nothing is done")
    }

    /**
     * Kontrollen fant kameraet, men hendelsen om vinduet kom aldri: gjør det samme som den ville gjort. Turen ut av R går så i [reverseChanged] som
     * ellers. «Sto der fra før» ble avgjort da ryggingen begynte, Hjem i R og døren ser ikke på dette, og en samtale flytter aldri kameraet i R ([leavePhone]).
     */
    private fun cameraWithoutEvent() {
        val now = SystemClock.elapsedRealtime()
        AppLog.i("app", "the camera's window was never reported (showing: ${currentPkg ?: "?"}) – taken as in front from now")
        if (now >= allowCarUntil) { carCameAt = now; beforeCar = currentPkg }
        currentPkg = CAR_SYSTEM
        if (black != null && blackPkg != CAR_SYSTEM && SystemClock.uptimeMillis() - blackAt > 1500) { AppLog.i("screen", "waking: the camera came up"); hideBlack() }
        cameraCover?.camera()
        LocalResume.carSystemShown()
        coverNoise()
    }

    /** Så lenge kameraet bare står på bilens eget ord: er bilen stille, bestemmer kameraprogrammet igjen. */
    private val heldCheck = object : Runnable {
        override fun run() {
            if (!flow.held || !started) return
            if (Hub.parked.value || SystemClock.elapsedRealtime() - bus.lastLineAt > 10_000) {
                AppLog.i("app", "no signals from the car while the camera was kept – the camera program decides")
                synchronized(carState) { lastGear = 0; lastSignal = null }; Reversing.backing.gear(0)
                reverseDo(flow.carSilent())
            } else { if (cameraCheck == null) openCamera(force = false); main.postDelayed(this, 1000) }
        }
    }

    private var cameraCheck: Runnable? = null
    private var cameraAskedAt = -1_000_000L
    /**
     * Ryggekameraet fram (bilens vindu, samme åpning som ble prøvd i bilen 26. desember). Rører ikke [allowCarUntil]: det ville hindret returen
     * etterpå. Er det ikke framme etter 0,5 s og bilen fortsatt i revers, åpnes det én gang til, da også med root.
     */
    private fun openCamera(force: Boolean) {
        if (!force && (topApp() ?: currentPkg) == CAR_SYSTEM) return    // står alt: en ny åpning gir et blink
        val asked = SystemClock.elapsedRealtime(); cameraAskedAt = asked
        cameraSeen.opened()
        val intent = packageManager.getLaunchIntentForPackage(CAR_SYSTEM)
        fun start() = runCatching { startActivity(intent!!.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION)) }
            .onFailure { AppLog.w("app", "could not open the camera: $it") }
        start()
        blackUntilCamera(opening = true)          // etter åpningen: kameraet skal aldri vente på den
        cameraCheck?.let { main.removeCallbacks(it) }
        fun look(): String? {
            val top = topApp()
            if (top == CAR_SYSTEM) { val first = cameraSeen.found(); if (first && currentPkg != CAR_SYSTEM) cameraWithoutEvent() }
            val front = top ?: currentPkg
            if (front == CAR_SYSTEM) AppLog.i("app", "camera in front ${SystemClock.elapsedRealtime() - asked} ms after it was asked for (checked)")
            return front
        }
        val check = Runnable {
            cameraCheck = null
            if (!flow.active) return@Runnable
            val front = look()
            if (front == CAR_SYSTEM) return@Runnable
            val again = Runnable { cameraCheck = null; if (flow.active) look() }          // bare se etter: kameraet åpnes ikke en tredje gang
            cameraCheck = again
            main.postDelayed(again, 500)
            cameraAskedAt = SystemClock.elapsedRealtime()
            AppLog.w("app", "the camera is not in front after ${SystemClock.elapsedRealtime() - asked} ms (showing: $front) – asking once more")
            start()
            intent?.component?.flattenToShortString()?.let { c ->
                Thread({ if (flow.active) Root.run("am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $c -f 0x10000000", 4) }, "carlink-camera").apply { isDaemon = true; start() }
            }
        }
        cameraCheck = check
        main.postDelayed(check, 500)
    }

    /** Til loggen: når det CarLink ba om etter ryggingen, faktisk vises. */
    private var backPkg: String? = null
    private var backAskedAt = 0L
    private fun reverseShown(pkg: String?) {
        if (backPkg == null || pkg != backPkg) return
        backPkg = null
        val now = SystemClock.elapsedRealtime()
        if (now - backAskedAt < 5000) AppLog.i("app", "after reversing: $pkg is showing ${now - backAskedAt} ms after it was asked for (${reverseTrace.since(now)})")
    }

    /** [by]: hva som avgjorde turen tilbake. [again]: i R igjen etter en tidlig retur – samme rygging, så «fremme fra før» gjelder fortsatt. */
    private fun reverseChanged(on: Boolean, by: String = "", again: Boolean = false) {
        callWindow?.reversing = on
        if (on) stopTyping("reversing")
        if (on) phoneWindow?.close(now = true)
        if (on) { markWindow?.close(MarkSession.End.REVERSING, now = true); hangUp.forget(); hangUpOpen.forget() }
        if (on) notifWindow?.hide()
        if (on) {
            uncover()
            if (reverseNow) return
            reverseNow = true
            homeAsked = false
            val t = SystemClock.elapsedRealtime()
            backPkg = null
            if (!again) reverseBeganAt = t
            if (!again) carBeforeReverse = ReverseRules.carBefore(currentPkg == CAR_SYSTEM, justStarted(), t - carCameAt, t - reverseBackAt)
            // Er noe åpent, skal du se det når du rygger – som en smal stripe, så kameraet er fritt
            if (doorMask > 0 && Doors.on(this)) showDoors(0, true) else doorWindow?.hide(now = true)
            AppLog.i("app", if (again) "reversing (again)" else "reversing")
            return
        }
        val had = reverseNow
        reverseNow = false
        doorsAfterReverse()
        if (had) AppLog.i("app", "out of reverse (showing: ${currentPkg ?: "?"})")
        if (had && by != "the camera program") AppLog.i("app", "out of reverse by $by: ${reverseTrace.since(SystemClock.elapsedRealtime())}")
        else if (had) AppLog.i("app", "camera program out of reverse: ${reverseTrace.cameraOut(SystemClock.elapsedRealtime())}")
        val asked = homeAsked; homeAsked = false
        // Er kameraet nettopp bedt om, er det på vei fram selv om det ikke har meldt seg ennå
        val reported = currentPkg == CAR_SYSTEM; val inFront = cameraInFront()
        cameraSeen.forget()
        if (had && inFront && !reported) AppLog.i("app", "the camera CarLink opened is still in front – ${currentPkg ?: "?"} was only reported under it")
        val carInFront = ReverseRules.cameraThere(inFront, had, SystemClock.elapsedRealtime() - maxOf(cameraAskedAt, reverseBeganAt))
        val after = ReverseRules.after(carInFront, asked, carBeforeReverse, SystemClock.elapsedRealtime() < allowCarUntil, callOn && !CarPhone.stayOn(this))
        if (after == ReverseRules.After.STAY) {
            if (had && inFront) AppLog.i("app", "out of reverse – the car's own system stays (in front before reversing: $carBeforeReverse, call: $callOn)")
            return
        }
        if (!prefs().getBoolean("replaceFactoryHome", true) || SystemClock.elapsedRealtime() < Hub.introUntil) return
        val now = SystemClock.elapsedRealtime()
        if (!had && now - reverseBackAt < 1500) return      // samme melding en gang til (en ny rygging skal alltid tilbake)
        reverseBackAt = now; backAskedAt = now; backPkg = packageName
        if (after == ReverseRules.After.HOME) { AppLog.i("app", "out of reverse → CarLink's home screen (Home was pressed)"); blackUntilCarLink(); showHome(); return }
        // Har kameraet ikke meldt seg ennå, er appen som sto der, fortsatt den nåværende
        val before = if (inFront) beforeCar else currentPkg
        val app = before?.takeIf { it != packageName && it != PHONE_APP && it != CAR_SYSTEM && it != SCREEN_SAVER && it !in otherHomes && it != "com.android.systemui" }
            ?.let { packageManager.getLaunchIntentForPackage(it) }
        // Sto vanlig Google Maps der (kartsiden fikk det ikke til), prøves kartsiden igjen
        if (app != null && before == Launch.MAPS && Launch.mapPageFor(this, before, "out of reverse")) { blackUntilCarLink(); AppLog.i("app", "out of reverse → CarLink"); return }
        if (app != null) backPkg = before
        AppLog.i("app", "out of reverse → ${if (app != null) before else "CarLink"}")
        if (app == null) blackUntilCarLink()
        runCatching {
            startActivity((app ?: ReceiverActivity.intent(this).addFlags(android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION))
        }
    }
    private var reverseBackAt = -1_000_000L
    /** Når kameraprogrammet sist meldte revers og åpnet kameraet. */
    private var reverseBeganAt = -1_000_000L

    private var phoneWindow: PhoneWindow? = null
    private var callShown = false

    /** Sier bilen at en samtale pågår? Og når pågikk den sist? */
    @Volatile private var carCall = false
    @Volatile private var lastCallAt = -1_000_000L
    /** Når bilen selv meldte at samtalen var slutt. Telefonen sier vanligvis fra først ([callChanged]), men ikke når den er frakoblet. */
    @Volatile private var carCallEndedAt = -1_000_000L

    /**
     * Legg på-knappen på rattet når du ikke er i en samtale: ett trykk åpner og lukker favoritter og siste samtaler (samme som
     * telefonikonet), to trykk og hold velges i Settings → Joystick → Car buttons (HangUpWheel, PLAN 2.45). Ringer det, er du i en
     * samtale eller la du nettopp på, gjør bilen bare det den alltid har gjort.
     */
    private val hangUpHost = object : HangUpWheel.Host {
        override fun now() = SystemClock.elapsedRealtime()
        override fun twoSet() = MenuButton.get(this@JoyMouseService, MenuButton.Press.HANGUP_DOUBLE) != "none"
        override fun holdSet() = MenuButton.get(this@JoyMouseService, MenuButton.Press.HANGUP_LONG) != "none"
        override fun stopped() = hangUpStopped()
        override fun afterCall(at: Long) = at - carCallEndedAt < 2500
        override fun menuOpen() = phoneMenuShown()
        override fun markOpen() = markWindow?.isOpen == true
        override fun closeMark(at: Long) { markWindow?.takeIf { it.isOpen && MarkRules.hangUpCloses(it.openedBy, at) }?.close(MarkSession.End.HANG_UP) }
        override fun phoneOn() = CarPhone.phoneOn(this@JoyMouseService)
        override fun toggleMenu() = phoneMenu()
        override fun menuIn(ms: Long) { main.postDelayed(phoneLater, ms) }
        override fun cancelMenu() = main.removeCallbacks(phoneLater)
        override fun limitIn(ms: Long) { main.postDelayed(hangUpLimit, ms) }
        override fun cancelLimit() = main.removeCallbacks(hangUpLimit)
        override fun two(f: MarkFacts, gapMs: Long) = hangUpRun(MenuButton.Press.HANGUP_DOUBLE, f, "gap $gapMs ms", f.at - gapMs)
        override fun hold(f: MarkFacts, heldMs: Long) = hangUpRun(MenuButton.Press.HANGUP_LONG, f, "held $heldMs ms", f.at)
        override fun log(text: String) = AppLog.i("buttons", text)
    }
    private val hangUp: HangUpWheel = HangUpWheel(hangUpHost)
    private val hangUpLimit: Runnable = Runnable { hangUp.limitTimer() }

    /** Det som var åpent da trykket begynte (bare for «Messages»). */
    private val hangUpOpen = HangUpMessages()
    private fun hangUpMessage(v: Int, f: MarkFacts?, at: Long, carAt: Long?) {
        if (v == 1 && f != null) hangUpOpen.press(f.at, if (black != null) HangUpMessages.Open.NOTHING else phoneMenuNow())     // bak svart skjerm ser du ikke menyen
        hangUp.message(v, f, at, carAt)
    }
    private fun phoneMenuNow(): HangUpMessages.Open = when (phoneWindow?.showing ?: ReceiverActivity.front?.phoneMenuShows) {
        null -> HangUpMessages.Open.NOTHING
        PhoneCard.Mode.CALLS -> HangUpMessages.Open.CALLS
        PhoneCard.Mode.MESSAGES -> HangUpMessages.Open.MESSAGES
        PhoneCard.Mode.NOTIFS -> HangUpMessages.Open.NOTIFS
    }

    /**
     * To trykk eller hold på Legg på: det som er valgt. Telefonmenyen, om den er åpen, lukkes først. [began] = når det første trykket kom.
     */
    private fun hangUpRun(p: MenuButton.Press, f: MarkFacts, how: String, began: Long) {
        val v = MenuButton.get(this, p)
        if (v == MenuButton.WRONG) { somethingWrong(f, how); return }
        AppLog.i("buttons", "hang-up: $how → ${MenuButton.label(this, v)}")
        if (buttonHost.cameraStays()) { AppLog.i("buttons", "hang-up: the camera stays, nothing is opened"); return }
        if (v == MenuButton.MESSAGES) { messages(hangUpOpen.act(f.at, began)); return }
        buttonHost.pressedIn(buttonHost.front())
        closePhoneMenu()
        if (v != "screenoff") { uncover(); if (black != null) hideBlack() }
        MenuButton.run(this, v, this)
    }

    /** «Messages»: som telefonmenyen – i CarLink når den er framme, ellers i vinduet over appen, så den blir stående. Aldri begge. */
    private fun messages(d: HangUpMessages.Do) {
        if (d == HangUpMessages.Do.CLOSE) { closePhoneMenu(); AppLog.i("buttons", "hang-up: messages closed (they were open when the press began)"); return }
        // Uten forbindelse åpnes de likevel, som telefonmenyen: da vises det som er lagret
        val off = if (!CarPhone.smsOn(this)) "«Messages button» is off in Settings → Phone"
            else if (Hub.connected.value && !CarPhone.allowed.value) "the phone does not share calls and messages" else null
        if (off != null) { AppLog.i("buttons", "hang-up: messages not opened – $off"); return }
        uncover()
        if (black != null) hideBlack()
        val a = ReceiverActivity.front
        if (a != null) phoneWindow?.close(now = true) else ReceiverActivity.shown?.get()?.takeIf { !it.isFinishing }?.closePhone()
        val ok = if (a != null) a.openMessages() else openPhoneWindow { it.show(PhoneCard.Mode.MESSAGES) }
        AppLog.i("buttons", "hang-up: messages " + if (!ok) "could not be opened" else if (a != null) "opened in CarLink" else "opened over ${currentPkg ?: "the app"}")
    }

    private fun closePhoneMenu() {
        phoneWindow?.close()
        ReceiverActivity.shown?.get()?.takeIf { !it.isFinishing }?.closePhone()
    }

    private fun phoneMenuShown() = phoneWindow?.isOpen == true || ReceiverActivity.front?.phoneMenuOpen == true

    /** Ett trykk på Legg på venter litt før telefonmenyen åpnes: kommer det ett til, er det to trykk (HangUpMenu). */
    private val phoneLater: Runnable = Runnable { hangUp.menuTimer() }

    private fun phoneMenu() {
        val w = phoneWindow
        if (w?.isOpen == true) { w.close(); return }
        val open = phoneMenuNow()
        if (open != HangUpMessages.Open.MESSAGES && !CarPhone.phoneOn(this)) return      // meldingene lukkes også når telefonknappen er skjult
        AppLog.i("buttons", "hang-up button, no call → phone menu")
        uncover()
        if (black != null) hideBlack()
        ReceiverActivity.front?.let { it.togglePhone(HangUpMessages.oneCloses(true, open)); return }
        openPhoneWindow()
    }

    /** Samtale (også rett etter), bilen av eller rygging: Legg på gjør bare det bilen alltid har gjort. */
    private fun hangUpStopped(): Boolean = callOn || carCall && SystemClock.elapsedRealtime() - lastCallAt < 30_000 || CarPhone.call.value != null ||
        Hub.parked.value || Reversing.known || SystemClock.elapsedRealtime() - lastCallAt < 2500

    // ---- «Noe er feil» (PLAN 2.13): to raske trykk på Legg på
    private var markWindow: MarkWindow? = null
    private val recent = RecentEvents()
    private var markX = 0; private var markY = 0

    /**
     * Klokken, stedet og hva som var fremme akkurat når trykket kom fra bilen. Tas på lesetråden: står skjermen fast, kommer trykkene
     * samtidig til skjermtråden, og da ville både klokkeslettet og avstanden mellom dem blitt feil.
     */
    private fun markFacts(): MarkFacts {
        val road = RoadWatch.speed.value; val music = Hub.localMedia.value
        return MarkFacts(java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date()), SystemClock.elapsedRealtime(),
            currentPkg, road.limit, road.sure, Hub.connected.value, Hub.loc.value, if (Hub.fusedActive()) Hub.fusedLocAt else Hub.remoteLocAt,
            music?.pkg, music?.playing == true, music?.positionMs ?: 0)
    }

    /** Det andre av to raske trykk: telefonmenyen fra det første bort igjen, tiden i loggen, og så vinduet. */
    private fun somethingWrong(f: MarkFacts, how: String) {
        closePhoneMenu()
        val s = MarkSession(if (f.showing == null) f.copy(showing = frontPackage()) else f, 0, how)
        AppLog.i("mark", s.first())
        recent.text(f.at)?.let { AppLog.i("mark", "${f.clock} last mouse and button events: $it") }
        if (kbChecks > 0) AppLog.i("mark", "keyboard check after a click, in the background: %d times, %.1f ms on average, %.1f ms at most"
            .format(java.util.Locale.US, kbChecks, kbSumUs / 1000.0 / kbChecks, kbMaxUs / 1000.0))
        val w = markWindow ?: wm?.let { m -> MarkWindow(this, m) { if (overlay != null) { removeOverlay(); addOverlay(); dot?.refresh() } } }?.also { markWindow = it }
        if (w == null) { s.end(MarkSession.End.FAILED)?.let { AppLog.i("mark", it) }; return }
        w.saveLog()
        uncover()
        if (black != null) hideBlack()
        w.open(s)
    }

    /**
     * Et trykk til listen over de siste hendelsene. Stedet utelates når det kunne røpet hva du skriver: med et tastatur framme, i
     * telefonmenyen og i telefonappen (numrene). Om et tastatur er framme, må Android spørres om; det gjøres i klikktråden, så
     * pekeren aldri venter på svaret.
     */
    private fun noteTouch(what: String, x: Float, y: Float, hit: String = "") {
        if (instance !== this) return   // tjenesten er stoppet: ikke start klikktråden på nytt
        val at = SystemClock.elapsedRealtime()
        val app = currentPkg?.substringAfterLast('.') ?: "?"
        val place = if (CarLinkKeyboard.showing || currentPkg == PHONE_APP || phoneWindow?.isOpen == true ||
            ReceiverActivity.front?.phoneMenuOpen == true) null
        else "${(x * 100 / screenW.coerceAtLeast(1f)).toInt()} % across, ${(y * 100 / screenH.coerceAtLeast(1f)).toInt()} % down"
        // Også når stedet allerede er utelatt: da kommer hendelsene i riktig rekkefølge i listen
        tapHandler().post {
            var where = place
            if (where != null) {
                val t0 = System.nanoTime()
                if (keyboardShown()) where = null
                val us = (System.nanoTime() - t0) / 1000
                main.post { kbChecks++; kbSumUs += us; if (us > kbMaxUs) kbMaxUs = us }
            }
            main.post { recent.add(at, "$what ${where ?: "(place not kept)"} in $app$hit") }
        }
    }
    // Hva spørsmålet om tastaturet koster (bare på skjermtråden); skrives i loggen sammen med de siste hendelsene
    private var kbChecks = 0
    private var kbSumUs = 0L
    private var kbMaxUs = 0L

    /** Simuleringen: to trykk på Legg på med 430 ms mellom, gjennom samme vei som rattknappen. */
    fun demoMark() {
        val f = markFacts()
        hangUpMessage(1, f, f.at, null); hangUpMessage(0, null, f.at + 100, null)
        main.postDelayed({ hangUpMessage(1, markFacts().copy(at = f.at + 430), f.at + 430, null); hangUpMessage(0, null, f.at + 530, null) }, 430)
    }

    /** Svarknappen på rattet: er et navn eller nummer markert (grønt) i telefonmenyen, ringes det (eier, 12. desember). */
    /** Telefonknappen eller svarknappen under en samtale: samtalevinduet fram igjen (3.1.6). Gir true når det gjorde det. */
    fun callWindowBack(how: String): Boolean {
        val w = callWindow ?: return false
        if (!w.hiddenInCall()) return false
        if (w.showAgain() && overlay != null) { Hover.away(); removeOverlay(); addOverlay(); dot?.refresh() }
        AppLog.i("phone", "call window shown again ($how)")
        return true
    }

    private fun wheelAnswer() {
        if (callOn || CarPhone.call.value != null) { callWindowBack("answer button"); return }
        val dial = PhoneCard.armed ?: return
        AppLog.i("buttons", "answer button → calling the marked contact")
        dial()
    }

    private fun openPhoneWindow(show: (PhoneWindow) -> Boolean = { it.open(PhoneCard.Mode.CALLS) }): Boolean {
        val w = phoneWindow ?: PhoneWindow(this, wm ?: return false).also { phoneWindow = it }
        if (show(w) && overlay != null) { removeOverlay(); addOverlay(); dot?.refresh() }
        return w.isOpen
    }

    /** Simuleringen: kortet slik det vises over andre apper. */
    fun demoPhone() { openPhoneWindow() }

    /** Simuleringen: stemmer lista musa nettopp fikk, med det som står på siden nå? Og hva hentingen kostet (skjermtråden + resten). */
    private fun demoPlaces(own: Int?, pageNs: Long, ns: Long) {
        demoFetches++; demoNs += pageNs + ns; demoPageNs += pageNs; demoMaxNs = maxOf(demoMaxNs, pageNs + ns)
        val t = tg; demoWindows = minOf(demoWindows, t.windows)..maxOf(demoWindows, t.windows); demoButtons = maxOf(demoButtons, t.boxes.size)
        val f = t.found ?: return; val over = f.over ?: return      // vinduet med siden er ikke blant dem Android ga
        if (demoListed++ == 0) demoFirst = SystemClock.uptimeMillis() - demoFrom
        val real = OwnPage.read(own)?.buttons.orEmpty().filter { Places.free(over, it) }
        demoWrong = maxOf(demoWrong, Places.wrong(f.mine, real))
    }
    private fun minOf(r: IntRange?, n: Int) = minOf(r?.first ?: n, n)
    private fun maxOf(r: IntRange?, n: Int) = maxOf(r?.last ?: n, n)
    private var demoWrong = 0; private var demoFetches = 0; private var demoNs = 0L; private var demoPageNs = 0L; private var demoMaxNs = 0L
    private var demoWindows: IntRange? = null; private var demoButtons = 0; private var demoListed = 0; private var demoFrom = 0L; private var demoFirst = -1L
    @Volatile private var demoAsked = 0; @Volatile private var demoStarted = 0

    /**
     * Simuleringen: tommelen hviler på stikka, så meldingene fra bilen kommer hele tiden. Da tar musa tastefokuset ([joyActive]), og det er en endring av
     * vinduene som får Android til å lage vinduslista på nytt. Uten dette går musa i simuleringen på en måte den aldri gjør i bilen.
     */
    fun demoStick(on: Boolean) = main.post { main.removeCallbacks(demoThumb); if (on) demoThumb.run() }
    private val demoThumb = object : Runnable { override fun run() { if (instance !== this@JoyMouseService) return; if (overlay == null) addOverlay(); joyActive(); main.postDelayed(this, 500) } }

    /**
     * Simuleringen: musa går over knappene på siden og stopper på hver ([most] av dem, jevnt fordelt), som i bilen. Skriver hvor mange av dem som lyste
     * da den sto der, hvor mange plasser i lista som ikke sto på siden, og hva hentingen kostet.
     */
    fun demoWalk(name: String, most: Int) = main.post {
        if (overlay == null) addOverlay()
        val all = OwnPage.read(OwnPage.window())?.buttons.orEmpty(); val n = minOf(most, all.size)
        val stops = (0 until n).map { all[it * all.size / n] }
        demoWrong = 0; demoFetches = 0; demoNs = 0L; demoPageNs = 0L; demoMaxNs = 0L
        demoWindows = null; demoButtons = 0; demoListed = 0; demoFrom = SystemClock.uptimeMillis(); demoFirst = -1L; demoAsked = 0; demoStarted = 0
        var lit = 0; var asked = 0; val dark = ArrayList<String>()
        // [late] = så lenge etter at det skulle lyst: et mørkt sted sees etter igjen i 0,8 s, så «kom sent» og «kom aldri» holdes fra hverandre
        fun go(i: Int, late: Int = 0) {
            if (i > 0) {
                val v = OwnPage.hit(cx, cy)
                if (v is Hover.Target) {
                    val on = Hover.on(v)
                    if (!on && late < 800) { main.postDelayed({ go(i, late + 50) }, 50); return }
                    asked++; if (on && late == 0) lit++ else dark += "%.0f,%.0f%s".format(cx, cy, if (on) "(after $late ms)" else "(never)")
                }
            }
            if (i == stops.size) {
                AppLog.i("mouse", "demo walk $name (page ${if (OwnPage.old) "from Android" else "read directly"}, safety net ${if (Hover.trusting) "off" else "on"}): $lit of $asked lit" +
                    " · worst list: $demoWrong places not on the page · $demoFetches fetches, mean %.1f ms (%.1f on the main thread), worst %.1f".format(java.util.Locale.US,
                        demoNs / 1e6 / maxOf(1, demoFetches), demoPageNs / 1e6 / maxOf(1, demoFetches), demoMaxNs / 1e6) +
                    " · page in the list $demoListed times, first after $demoFirst ms · asked $demoAsked, started $demoStarted, done $demoFetches · ${demoWindows?.let { "${it.first}–${it.last}" } ?: "no"} windows from Android, " +
                    "at most $demoButtons buttons · own window ${OwnPage.window()} · stick ${if (keyFocus) "in use" else "at rest"}" + if (dark.isEmpty()) "" else " · dark at ${dark.joinToString(" ")}")
                return
            }
            // Bort til midten av neste på 0,3 s, og stå i 0,4 s
            val x0 = if (tx < 0) 0f else tx; val y0 = if (ty < 0) 0f else ty; val b = stops[i]; val x1 = (b.l + b.r) / 2; val y1 = (b.t + b.b) / 2
            for (s in 1..10) main.postDelayed({ tx = x0 + (x1 - x0) * s / 10; ty = y0 + (y1 - y0) * s / 10; kick() }, s * 30L)
            main.postDelayed({ go(i + 1) }, 700)
        }
        go(0)
    }

    /** En ny notifikasjon: kortet øverst – ikke under samtale, rygging, eller når kortet er slått av. */
    private fun showNotif(n: CarNotifs.Notif) {
        val msg = n.conv.isNotBlank()      // en melding følger valget for meldinger, ikke klokkeknappens
        if (!CarNotifs.popupOn(this) || !(if (msg) CarPhone.smsOn(this) else CarNotifs.on(this)) || CarPhone.call.value != null || Reversing.known || Hub.parked.value) return
        if (markWindow?.isOpen == true) { AppLog.i("phone", "no card: «What is wrong?» is open"); return }
        if (msg && PhoneCard.showing(n.conv)) { AppLog.i("phone", "no message card: the conversation is open"); return }
        backCover?.away("a message card"); cameraCover?.away("a message card")
        if (notifWindow?.show(n) == true && overlay != null) { removeOverlay(); addOverlay(); dot?.refresh() }
        if (msg) AppLog.i("phone", if (notifWindow?.showing == true) "message card shown (${n.app}${if (n.more > 0) ", ${n.more} more" else ""})" else "message card could not be shown")
    }

    private fun showCall(c: CarPhone.Call?) {
        if (c != null) { phoneWindow?.close(); notifWindow?.hide(); markWindow?.close(MarkSession.End.CALL, now = true); hangUpOpen.forget() }
        lastCallAt = SystemClock.elapsedRealtime().takeIf { c != null || callShown } ?: lastCallAt
        if (c != null && !callShown) stopTyping("a call")
        callShown = c != null
        val call = c?.takeIf { CarPhone.windowOn(this) }
        if (call != null) { uncover(); backCover?.away("the call window"); cameraCover?.away("the call window") }
        if (call != null && black != null) hideBlack()
        // Prikken legges øverst igjen og er usynlig til stikka beveges: da skal det den sto på, ikke stå forstørret bak vinduet. Bare her: under en
        // samtale bruker trykk aldri det som lyser ([lightPage]). I de andre vinduene kan et trykk være på vei til knappen som lyser
        if (callWindow?.show(call) == true && overlay != null) { Hover.away(); removeOverlay(); addOverlay(); dot?.refresh() }
        callWindow?.reversing = Reversing.known
        callWindow?.updateShade()
    }

    /** Når bilens system sist kom fram uten at du ba om det, og hva som var fremme før. */
    private var carCameAt = -1_000_000L
    private var beforeCar: String? = null

    /** Appen som var fremme før telefonappen eller samtalen. */
    private var beforePhone: String? = null
    private var callOn = false

    private fun phoneAppShown() {
        val now = SystemClock.elapsedRealtime()
        if (!callOn) beforePhone = currentPkg
        if (!phoneBlock(this) || now - phoneUserAt < 8000) return
        // Vakten skulle ha stoppet den – den rakk det ikke
        AppLog.i("joystick", "the car screen's own phone app came up – going back")
        main.postDelayed({ leavePhone() }, 300)
    }

    // ---- Musikken under samtaler: bilens eget system tar lyden, og appen blir stående på pause (eier, 11. desember)
    private var musicBeforeCall: String? = null
    private var playingPkg = ""
    private var stoppedAt = -1_000_000L

    private fun musicSeen(m: Hub.Media?) {
        if (m?.playing == true && m.pkg.isNotBlank()) { playingPkg = m.pkg; if (!callOn) musicBeforeCall = null }   // i gang igjen: ikke prøv på nytt
        else if (playingPkg.isNotEmpty()) { stoppedPkg = playingPkg; stoppedAt = SystemClock.elapsedRealtime(); playingPkg = "" }
    }
    private var stoppedPkg = ""

    private val musicAfterCall = Runnable { playAfterCall(false) }
    private val musicAfterCallAgain = Runnable { playAfterCall(true) }

    private fun callMusic(on: Boolean) {
        LocalResume.call(on)
        main.removeCallbacks(musicAfterCall); main.removeCallbacks(musicAfterCallAgain)
        if (!on) { if (musicBeforeCall != null) { main.postDelayed(musicAfterCall, 2000); main.postDelayed(musicAfterCallAgain, 6000) }; return }
        if (musicBeforeCall != null) return          // ny samtale før musikken rakk å starte igjen
        // Spilte den nå, eller stoppet den akkurat i det samtalen kom? Hadde du pauset før, skal den forbli pauset.
        musicBeforeCall = playingPkg.ifEmpty { stoppedPkg.takeIf { it.isNotEmpty() && SystemClock.elapsedRealtime() - stoppedAt < 2000 } ?: "" }.ifEmpty { null }
    }

    private fun playAfterCall(last: Boolean) {
        val pkg = musicBeforeCall ?: return
        if (callOn) return
        if (last) musicBeforeCall = null
        if (Hub.parked.value) { musicBeforeCall = null; return }
        if (Hub.localMedia.value?.playing == true || Hub.remoteMedia.value?.playing == true) { musicBeforeCall = null; return }
        // Er lyden i bilen slått av, starter musikken når den slås på igjen
        if (mute.muted == true) { mute.pausedDuringCall(pkg); musicBeforeCall = null; return }
        AppLog.i("music", "the call is over – playing on")
        if (!MediaListener.controlPkg(pkg, "play")) LocalResume.playLast(this)
    }

    /** Telefonen sier fra når en samtale ringer eller starter, og når den er slutt. */
    private fun callChanged(on: Boolean) {
        if (on == callOn) return
        callOn = on
        lastCallAt = SystemClock.elapsedRealtime()
        callMusic(on)
        if (on) { markWindow?.close(MarkSession.End.CALL, now = true); hangUpOpen.forget() }
        AppLog.i("link", if (on) "phone call started (showing: ${currentPkg ?: "?"})" else "phone call ended (showing: ${currentPkg ?: "?"})")
        val stay = CarPhone.stayOn(this)
        if (on) {
            // Kom bilens system fram rett før telefonen rakk å si fra? Da er det appen før den som gjelder
            beforePhone = if (currentPkg == CAR_SYSTEM && SystemClock.elapsedRealtime() - carCameAt < 8000) beforeCar
                else if (currentPkg != PHONE_APP) currentPkg else beforePhone
            sendGuardFlags()
            if (stay) for (ms in longArrayOf(300, 1500, 4000)) main.postDelayed({ if (callOn) leavePhone() }, ms)
            return
        }
        main.postDelayed({ if (!callOn) sendGuardFlags() }, 4000)
        if (!phoneBlock(this) && !stay) return
        // Bilen kan bytte bilde litt etter at du har lagt på: sjekk to ganger
        main.postDelayed({ leavePhone() }, 700)
        main.postDelayed({ if (!callOn) leavePhone() }, 2500)
    }

    /** Vises telefonappen eller bilens eget system (og det gjorde det ikke før)? Tilbake til det du hadde på skjermen. */
    private fun leavePhone() {
        val front = currentPkg
        val back = beforePhone
        val leave = front == PHONE_APP && SystemClock.elapsedRealtime() - phoneUserAt > 8000 ||
            front == CAR_SYSTEM && back != CAR_SYSTEM && !Reversing.known && SystemClock.elapsedRealtime() >= allowCarUntil && (!callOn || CarPhone.stayOn(this))
        if (!leave) return
        val app = back?.takeIf { it != packageName && it != PHONE_APP && it != CAR_SYSTEM && it !in otherHomes }
            ?.let { packageManager.getLaunchIntentForPackage(it) }
        if (app != null && Launch.mapPageFor(this, back, "after the phone")) return
        AppLog.i("joystick", "after the phone → back to ${if (app != null) back else "CarLink"}")
        runCatching {
            if (app != null) startActivity(app.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            // CarLink står der du forlot den (hjemmeskjerm, kart, delt skjerm …)
            else startActivity(ReceiverActivity.intent(this)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
    }

    /** Bilens system åpnet av scrolleknappen: gå rett tilbake. (Ryggekamera og dobbel Hjem får være.) */
    private fun carSystemShown() {
        val now = SystemClock.elapsedRealtime()
        val arrow = now - scrollKeyAt < 2500
        AppLog.i("joystick", "car system shown (guard=${guardOk}, recent arrow=$arrow)")
        if (!homeOnly(this) || now < allowCarUntil || !arrow || Reversing.known) return
        // Vakten skulle ha stoppet dette – den rakk det ikke. Tilbake til appen du var i.
        if (!backToLastApp("car system after arrow button")) sendBack()
    }

    /** CarLinks hjemskjerm dukket opp rett etter en pilknapp (uten at du trykket Hjem): tilbake til appen. */
    private fun carLinkShown(cls: String?) {
        val now = SystemClock.elapsedRealtime()
        val sinceArrow = now - scrollKeyAt
        if (sinceArrow < 5000) AppLog.i("joystick", "CarLink came to front ${sinceArrow} ms after an arrow (from ${currentPkg}, ${cls?.substringAfterLast('.')})")
        val sinceBack = SystemClock.uptimeMillis() - backAt
        if (sinceArrow <= 3000 && sinceBack < 2000) AppLog.i("joystick", "you left with Back ${sinceBack} ms ago – staying in CarLink")
        if (!ButtonRules.undoJump(sinceArrow, now - homeKeyAt, sinceBack) || now < allowCarUntil) return
        if (lastAppPkg == null || currentPkg != lastAppPkg) return
        backToLastApp("home screen after arrow button")
    }

    // ---- Holde-rulling (eier, 20. desember 2026): holdes rulleknappen inne, ruller lista videre – raskere jo lenger du holder –
    // til du slipper. Ett trykk er som før. Kan slås av (Settings → Joystick → Car buttons).
    private var holdUp = false
    private var holdSteps = 0
    private val holdRun = object : Runnable {
        override fun run() {
            // Slipp-meldingen kom aldri (eller musa er av / skjermen av): stopp etter ~12 s
            if (holdSteps >= 50 || black != null || !wanted(this@JoyMouseService)) { scrollHoldStop(); return }
            if (holdSteps == 0) AppLog.i("joystick", "scroll button held – scrolling ${if (holdUp) "up" else "down"} until released")
            holdSteps++
            val k = (holdSteps / 6f).coerceAtMost(1f)            // de første par sekundene: fra rolig til raskt
            scroll(ScrollQueue.Swipe(holdUp, 0.3f + 0.12f * k, hold = true))
            main.postDelayed(this, (320 - 90 * k).toLong())
        }
    }

    private fun scrollHoldStart(up: Boolean) {
        main.removeCallbacks(holdRun)
        if (!prefs().getBoolean(SCROLL_HOLD, true)) return
        holdUp = up; holdSteps = 0
        main.postDelayed(holdRun, 420)
    }

    private fun scrollHoldStop() {
        main.removeCallbacks(holdRun); scrolls.released()
        if (holdSteps > 0) AppLog.i("joystick", "scroll button released after $holdSteps extra steps")
        holdSteps = 0
    }

    // Ett sveip om gangen (PLAN 1.16, se ScrollQueue)
    private val scrolls = ScrollQueue()
    private val scrollLog = Runnable { if (scrolls.idle()) scrolls.summary()?.let { AppLog.i("joystick", "scroll: $it") } }

    private fun scroll(s: ScrollQueue.Swipe) { scrolls.ask(s, SystemClock.uptimeMillis())?.let { swipe(it) } }

    private fun swipe(s: ScrollQueue.Swipe) {
        main.removeCallbacks(scrollLog)
        val id = scrolls.id
        fun done(ok: Boolean) {
            val next = scrolls.finished(ok, SystemClock.uptimeMillis(), id)
            if (next != null) swipe(next) else { main.removeCallbacks(scrollLog); main.postDelayed(scrollLog, 1000) }
        }
        val sent = scrollAtDot(s.up, s.share, object : GestureResultCallback() {
            override fun onCompleted(g: GestureDescription?) { done(true) }
            override fun onCancelled(g: GestureDescription?) { done(false) }
        })
        if (!sent) main.post { done(false) }
    }

    /** Gir false når Android ikke tok imot sveipet (da kommer det heller ikke noe svar). */
    private fun scrollAtDot(up: Boolean, share: Float, result: GestureResultCallback): Boolean {
        val x = if (cx >= 0) cx else screenW / 2
        val y = if (cy >= 0) cy else screenH / 2
        val d = (screenH * share)
        // Hold dra-bevegelsen unna kantene: et drag som starter helt nede ved kanten tolkes av
        // bilskjermen som «sveip opp = hjem», og et helt oppe som nedtrekksmenyen.
        val m = screenH * 0.14f
        // Draget starter der musa står (eier, 12. desember): før startet det et stykke over eller under, og sto musa øverst i en
        // liste, startet «rull opp» utenfor lista – da skjedde ingenting. Lista følger fingeren selv om den drar ut over kanten.
        val start = y.toFloat().coerceIn(m, screenH - m)
        val end = (if (up) start + d else start - d).coerceIn(m / 2, screenH - m / 2)
        // Rulle opp = fingeren drar nedover
        val p = Path().apply { moveTo(x, start); lineTo(x, end) }
        return runCatching {
            dispatchGesture(GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(p, 0, 220)).build(), result, main)
        }.getOrDefault(false)
    }

    // ------------------------------------------------------------------ taster fra bilen

    override fun onKeyEvent(e: KeyEvent): Boolean {
        if (!readerOn || !wanted(this)) return false
        // Bilens Tab/Enter kommer uten ekte enhet (sendt av CarInfoService) – de blokkeres,
        // så markeringen ikke hopper. Tastatur og rattknapper slipper igjennom.
        if (e.keyCode == KeyEvent.KEYCODE_TAB) return true   // ingen tastatur i bilen: Tab kommer alltid fra joysticken
        if (e.keyCode in mediaKeys && e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) AppLog.i("buttons", "media key ${KeyEvent.keyCodeToString(e.keyCode).removePrefix("KEYCODE_")}")
        val fromCar = InputDevice.getDevice(e.deviceId)?.let { it.isVirtual } ?: true
        if (fromCar && (e.keyCode == KeyEvent.KEYCODE_ENTER || e.keyCode == KeyEvent.KEYCODE_DPAD_CENTER)) return true
        return false
    }

    // ------------------------------------------------------------------ start / stopp

    private fun start() {
        if (readerOn) return
        readerOn = true
        bus.start()
        Thread({ voltageLoop() }, "carlink-voltage").apply { isDaemon = true; start() }
        if (!quietDone && !replaying) {
            quietDone = true
            // Mindre støy i systemloggen, så bilens meldinger kommer raskere fram når bilen slås på (se LogQuiet, 3.3.2)
            // I samme kjøring: bare bilskjermen demper musikken når Maps snakker (se DuckFilter, PLAN 2.22)
            Thread({
                val out = Root.run(LogQuiet.script() + "\n" + DuckFilter.script())
                AppLog.i("joystick", "quieter system log: ${out?.let { DuckFilter.others(it) } ?: "no root"}")
                AppLog.i("music", DuckFilter.report(out))
            },
                "carlink-quietlog").apply { isDaemon = true; start() }
        }
    }

    private var quietDone = false

    private fun stop() {
        readerOn = false
        bus.stop()
        runCatching { voltProc?.destroy() }
        voltProc = null
        removeOverlay(); mapKeys()
    }

    // ---- Batterispenningen: egen lesing med lav prioritet, så den aldri forsinker joysticken
    @Volatile private var voltProc: Process? = null
    private var lastVoltAt = 0L

    /** Bilen melder spenningen hvert 20. sekund. Tar med det siste som ligger i loggen, så tallet vises med en gang (høyst 2 min gammelt). */
    private fun voltageLoop() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
        while (readerOn) {
            runCatching {
                val p = ProcessBuilder("su", "-c", "sh").redirectErrorStream(true).start()
                voltProc = p
                // --pid: bare linjene fra Androids systemprosess sendes hit, ikke hele loggen
                p.outputStream.write(("set -- \$(pidof system_server)\nexec nice -n 10 logcat -b main -v epoch -T 1500 \${1:+--pid=\$1} -s SpdService-HandlerManager:I ${MapsVoice.SOURCES.joinToString(" ") { "$it:I" }}\n").toByteArray())
                p.outputStream.flush()
                p.inputStream.bufferedReader().useLines { lines -> for (l in lines) { if (!readerOn) break; voltage(l); systemKey(l); mapsVoice(l) } }
            }.onFailure { if (it !is java.io.IOException) AppLog.caught("joystick: voltage reader", it) }
            runCatching { voltProc?.destroy() }
            if (readerOn) runCatching { Thread.sleep(10_000) }
        }
    }

    // ---- Musikken når Google Maps snakker (PLAN 2.72): linjene kommer i samme leser som spenningen, vakten gjør jobben (GuardDuck)
    private val voice = MapsVoice()
    private var duckWhy = ""
    /** Har vakten fått jobben? Demper skjermen selv, sendes ingenting. */
    private var ducking = false
    @Volatile private var voiceAt = 0L

    private fun mapsVoice(line: String) {
        if (!MapsVoice.wants(line)) return
        val setting = runCatching { android.provider.Settings.System.getInt(contentResolver, MapsVoice.SETTING, -1) }.getOrDefault(-1)
        val said = voice.line(line, System.currentTimeMillis(), setting) ?: return
        val uid = if (said == MapsVoice.Said.TAKES) runCatching { packageManager.getApplicationInfo(PlayerState.YTM, 0).uid }.getOrDefault(-1) else 0
        val why = when {
            !voice.mine(setting) -> "off (the car screen turns the music down itself: ${voice.ratio(setting)} of 100)"
            !guardOk -> "off (no root helper)"
            uid < 0 -> "off (no YouTube Music)"
            else -> "on (the car screen does not: ${voice.ratio(setting)} of 100)"
        }
        if (why != duckWhy) { duckWhy = why; AppLog.i("music", "Maps voice: CarLink turns the music down: $why") }
        when {
            !why.startsWith("on") -> if (ducking) { ducking = false; tellGuard("DUCK X\n") }
            said == MapsVoice.Said.RELEASES -> if (ducking) tellGuard("DUCK 0\n")
            said == MapsVoice.Said.TAKES -> { ducking = true; voiceAt = MapsVoice.lineMs(line) ?: 0L; tellGuard("DUCK 1 $uid\n") }
        }
    }

    /** Svaret fra vakten: DOWN, HOLD, NEW, UP (med antall avspillere), ENDED eller ERR. */
    private fun duckSaid(s: String) {
        val n = s.substringAfter(' ', "")
        AppLog.i("music", "Maps voice: " + when (s.substringBefore(' ')) {
            "DOWN" -> "music down ($n player(s), ${System.currentTimeMillis() - voiceAt} ms after Maps took the sound)"
            "HOLD" -> "kept down, next sentence ($n player(s))"
            "NEW" -> "kept down, new song ($n player(s))"
            "UP" -> "music up ($n player(s))"
            "ENDED" -> "Maps never let go – the music came back by itself"
            else -> "could not turn the music down: $n"
        })
    }

    private var keyLogs = 0
    /** Taster bilens system melder fra om (musikk, volum …): til loggen, så knappene i bilen kan kobles til. Joystickens Tab/Enter tas ikke med. */
    private fun systemKey(line: String) {
        val k = line.indexOf("setKeyEvent codec="); if (k < 0 || "action = 0" !in line || keyLogs >= 80) return
        val code = line.substring(k + 18).trim().substringBefore(' ').toIntOrNull() ?: return
        if (code == KeyEvent.KEYCODE_TAB || code == KeyEvent.KEYCODE_ENTER) return
        val at = line.trim().substringBefore('.').toLongOrNull() ?: return
        if (System.currentTimeMillis() / 1000 - at > 10) return      // fra før CarLink startet
        keyLogs++
        AppLog.i("buttons", "car key: ${KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_")} ($code) · showing ${currentPkg ?: "?"}")
    }

    private fun voltage(line: String) {
        val k = line.indexOf("voltage="); if (k < 0) return
        val v = line.substring(k + 8).trim().toIntOrNull()?.takeIf { it in 50..200 } ?: return
        val at = line.trim().substringBefore('.').toLongOrNull() ?: return
        val age = System.currentTimeMillis() / 1000 - at
        if (at <= lastVoltAt || age > 1800) return
        lastVoltAt = at
        if (age <= 120) Hub.voltage.value = v
        // Også målinger fra like før CarLink startet – til batterigrafen i Diagnose
        if (age <= 10) BatteryLog.add(this, v) else BatteryLog.addEarlier(this, listOf(at to v))
    }

    // ---- Bilens signaler (joystick, knapper, dører): lesingen fra loggen er en egen del – se CarBusReader (3.4.0, R2e)
    private val bus = CarBusReader(object : CarBusReader.Host {
        override val main get() = this@JoyMouseService.main
        override fun onLine(line: String) = parse(line)
        override fun parked() = Hub.parked.value
        override fun carSilent(quietMs: Long): Boolean {
            // Ingen signaler, og skjermen viser ikke CarLink eller en app (bare systemet/hvileskjermen): bilen er av.
            // Natt til 12. desember våknet skjermen kl. 03:43 og CarLink sto aktiv til 12:07 uten at bilen var på.
            if (!Hub.parked.value && quietMs > 90_000 && (currentPkg == "com.android.systemui" || currentPkg == SCREEN_SAVER ||
                    !getSystemService(android.os.PowerManager::class.java).isInteractive)) {
                AppLog.i("app", "no signals from the car for ${quietMs / 1000} s and nothing on the screen – the car is off")
                setParked(true); return true
            }
            return false
        }
    })

    // ---- Simuleringen (bare i demomodus, aldri i bilen): spiller av et opptak av bilens meldinger gjennom nøyaktig samme
    // tolkning og handling som i bilen, med samme tid mellom meldingene. Brukes av tools/simulate.sh (avspilling på GitHub).
    @Volatile private var replaying = false
    @Volatile private var replayPositions = 0

    fun replay(file: java.io.File) {
        if (!DemoFeeder.active || replaying) return
        replaying = true; bus.paused = true
        Thread({
            AppLog.mirror = true
            val log = { m: String -> android.util.Log.i("CarLinkReplay", m); AppLog.i("replay", m) }
            var frames = 0; var steps = 0
            runCatching {
                val lines = file.readLines()
                log("start: ${lines.count { "rxData:" in it }} car messages")
                var prevT = -1.0; replayPositions = 0
                val t0 = SystemClock.elapsedRealtime()
                // Opptakets egen tid står først på linja; meldingen sendes videre uten den (den ville sett «for gammel» ut)
                for (l in lines) {
                    val t = l.trim().substringBefore(' ').toDoubleOrNull() ?: continue
                    if (prevT >= 0) { val ms = ((t - prevT) * 1000).toLong().coerceIn(0, 1200); if (ms > 0) Thread.sleep(ms) }
                    prevT = t
                    val step = l.substringAfter("CarLinkStep: ", "")
                    if (step.isNotEmpty()) { steps++; log("step $step"); continue }
                    val i = l.indexOf("rxData:"); if (i < 0) continue
                    bus.feed(l.substring(i))
                    frames++
                }
                log("done: $frames car messages, $steps steps, ${replayPositions} pointer positions, ${(SystemClock.elapsedRealtime() - t0) / 1000} s")
            }.onFailure { log("FAILED: ${it.javaClass.simpleName}: ${it.message}") }
            replaying = false; bus.paused = false
        }, "carlink-replay").apply { isDaemon = true; start() }
    }

    // ---- Play/pause i midtkonsollen slår bare av lyden i bilen: musikken settes på pause imens – se MutePause (3.3.3, R2d)
    private val mute = MutePause(this, main) { callOn }

    private val unknownKeys = HashMap<String, Int>()
    private val seenSignals = HashMap<Int, HashSet<String>>()
    private var wheelLogs = 0

    /**
     * Midtkonsollens knapper (eier, 11. desember: fram og tilbake virker ikke): ingen har sett hva de sender. Noter hvert nytt signal fra
     * bilen (høyst 12 per slag per start, bare de første tallene), utenom joysticken, rattvinkelen, dørene og skjermens versjonsnummer.
     */
    private fun newSignal(parts: List<String>, b: IntArray) {
        if (SystemClock.elapsedRealtime() - bus.startedAt < 800) return
        if (b[0] == 0x21) { if (b[3] == 1 && wheelLogs++ < 60) AppLog.i("buttons", "wheel button ${parts[2]}"); return }
        if (b[0] in CarFrames.KNOWN_FRAMES) return
        val s = parts.take(8).joinToString(" ")
        val seen = seenSignals.getOrPut(b[0]) { HashSet() }
        if (seen.size < 12 && seen.add(s)) AppLog.i("buttons", "car signal: $s")
    }

    private val carState = Any()
    /** Girspaken og bilens reverssignal (lesetråden): bare endringer til skjermtråden. En sen «ute av R» regnes som ukjent til neste melding. */
    private fun carReverse(b: IntArray, late: Boolean, line: String) {
        val g = CarFrames.gear(b); val r = CarFrames.reverseSignal(b); val foot = CarFrames.brake(b)
        if (foot != null) brake = if (late) null else foot
        if (g != 0 || r != null || foot != null) cameraCover?.car(g, r, foot, late)       // rett herfra, som [backCover] under
        if (CarFrames.steering(b)) {
            val same = b[2] == lastAngle; lastAngle = b[2]
            if (gearRepeats) { val now = SystemClock.elapsedRealtime(); main.post { if (started) steeringSays(now, same) } }
        }
        if (g == 0 && r == null) return
        val at = SystemClock.elapsedRealtime()
        synchronized(carState) {
            // Før kameraprogrammet rekker å åpne kameraet, og bare på en fersk melding
            if (!late && !Reversing.known && MapLink.inField && (g == CarFrames.GEAR_R && lastGear != g || r == true && lastSignal != true))
                CarFrames.lineTime(line)?.let { MapLink.cameraComes(at - (System.currentTimeMillis() - it)) }
            // Rett herfra, ikke via skjermtråden: den kan være opptatt med å tegne CarLink
            if (g == CarFrames.GEAR_R || r == true && lastSignal != true) backCover?.reverse() else if (!late && (g != 0 || r == false)) backCover?.out()
            if (g != 0) Reversing.backing.gear(if (late && g != CarFrames.GEAR_R) 0 else g)
            if (g != 0 && (g != lastGear || gearRepeats)) { lastGear = if (late && g != CarFrames.GEAR_R) 0 else g; main.post { if (started) gearSays(g, at, late) } }
            if (r != null && r != lastSignal) { lastSignal = if (late && !r) null else r; main.post { if (started) signalSays(r, at, late) } }
        }
    }

    /** Én melding fra bilen. Hva den betyr, står i CarFrames (testet på ekte meldinger); her bestemmes hva CarLink gjør med den. */
    private fun parse(line: String) {
        val text = CarFrames.payload(line) ?: return
        frameTap?.invoke(text)
        val parts = text.split(' ')
        if (parts.size < 4) return
        val b = CarFrames.bytes(parts)
        bus.lastLineAt = SystemClock.elapsedRealtime()
        // Dører er like riktige om de er litt gamle. Joystick og knapper er det ikke.
        val late = bus.tooLate(line)
        carReverse(b, late, line)
        if (late && b[0] != 0x0a) return
        if (linkAtStart && !late && SystemClock.elapsedRealtime() - bus.startedAt > 800) { linkAtStart = false; startLinkLater() }
        if (atStart.waiting && !late && SystemClock.elapsedRealtime() - bus.startedAt > 800) main.post { carSignalAtStart() }
        // Ukjente knapper på rattet og ved joysticken (21 01/02 = volum opp/ned – bilen tar seg av det (eier, 14. desember),
        // 21 04 = svar, 21 05 = legg på, 21 10/11 = forrige/neste): skriv i loggen, så de kan tas i bruk
        if (CarFrames.unknownButton(b) && SystemClock.elapsedRealtime() - bus.startedAt > 800) {
            val k = "${parts[0]} ${parts[2]} ${parts[3]}"
            if ((unknownKeys[k] ?: 0) < 20) { unknownKeys[k] = (unknownKeys[k] ?: 0) + 1; AppLog.i("joystick", "unknown car button: $k") }
        }
        newSignal(parts, b)
        // Legg på på rattet: 21 02 05 XX (HangUpWheel). Svar, 21 02 04: ringer bare den som er markert i telefonmenyen (bilen ringer selv siste
        // nummer når den trykkes 2–3 ganger, så uten noe markert gjør CarLink ingenting).
        CarFrames.hangUpValue(b)?.let { v -> if (SystemClock.elapsedRealtime() - bus.startedAt > 800) {
            val f = if (v == 1) markFacts() else null; val at = f?.at ?: SystemClock.elapsedRealtime()
            val carAt = CarFrames.lineTime(line)
            main.post { hangUpMessage(v, f, at, carAt) }
        } }
        if (CarFrames.answer(b) && SystemClock.elapsedRealtime() - bus.startedAt > 800) main.post { wheelAnswer() }
        // Samtale i bilen: 2a 0a 0b … (07 ellers)
        CarFrames.inCall(b)?.let {
            if (it && !carCall) main.post { markWindow?.close(MarkSession.End.CALL, now = true); hangUpOpen.forget() }
            if (!it && carCall) carCallEndedAt = SystemClock.elapsedRealtime()
            carCall = it; if (it) lastCallAt = SystemClock.elapsedRealtime()
        }
        // Lyden i bilen: 2a 0a 07 00 XX – XX er volumet, pluss 0x80 når lyden er slått av (play/pause i midtkonsollen)
        CarFrames.muted(b)?.let { m -> if (m != mute.muted) main.post { mute.carMute(m) } }
        CarFrames.doors(b).let { d -> if (d >= 0) { val m = d and Doors.ALL; main.post { doorsChanged(m) } } }
        when (CarFrames.kind(b)) {
            // Trykk-melding (byte 8 = 0): ta fokus før bilens Enter kommer
            CarFrames.STICK_TOUCH -> if (wanted(this)) {
                val down = CarFrames.stickDown(b)
                main.post { joyActive(); if (down && SystemClock.elapsedRealtime() - bus.startedAt > 800) onPress(true) }
            }
            // Posisjon: 57 12 … byte 8 = 0x10, x i byte 12, y i byte 13
            // Lesetråden leverer bare tallene; all utregning og læring skjer på skjermtråden (R3, test 1): før delte de to
            // trådene pekerens tall og læringen uten lås
            CarFrames.POSITION -> if (wanted(this)) {
                lastFrameAt = SystemClock.elapsedRealtime()
                val x = b[12]; val y = b[13]
                main.post { joyActive(); onPosition(x, y) }
            }
            CarFrames.CAR_BUTTON -> if (SystemClock.elapsedRealtime() - bus.startedAt > 800) onCarButton(b[2], b[3])
            // Trykk: 22 02 10 01 = ned, 22 02 10 00 = opp
            CarFrames.STICK_PRESS -> if (wanted(this) && SystemClock.elapsedRealtime() - bus.startedAt > 800) {
                val down = b[3] == 1
                main.post { onPress(down) }
            }
        }
    }

    // ------------------------------------------------------------------ bevegelse

    private fun axis(v: Int): Float = ((v - 10) / 235f).coerceIn(0f, 1f)

    /** Stikkas posisjon fra bilen. Bare på skjermtråden. */
    private fun onPosition(x: Int, y: Int) {
        if (replaying) replayPositions++
        if (black != null) { if (shouldWake(x, y)) hideBlack(); return }
        lastRawX = x; lastRawY = y
        if (markWindow?.isOpen == true && (abs(x - markX) > 2 || abs(y - markY) > 2)) { markX = x; markY = y; markWindow?.used() }
        if (logging()) log("CAR pos x=$x y=$y")
        val l = learn
        l?.observe(x, y)
        val nx = l?.mapX(x) ?: axis(x)
        var ny = l?.mapY(y) ?: axis(y)
        // Bilens y-akse går motsatt vei av skjermen; «Inverted» snur den tilbake
        if (!prefs().getBoolean("joyInvertY", false)) ny = 1f - ny
        tx = nx * (screenW - 1)
        ty = ny * (screenH - 1)
        val now = SystemClock.uptimeMillis()
        motion.sample(now, tx, ty)
        speed = speed * 0.4f + hypot(tx - lastPx, ty - lastPy) / (now - posAt).coerceIn(20, 200) * 0.6f
        lastPx = tx; lastPy = ty; posAt = now
        kick(); main.removeCallbacks(settled); main.postDelayed(settled, 140)
    }

    // Farten på joysticken (skjermpunkter per ms): magneten slipper når du beveger deg raskt, og tar tak når du bremser
    @Volatile private var speed = 0f
    @Volatile private var posAt = 0L
    private var lastPx = 0f
    private var lastPy = 0f
    private val settled = Runnable { kick() }
    /** «Fast response» (Settings → Joystick → Pointer, 3.1.5): forutsigelse og fartstilpasset utglatting – se PointerMotion. */
    private val motion = PointerMotion()
    private fun fastResponse() = prefs().getBoolean(FAST, false)
    private fun fast() = speed > 1.2f && SystemClock.uptimeMillis() - posAt < 120

    /** Simuleringen: sett pekeren her. */
    fun demoPoint(x: Float, y: Float) = main.post { if (overlay == null) addOverlay(); tx = x; ty = y; lastHoverCheck = 0; kick(); main.postDelayed(settled, 500) }

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (tx < 0) { animating = false; return }
            val now = SystemClock.uptimeMillis()
            val refresh = refreshOnly; refreshOnly = false
            if (!refresh && now - lastHoverCheck > 300) { lastHoverCheck = now; requestTargets() }
            // Trykk: stikka flytter seg litt når den trykkes ned. Prikken holdes i ro der den var
            // like før trykket, helt til du tydelig drar (da blir det rulling).
            val fastMode = fastResponse()
            val dragAt = (learn?.dragThreshold() ?: 70f).let { if (fastMode) PointerMotion.dragThreshold(it) else it }
            if (pressed && !dragging && hypot(tx - rawPressX, ty - rawPressY) > dragAt && Build.VERSION.SDK_INT >= 26) {
                dragging = true; strokeX = downX; strokeY = downY; stroke = null
                dragHeldMs = SystemClock.uptimeMillis() - downAt
                log("DRAG start from %.0f,%.0f".format(downX, downY))
            }
            // «Fast response»: målet er der stikka trolig er nå (forutsagt mellom bilens meldinger), ellers siste melding som før
            val (px, py) = if (fastMode) motion.predict(now) else tx to ty
            when {
                pressed && !dragging -> { sx = downX - besideX; sy = downY - besideY }
                now < holdUntil -> { sx = holdX; sy = holdY }
                pressed -> { sx = px; sy = py; snapTarget = null }
                else -> snap(px, py)   // magnet mot nærmeste knapp
            }
            Hover.take(shown())
            if (cx < 0) { cx = sx; cy = sy }
            val dx = sx - cx; val dy = sy - cy
            val base = learn?.follow() ?: 0.45f
            val f = if (fastMode) PointerMotion.follow(base, if (now - posAt < 250) speed else 0f) else base
            cx += dx * f; cy += dy * f
            placeDot()
            record(now)
            if (logging()) log("FRAME raw=%.0f,%.0f target=%.0f,%.0f dot=%.0f,%.0f pressed=%s drag=%s snap=%s".format(
                tx, ty, sx, sy, cx, cy, pressed, dragging, snapTarget?.flattenToString() ?: "-"))
            if (pressed && dragging) dragUpdate()
            hoverUpdate()
            if (abs(dx) > 0.5f || abs(dy) > 0.5f || fastMode && motion.moving(now) || light.pending) {
                lastMoveAt = now
                Choreographer.getInstance().postFrameCallback(this)
            } else {
                animating = false
                main.removeCallbacks(fade); main.postDelayed(fade, 10_000)
            }
        }
    }

    // ---- Magneten «lys, ikke dra» (LightMagnet): bare på CarLinks hjemmeskjerm og menyer. Av, og alle andre steder: musa er som før.

    private val light = LightMagnet()
    private var lightOn = false
    /** Lista [light] har nå (nummeret på knappen gjelder bare den), eller null når magneten ikke gjaldt i det siste bildet. */
    private var lightTg: Targets? = null
    /** Så langt ved siden av prikken trykket går, når magneten avgjorde det. Prikken blir stående; under rulling følger fingeren den i samme avstand. */
    private var besideX = 0f; private var besideY = 0f

    private fun lightSetup() {
        val on = prefs().getBoolean(LightMagnet.KEY, false)
        if (on == lightOn) return
        lightOn = on; light.reset(); lightTg = null
        AppLog.i("joystick", "light magnet ${if (on) "on" else "off"}")
    }

    /** CarLinks egen side, når magneten gjelder der prikken er nå. Ellers null: under rygging, samtalevinduet, dørmeldingen og andre vinduer over siden. */
    private fun lightPage(t: Targets): Places.Found? {
        if (!lightOn || currentPkg != packageName) return null
        val f = t.found ?: return null
        if (reverseNow || flow.active || callShown || doorWindow?.showing == true || markWindow?.isOpen == true || notifWindow?.showing == true ||
            phoneWindow?.isOpen == true || CarLinkKeyboard.showing || collecting && SystemClock.uptimeMillis() - askedAt > 1500) return null
        return f.takeIf { it.clear(cx, cy) }
    }

    /** Ett bilde på CarLinks side: finn det som skal lyse, og la prikken gå dit stikka er. false = magneten gjelder ikke her. */
    private fun lightFrame(x: Float, y: Float): Boolean {
        val t = tg; val f = lightPage(t)
        if (f == null) { if (lightTg != null) { light.reset(); lightTg = null }; return false }
        lightTg = t
        snapTarget = t.mine.getOrNull(light.frame(SystemClock.uptimeMillis(), f.mine, cx, cy, fast()))
        sx = x; sy = y
        return true
    }

    /** Trykket på CarLinks side, eller null når magneten ikke gjelder der. Ved siden av prikken treffer det bare en knapp som virkelig lyser på skjermen. */
    private fun lightPress(now: Long, ax: Float, ay: Float): LightMagnet.Press? {
        val f = lightTg?.found ?: return null
        if (lightPage(tg) == null) return null
        val p = light.press(now, ax, ay, cx, cy)
        if (p.beside(f.mine.getOrNull(p.button)) == 0f) return p
        val v = OwnPage.hit(p.x, p.y)
        return if (v is Hover.Target && Hover.on(v)) p else LightMagnet.Press(-1, p.dotX, p.dotY, p.dotX, p.dotY)
    }

    // Til loggen: hvert trykk magneten avgjorde, og om du gikk rett tilbake (tegn på feil treff). Stedet utelates i telefonmenyen, som i [noteTouch]
    private var lightTold: String? = null
    private var lightAt = 0L
    private val lightKept = Runnable { lightEnd("kept") }
    private fun lightTap() {
        val b = snapTarget; val d = hypot(besideX, besideY)
        if (b == null || d == 0f) return
        lightEnd("next press")
        lightAt = SystemClock.uptimeMillis()
        lightTold = "light magnet: hit the lit button ${d.toInt()} px from the dot (${besideX.toInt()}, ${besideY.toInt()}), " +
            if (ReceiverActivity.front?.phoneMenuOpen == true) "place not kept" else "${b.width()}x${b.height()} at ${b.centerX()},${b.centerY()} on ${Perf.where()}"
        main.postDelayed(lightKept, 3000)
    }
    private fun lightEnd(how: String) {
        val t = lightTold ?: return
        lightTold = null; main.removeCallbacks(lightKept)
        AppLog.i("joystick", if (how == "kept") "$t · kept" else "$t · $how after ${SystemClock.uptimeMillis() - lightAt} ms")
    }

    private fun kick() {
        dot?.let { if (it.alpha < 1f) it.animate().alpha(1f).setDuration(120).start() }
        main.removeCallbacks(fade)
        if (!animating) { animating = true; Choreographer.getInstance().postFrameCallback(frame) }
    }

    private val fade = Runnable { if (!pressed) { dot?.animate()?.alpha(0f)?.setDuration(600)?.start(); snapTarget = null; light.reset(); Hover.away() } }

    private fun placeDot() {
        val d = dot ?: return
        d.translationX = cx - d.width / 2f
        d.translationY = cy - d.height / 2f
    }

    // ------------------------------------------------------------------ klikk og dra

    // Hvor prikken var de siste ~0,5 s (for å finne stedet like før trykket) – se PointerTrail
    private val trail = PointerTrail<Rect>()
    private var rawPressX = 0f
    private var rawPressY = 0f
    private var holdUntil = 0L
    private var holdX = 0f
    private var holdY = 0f

    // ------------------------------------------------------------------ musopptak (Settings → Joystick)

    private val recorder = MouseRecorder(this, main)

    fun startLog(seconds: Int) = recorder.start(seconds,
        "CarLink mouse log · ${Build.MODEL} · screen ${screenW.toInt()}x${screenH.toInt()} · snap=${prefs().getInt("joySnap", 1)} invertY=${prefs().getBoolean("joyInvertY", false)} fast=${fastResponse()} light magnet=${if (lightOn) "on" else "off"}")

    private fun logging() = recorder.on()

    private fun log(line: String) = recorder.log(line)

    /** Trykket treffer knappen som er valgt (lyser), selv om pekeren er litt utenfor. */
    private fun landOnButton(x: Float, y: Float): Pair<Float, Float> {
        if (trail.aim < 0 || prefs().getInt("joySnap", 1) == 0) return x to y
        val t = trail.aimTarget() ?: choose(trail.aimRawX(), trail.aimRawY(), null) ?: return x to y
        snapTarget = t
        return SnapLogic.land(box(t), x, y)
    }

    private fun record(now: Long) = trail.record(now, tx, ty, cx, cy, snapTarget)

    private fun onPress(down: Boolean) {
        Hub.userActiveAt = SystemClock.elapsedRealtime()
        if (black != null) {   // trykk vekker bare skjermen, klikker ikke (men ikke rett etter at den ble slått av)
            if (down && SystemClock.uptimeMillis() - blackAt > 1500) hideBlack()
            return
        }
        log("PRESS ${if (down) "down" else "up"} dot=%.0f,%.0f raw=%.0f,%.0f".format(cx, cy, tx, ty))
        if (cx < 0) return
        if (down) {
            if (pressed) return
            pressed = true; dragging = false; releasePending = false
            val now = SystemClock.uptimeMillis()
            val (ax, ay, slipNow) = trail.aimBefore(now, tx, ty, cx, cy)
            val lit = lightPress(now, ax, ay)
            if (lit != null) snapTarget = lightTg?.mine?.getOrNull(lit.button)
            val (px, py) = if (lit != null) lit.x to lit.y else landOnButton(ax, ay)
            besideX = if (lit != null) px - lit.dotX else 0f; besideY = if (lit != null) py - lit.dotY else 0f; lightHeld = lit != null
            downX = px; downY = py; downAt = now
            rawPressX = tx; rawPressY = ty
            cx = px - besideX; cy = py - besideY; placeDot()
            log("PRESS aims at %.0f,%.0f (slip so far %.0f)".format(px, py, slipNow))
            kick()
            dot?.setPressed(true)
        } else {
            if (!pressed) return
            pressed = false
            // Stikka spretter tilbake når den slippes: hold prikken der den var (etter rulling: der rullingen sluttet)
            holdX = cx; holdY = cy
            holdUntil = SystemClock.uptimeMillis() + (if (dragging) 450 else 250)
            log("RELEASE at %.0f,%.0f dragging=%s held=%dms".format(cx, cy, dragging, SystemClock.uptimeMillis() - downAt))
            dot?.setPressed(false)
            if (dragging) {
                main.post { noteTouch("drag to", cx, cy) }
                releasePending = true
                if (!strokeBusy) dragStep(end = true)
            } else {
                learn?.pressSlip(hypot(tx - rawPressX, ty - rawPressY) + 0f)
                val held = SystemClock.uptimeMillis() - downAt
                tap(downX, downY, if (held > 650) 900L else 60L)
                if (held <= 650) lightTap()
            }
        }
    }

    // Bom: nytt klikk like ved innen 1,5 s, eller Tilbake innen 2 s
    private var lastTapAt = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f
    private var lastTapPkg: String? = null
    private var lastTapJudged = true
    /** Til loggen ved bom: hvor langt det første klikket var fra nærmeste knapp, og om magneten holdt en knapp. */
    private var lastTapNearest = -1f
    private var lastTapSnapped = false
    /** Gjaldt magneten «lys, ikke dra» da knappen gikk ned ([lightHeld]), og ved det siste trykket? Det bedømmes først 1,6 s senere. */
    private var lightHeld = false
    private var lastTapLight = false
    private var lastTapWhy = ""
    private var missLogs = 0
    private var missLogDay = ""
    private val judgeHit = Runnable { if (!lastTapJudged) judged(corrected = false) }

    /** Siste trykk er avgjort: lær av det – bare når det var knapper å sikte på (TapRules). */
    private fun judged(corrected: Boolean) {
        lastTapJudged = true
        val v = TapRules.verdict(buttonsKnown = lastTapNearest >= 0f, corrected)
        TripCounts.tap(v == TapRules.Verdict.MISS)          // til turoppsummeringen (TripLog)
        if (TapRules.learns(v, lastTapLight)) learn?.tapResult(lastTapPkg, miss = v == TapRules.Verdict.MISS)
        if (corrected) log("LEARN $v in $lastTapPkg")
    }

    private fun judgeTap(x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        // Samme punkt igjen (under 10 px) er dobbelttrykk eller en app som er treg – ikke en bom
        val moved = hypot(x - lastTapX, y - lastTapY)
        if (!lastTapJudged && TapRules.triedAgain(now - lastTapAt, moved)) {
            judged(corrected = true)
            lightEnd("tapped again beside it")
            logMiss("tapped again", now - lastTapAt, x - lastTapX, y - lastTapY)
        } else if (!lastTapJudged) judged(corrected = false)
        main.removeCallbacks(judgeHit)
        lastTapAt = now; lastTapX = x; lastTapY = y; lastTapPkg = currentPkg; lastTapJudged = false
        val t = tg
        lastTapNearest = t.rects.minOfOrNull { dist(it, x, y) } ?: -1f; lastTapWhy = t.why
        lastTapSnapped = snapTarget != null; lastTapLight = lightHeld
        main.postDelayed(judgeHit, 1600)
    }

    private fun backAfterTap() {
        // Tilbake så raskt etter trykket er ikke et menneske som angrer
        if (SystemClock.uptimeMillis() - lastTapAt < 400) return
        if (!lastTapJudged && SystemClock.uptimeMillis() - lastTapAt < 2000) {
            main.removeCallbacks(judgeHit); judged(corrected = true)
            logMiss("pressed Back", SystemClock.uptimeMillis() - lastTapAt, null, null)
        }
    }

    /**
     * Én linje i CarLinks logg per bom, og per nytt trykk der ingen knapper var kjent (høyst 150 per dag), så det kan ses hvor og hvorfor:
     * appen, hvor på skjermen, hvor langt fra nærmeste knapp, hvor du trykket i stedet, og magneten.
     */
    private fun logMiss(how: String, afterMs: Long, dx: Float?, dy: Float?) {
        val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        if (day != missLogDay) { missLogDay = day; missLogs = 0 }
        if (missLogs++ >= 150) return
        val app = lastTapPkg?.substringAfterLast('.') ?: "?"
        val where = "at ${(lastTapX * 100 / screenW.coerceAtLeast(1f)).toInt()} % across, ${(lastTapY * 100 / screenH.coerceAtLeast(1f)).toInt()} % down"
        val near = when {
            lastTapNearest < 0f -> "windows: ${lastTapWhy.ifEmpty { "not read yet" }}"
            lastTapNearest == 0f -> "on a button"
            else -> "${lastTapNearest.toInt()} px from the nearest button"
        }
        val moved = if (dx != null && dy != null) " · 2nd tap ${dx.toInt().let { if (it >= 0) "+$it" else "$it" }},${dy.toInt().let { if (it >= 0) "+$it" else "$it" }} px" else ""
        val magnet = if (lastTapLight) "lights only" else listOf("off", "light", "strong").getOrElse(prefs().getInt("joySnap", 1)) { "?" }
        val what = if (lastTapNearest < 0f) "tap with no buttons known, not counted as a miss, in" else "miss in"
        AppLog.i("joystick", "$what $app ($how after ${afterMs} ms): first tap $where, $near$moved · " +
            "magnet $magnet${if (lastTapSnapped) " (held a button)" else ""}, learned boost ${"%.2f".format(learn?.boost(lastTapPkg) ?: 0f)}" +
            (if (fastResponse()) " · fast response" else ""))
    }

    // Siste vanlige klikk (for å angre et klikk øverst som trakk ned statuslinja)
    private var topTapX = 0f; private var topTapY = 0f; private var topTapAt = 0L

    /** Høyden på statuslinjas stripe øverst (77 punkter på bilskjermen). */
    private val barBand: Float by lazy {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        (if (id > 0) resources.getDimensionPixelSize(id) else 77).toFloat()
    }

    /**
     * Et vanlig klikk helt øverst (f.eks. i søkefeltet i Maps) kan trekke ned statuslinja (eier, 12. desember). Statuslinja skal bare
     * komme ved hold-og-dra: lukk den med en gang og klikk på nytt like under stripen, så klikket havner i feltet du siktet på.
     */
    /** Hvor lenge joysticken var holdt nede før draget startet. */
    private var dragHeldMs = 0L

    /**
     * Statuslinja får bare komme når du har holdt joysticken nede en liten stund (0,5 s) før du drar ned fra toppen (eier,
     * 12. desember). Alt annet – raske trykk, korte trykk og raske drag – lukker den med en gang.
     */
    private fun undoTopTap() {
        if (pressed && dragging && dragHeldMs >= 500) return
        // Bare når det var musa som trakk den ned: et raskt drag fra toppen, eller et vanlig klikk i stripen øverst. Andre
        // systemvinduer (dialoger du skal svare på) får stå (kodegjennomgang 13. desember).
        val quickDrag = pressed && dragging && downY < barBand
        val topTap = !pressed && !dragging && SystemClock.uptimeMillis() - topTapAt <= 1500 && topTapY < barBand
        if (!quickDrag && !topTap) return
        @Suppress("DEPRECATION") runCatching { sendBroadcast(android.content.Intent(android.content.Intent.ACTION_CLOSE_SYSTEM_DIALOGS)) }
        // Et vanlig klikk øverst (f.eks. søkefeltet i Maps): klikk på nytt like under stripen, så det havner i feltet
        if (quickDrag) { AppLog.i("app", "status bar closed again (drag from the top without holding first)"); return }
        val x = topTapX; val y = barBand + 6f
        topTapAt = 0L
        AppLog.i("app", "status bar came down after a tap at the top – closed it and tapped again just below")
        main.postDelayed({
            runCatching { dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(Path().apply { moveTo(x, y) }, 0, 60)).build(), null, null) }
        }, 250)
    }

    private fun tap(x: Float, y: Float, duration: Long) {
        if (duration < 300) { topTapX = x; topTapY = y; topTapAt = SystemClock.uptimeMillis() }
        // Trykk på CarLink-tastaturet er skriving, ikke bom (kodegjennomgang 13. desember: ble lært som bom i appen bak)
        // Knappene i Google Maps på musikksiden kjenner musa ikke (Android 9 forteller bare om hovedskjermen): trykk der er verken treff eller bom
        val inMaps = !CarLinkKeyboard.showing && MapLink.covers(x, y)
        if (duration < 300 && !CarLinkKeyboard.showing && !inMaps) judgeTap(x, y)
        log("TAP at %.0f,%.0f duration=%d".format(x, y, duration))
        val sendAt = { px: Float, py: Float ->
            runCatching {
                dispatchGesture(GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(Path().apply { moveTo(px, py) }, 0, duration)).build(), null, null)
            }; Unit
        }
        val send = { sendAt(x, y) }
        // Har prikk-laget tastefokus (for å stoppe bilens Tab/Enter), får ikke appen åpne tastaturet når du trykker i et tekstfelt:
        // Android avviser det («Ignoring showSoftInput», loggen 12. desember 20:49). Gi fokuset tilbake til appen først – bare ved
        // tekstfelt, så alle andre klikk går rett igjennom som før (eier, 12. desember).
        // 3.1.5: sjekken går gjennom vinduets knapper (opptil 0,3 s, bil-økten 20. desember 19:46:18) – nå i en egen tråd, så
        // pekeren og skjermen ikke står stille imens. Klikket sendes når svaret er klart, som før.
        // 3.17.0: siden skyves ned av statuslinja når appen får fokus. Klikket venter til feltet står stille, og treffer det der ([FieldTap]).
        val onKeys = CarLinkKeyboard.covers(y)
        if (!onKeys) { pressAt = SystemClock.uptimeMillis(); pressHow = "no field looked for"; if (!inWatched(x, y)) stopWatch() }
        if (!onKeys && fieldWait?.first?.same(x, y) == true) AppLog.i("keyboard", "pressed again while the field was on its way: one press is enough")
        else if (onKeys || !keyFocus) {
            if (!onKeys) { fieldWait = null; if (CarLinkKeyboard.showing) typing.sent(SystemClock.uptimeMillis()); watch?.sent(SystemClock.uptimeMillis()) }
            send()
        } else tapHandler().post {
            val hit = fieldAt(x, y, typing.held)
            main.post {
                pressHow = hit?.second ?: "no field found"
                when {
                    fieldWait?.first?.same(x, y) == true -> {}              // det forrige trykket er på vei til feltet
                    !keyFocus -> { fieldWait = null; send() }
                    hit != null -> { letGoAndTap(hit.first, x, y, sendAt); return@post }
                    // Mens du skriver, slippes tastene også når stedet ikke er kjent. Ellers er det en vanlig knapp: rett igjennom
                    !typing.press(SystemClock.uptimeMillis(), CarLinkKeyboard.showing, false, { setKeyFocus(false) }, { ms, go -> main.postDelayed(go, ms) }, send) -> send()
                }
                hit?.first?.recycle()
            }
        }
        // Etter at klikket er sendt, så det aldri venter på dette
        val hit = when { duration >= 300 || CarLinkKeyboard.showing -> ""; inMaps -> ", in Google Maps"; lastTapNearest < 0f -> ", no buttons known"; lastTapNearest == 0f -> ", on a button"
            else -> ", ${lastTapNearest.toInt()} px from a button" } + if (lastTapSnapped && duration < 300) " (${if (lastTapLight) "light magnet" else "magnet"})" else ""
        main.post { noteTouch(if (duration < 300) "tap" else "long press", x, y, hit) }
    }
    private var tapThread: android.os.HandlerThread? = null
    private var tapCheck: Handler? = null
    /** Klikktråden, laget første gang den trengs (bare fra skjermtråden). */
    private fun tapHandler(): Handler =
        tapCheck ?: android.os.HandlerThread("carlink-tap").also { it.start(); tapThread = it }.let { Handler(it.looper) }.also { tapCheck = it }

    /** Trykket som venter på at feltet står stille (bare skjermtråden). */
    private var fieldWait: Pair<FieldTap, AccessibilityNodeInfo>? = null
    // Til loggen: hvor lang tid fra trykket til tastaturet er framme, og hvordan feltet ble funnet
    private var pressAt = 0L
    private var pressHow = ""

    /** Laget slipper, feltet følges til det står stille, og det trykkes én gang der det er da. */
    private fun letGoAndTap(node: AccessibilityNodeInfo, x: Float, y: Float, sendAt: (Float, Float) -> Unit) {
        val r = Rect(); node.getBoundsInScreen(r)
        val f = FieldTap(box(r), x, y, SystemClock.uptimeMillis()); val wait = f to node
        main.removeCallbacks(dropFocus); setKeyFocus(false)
        noFocusUntil = SystemClock.uptimeMillis() + FieldTap.MAX_MS + 1500
        topTapAt = 0L                       // linja som kommer nå, er ikke dratt ned av klikket: ikke trykk en gang til
        fieldWait = wait
        val h = tapHandler()
        if (node.isEditable) watchField(node, true)          // på en knapp skal appen selv få flytte markøren
        fun look() {
            val now = if (node.refresh()) Rect().also { node.getBoundsInScreen(it) }.let { box(it) } else null
            if (!f.ready(SystemClock.uptimeMillis(), now)) { h.postDelayed({ look() }, FieldTap.STEP_MS); return }
            main.post {
                if (fieldWait !== wait) return@post               // du trykket et annet sted imens
                fieldWait = null
                val t = SystemClock.uptimeMillis(); val (px, py) = f.point()
                noFocusUntil = t + 1500; typing.sent(t); watch?.sent(t)
                pressHow += ", moved ${f.movedX},${f.movedY} px, pressed after ${t - pressAt} ms"
                // Ligger feltet under linja, kan det ikke berøres: da trykker Android på selve feltet
                if (py < barBand) h.post { if (!(node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK))) main.post { sendAt(px, py) } }
                else sendAt(px, py)
            }
        }
        h.postDelayed({ look() }, FieldTap.STEP_MS)
    }

    /**
     * Tekstfeltet der du klikker, og hvordan det ble funnet. Ser gjennom appvinduene (høyst 600 elementer). Står det ikke der, spørres appen hvilket felt
     * som har markøren: søkefeltet i YouTube Music ble ikke funnet på den første måten (bilen 28. desember 16:47:09). [any] = er det ikke et felt,
     * så det innerste elementet der (mens du skriver flytter siden seg også for dem).
     */
    private fun fieldAt(x: Float, y: Float, any: Boolean): Pair<AccessibilityNodeInfo, String>? = runCatching {
        val r = Rect(); var seen = 0; var inner: AccessibilityNodeInfo? = null
        fun here(n: AccessibilityNodeInfo): Boolean { n.getBoundsInScreen(r); return r.contains(x.toInt(), y.toInt()) }
        fun find(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (seen++ > 600 || !here(n)) return null
            if (n.isEditable) return AccessibilityNodeInfo.obtain(n)
            if (any) { inner?.recycle(); inner = AccessibilityNodeInfo.obtain(n) }
            for (i in 0 until n.childCount) { val c = n.getChild(i) ?: continue; val hit = find(c); c.recycle(); if (hit != null) return hit }
            return null
        }
        var hit: Pair<AccessibilityNodeInfo, String>? = null
        for (w in windows) {
            if (hit == null && w.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) w.root?.let { root ->
                hit = find(root)?.let { it to "field found among $seen elements" }
                if (hit == null && root.packageName != packageName) root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let { c ->
                    if (c.isEditable && here(c)) hit = c to "field found by its cursor ($seen elements without it)" else c.recycle()
                }
                root.recycle()
            }
            w.recycle()
        }
        if (hit != null) { inner?.recycle(); hit } else inner?.let { it to "not a field" }
    }.getOrNull()

    /** Er et tastatur framme på skjermen? Da skal ikke prikk-laget ta tastefokuset (da lukkes tastaturet). */
    private fun keyboardShown(): Boolean = runCatching {
        windows.any { w -> (w.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD).also { w.recycle() } }
    }.getOrDefault(false)

    private fun dragUpdate() {
        if (!strokeBusy) dragStep(end = false)
    }

    /** Hold-og-dra: en sammenhengende berøring som følger prikken (rulling i lister og kart). */
    private fun dragStep(end: Boolean) {
        if (Build.VERSION.SDK_INT < 26) return
        var toX = cx + besideX; var toY = cy + besideY
        if (abs(toX - strokeX) < 1f && abs(toY - strokeY) < 1f) toY = strokeY + 1f   // tom strek godtas ikke
        val path = Path().apply { moveTo(strokeX, strokeY); lineTo(toX, toY) }
        val s = runCatching {
            stroke?.continueStroke(path, 0, 40, !end) ?: GestureDescription.StrokeDescription(path, 0, 40, !end)
        }.getOrNull() ?: run { stroke = null; return }
        log("DRAG step %.0f,%.0f -> %.0f,%.0f end=%s".format(strokeX, strokeY, toX, toY, end))
        stroke = s; strokeX = toX; strokeY = toY; strokeBusy = true
        val ok = runCatching {
            dispatchGesture(GestureDescription.Builder().addStroke(s).build(), object : GestureResultCallback() {
                override fun onCompleted(g: GestureDescription?) = next()
                override fun onCancelled(g: GestureDescription?) { stroke = null; next() }
                private fun next() {
                    strokeBusy = false
                    if (end) { stroke = null; dragging = false; releasePending = false; return }
                    if (releasePending) dragStep(end = true) else if (pressed && dragging) dragStep(end = false)
                }
            }, main)
        }.getOrDefault(false)
        if (!ok) { strokeBusy = false; stroke = null }
    }

    // ------------------------------------------------------------------ hover (lyd og større prikk)

    /**
     * Knapper på skjermen akkurat nå (hentes ca. 3 ganger i sekundet mens prikken flyttes). [boxes] = de samme, klare til SnapLogic.
     * 3.0.1: hentes i en egen tråd. Før sto skjermtråden og ventet mens Android gikk gjennom alle knappene (loggen 12. desember 22:07:29:
     * pekeren sto i 1 s). Lista byttes ut i ett stykke når den er ferdig, så pekeren alltid ser en hel liste.
     */
    private class Targets(val rects: List<Rect>, val boxes: List<SnapLogic.Box>, val why: String = "", val found: Places.Found? = null, val windows: Int = 0) {
        /** Knappene på CarLinks egen side (samme rekkefølge som i [found]). Lages bare når magneten der er på. */
        val mine by lazy(LazyThreadSafetyMode.NONE) { found?.mine.orEmpty().map { Rect(it.l.toInt(), it.t.toInt(), it.r.toInt(), it.b.toInt()) } }
    }
    @Volatile private var tg = Targets(emptyList(), emptyList())
    private val targets: List<Rect> get() = tg.rects
    /** Drar du nå (det er rulling)? */
    val scrolling get() = pressed && dragging
    private var magnetThread: android.os.HandlerThread? = null
    private var magnet: Handler? = null
    @Volatile private var collecting = false
    private var askedAt = 0L
    /** Neste bilde er bare for å bruke en ny knappeliste: det henter ikke en ny (ellers ville hentingen aldri stoppe). */
    private var refreshOnly = false
    private var sx = -1f
    private var sy = -1f
    private var snapTarget: Rect? = null

    /** Be om en ny knappeliste (i magnettråden). Når den er klar, tegnes ett bilde til med den, så magneten bruker den med en gang. */
    private fun requestTargets() {
        if (collecting || instance == null) return
        val h = magnet ?: android.os.HandlerThread("carlink-magnet").also { it.start(); magnetThread = it }.let { Handler(it.looper) }.also { magnet = it }
        collecting = true; askedAt = SystemClock.uptimeMillis(); val asked = askedAt; demoAsked++
        // CarLinks egen side leses her, på skjermtråden: Androids mellomlager kan ha den forrige (se Places)
        val t0 = System.nanoTime(); val own = OwnPage.window(); OwnPage.big = bigArea(); val page = if (OwnPage.old) null else OwnPage.read(own); val pageNs = System.nanoTime() - t0
        h.post {
            val t1 = System.nanoTime(); demoStarted++
            try { tg = collectTargets(own, page) } finally { collecting = false }
            val ns = System.nanoTime() - t1
            main.post {
                Hover.listed(asked, tg.found)
                if (DemoFeeder.active) demoPlaces(own, pageNs, ns)
                if (tx >= 0 && !animating && (dot?.alpha ?: 0f) > 0f) {
                    refreshOnly = true; animating = true; Choreographer.getInstance().postFrameCallback(frame)
                }
            }
        }
    }

    private fun collectTargets(own: Int?, page: PagePlaces?): Targets {
        val seen = ArrayList<String>(8); var found: Places.Found? = null; var count = 0
        runCatching {
            val ws = windows ?: return@runCatching; count = ws.size
            found = Places.find(ws.sortedByDescending { it.layer }.asSequence().map { w ->
                val wb = Rect(); w.getBoundsInScreen(wb)
                Places.Window(w.id, box(wb)) { read(w, wb, seen) }
            }, own, page)
            ws.forEach { it.recycle() }
        }
        val boxes = found?.boxes.orEmpty()
        return Targets(boxes.map { Rect(it.l.toInt(), it.t.toInt(), it.r.toInt(), it.b.toInt()) }, boxes,
            if (boxes.isEmpty()) seen.joinToString(", ").ifEmpty { "no windows" } else "", found, count)
    }

    /** Knappene Android kjenner i vinduet [w], eller null når det skal hoppes over. */
    private fun read(w: android.view.accessibility.AccessibilityWindowInfo, wb: Rect, seen: ArrayList<String>): List<SnapLogic.Box>? {
        // Prikk-laget vårt (og andre overlegg) dekker hele skjermen, men har ingen knapper
        // CarLinks egne vinduer (samtale, telefonmeny, dørvarsel) har knapper og dekker appen bak – bare de som ikke
        // tar trykk (prikken, dempingen bak varsler) hoppes over (kodegjennomgang 13. desember)
        val root = w.root
        if (w.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY &&
            (root == null || root.contentDescription == PASSIVE)) { root?.recycle(); return null }
        // Til loggen når ingen knapper ble funnet («no buttons known»): hvilke vinduer som lå der, øverst først
        seen.add("${root?.packageName?.toString()?.substringAfterLast('.') ?: "no content"} type ${w.type} ${wb.width()}x${wb.height()}")
        val list = ArrayList<SnapLogic.Box>(256)
        if (root != null) { runCatching { collect(root, 0, list) }; root.recycle() }
        return list
    }

    private fun collect(n: AccessibilityNodeInfo, depth: Int, list: ArrayList<SnapLogic.Box>) {
        if (depth > 40 || list.size > 400 || !n.isVisibleToUser) return
        val r = Rect(); n.getBoundsInScreen(r)
        if (r.isEmpty) return
        if ((n.isClickable || n.isLongClickable) && r.width().toLong() * r.height() < bigArea()) list.add(box(r))
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            collect(c, depth + 1, list); c.recycle()
        }
    }
    /** Så store flater er ikke knapper (bakgrunnen, hele kartet). */
    private fun bigArea() = (screenW * screenH / 4).toLong()

    private fun box(r: Rect) = SnapLogic.Box(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())

    /**
     * Knappen et trykk her skal treffe (se SnapLogic). Av / Lett / Sterk bestemmer hvor langt unna. Sidelengs når den lenger:
     * joystickens faste hakk ligger rundt 190 punkter fra hverandre, så du kan ikke alltid stille pekeren akkurat der du vil.
     */
    private fun choose(x: Float, y: Float, current: Rect?): Rect? {
        val strong = prefs().getInt("joySnap", 1) == 2
        val b = learn?.boost(currentPkg) ?: 0f   // lært: sterkere magnet i apper der du bommer
        val range = (if (strong) 80f else 36f) * (1f + b)
        val side = if (prefs().getBoolean("joyClicks", true)) (if (strong) 130f else 95f) * (1f + b * 0.3f) else range
        val t = tg   // samme liste for valget og svaret
        val i = SnapLogic.pick(t.boxes, x, y, range, (range / side).coerceAtMost(1f), if (current == null) -1 else t.rects.indexOf(current))
        return t.rects.getOrNull(i)
    }

    private fun snap(x: Float, y: Float) {
        val level = prefs().getInt("joySnap", 1)
        if (lightFrame(x, y)) return
        sx = x; sy = y
        if (level == 0 || fast()) { snapTarget = null; return }
        val t = choose(x, y, snapTarget)
        snapTarget = t
        if (t == null) return
        // Trekk mot nærmeste punkt på knappen (inne på den: ingenting, så du kan sikte fritt)
        val (lx, ly) = SnapLogic.land(box(t), x, y)
        if (t.contains(x.toInt(), y.toInt())) return
        val pull = if (level == 2) 0.95f else 0.7f
        sx = x + (lx - x) * pull; sy = y + (ly - y) * pull
    }

    private fun dist(r: Rect, x: Float, y: Float): Float {
        val dx = maxOf(r.left - x, 0f, x - r.right)
        val dy = maxOf(r.top - y, 0f, y - r.bottom)
        return hypot(dx, dy)
    }

    /** Større prikk og en myk lyd når prikken kommer inn på en knapp. */
    private fun hoverUpdate() {
        val x = cx.toInt(); val y = cy.toInt()
        var found: Rect? = null
        for (t in targets) if (t.contains(x, y) && (found == null || t.width() * t.height() < found.width() * found.height())) found = t
        if (!pressed) snapTarget?.let { found = it }
        val key = found?.flattenToString()
        if (key != null && key != hoverKey) HoverSound.play(this)
        hoverKey = key
        dot?.setHot(found != null)
    }

    // ------------------------------------------------------------------ prikken

    /**
     * Det som skal lyse og vokse: knappen magneten har valgt. Med «Snap to buttons» på Off velger den ingen, og da er det knappen prikken står på.
     * Bare det som vises: trykket, prikken og lyden bruker [snapTarget] som før. I fart og under rulling vokser ingenting nytt, som med Light.
     */
    private fun shown(): Rect? = snapTarget ?: if (prefs().getInt("joySnap", 1) != 0 || pressed && dragging || fast()) null
        else tg.let { t -> t.rects.getOrNull(SnapLogic.under(t.boxes, cx, cy)) }

    private fun addOverlay() {
        if (overlay != null) return
        val w = wm ?: return
        val pt = Point(); @Suppress("DEPRECATION") w.defaultDisplay.getRealSize(pt)
        screenW = pt.x.toFloat(); screenH = pt.y.toFloat()
        val root = KeyEater(this).apply { contentDescription = PASSIVE }
        val d = DotView(this)
        root.addView(d, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        d.alpha = 0f
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT)
        @Suppress("DEPRECATION") run { root.systemUiVisibility = barsFlags() }
        runCatching { w.addView(root, lp); overlay = root; dot = d; overlayLp = lp; keyFocus = false }
        lightSetup()
    }

    // ---- Tastene mens Google Maps står på musikksiden. Kartets skjerm ligger øverst for Android 9, og fokus letes ovenfra: prikk-laget på hovedskjermen får aldri
    // tastene da. Et lite gjennomsiktig vindu på SELVE kartskjermen tar dem i stedet. Det tar ikke imot berøring, og Maps settes ikke på pause.
    private var mapEater: View? = null
    private var mapLp: WindowManager.LayoutParams? = null
    private var mapWm: WindowManager? = null
    private var mapDisplay: Int? = null
    private var mapBackAt = -1_000_000L
    private val mapHeld get() = mapLp?.let { it.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE == 0 } == true

    /** Vinduet følger [MapLink.keyDisplay], fokuset [MapField.holdsKeys]. */
    fun mapKeys() {
        val want = MapLink.keyDisplay?.takeIf { overlay != null }
        if (want != mapDisplay) {
            mapEater?.let { v -> runCatching { mapWm?.removeViewImmediate(v) } }
            mapEater = null; mapLp = null; mapWm = null; mapDisplay = want
            if (want != null) addMapEater(want)
        }
        val v = mapEater ?: return; val lp = mapLp ?: return
        val hold = MapField.holdsKeys(MapLink.inField, MapLink.ownKeys, SystemClock.uptimeMillis() - mapBackAt)
        if (hold == mapHeld) return
        lp.flags = lp.flags xor WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        runCatching { mapWm?.updateViewLayout(v, lp) }.onFailure { AppLog.w("map", "key window: could not be changed: ${it.javaClass.simpleName}") }
        if (hold) v.requestFocus()
    }

    private fun addMapEater(id: Int) = runCatching {
        val d = getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(id) ?: error("display $id not found")
        val ctx = createDisplayContext(d)
        val w = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val v = KeyEater(ctx, inMap = true).apply { contentDescription = PASSIVE }
        @Suppress("DEPRECATION") run { v.systemUiVisibility = barsFlags() }     // har vinduet fokus, bestemmer det om statuslinja vises
        val lp = WindowManager.LayoutParams(1, 1, TYPE_PRESENTATION,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT).apply { gravity = android.view.Gravity.TOP or android.view.Gravity.START; windowAnimations = 0; title = "CarLink map keys" }
        w.addView(v, lp)
        mapEater = v; mapLp = lp; mapWm = w
        AppLog.i("map", "key window placed on the map's display $id")
    }.onFailure { AppLog.w("map", "key window could not be placed – Tab/Enter from the car reach Maps: $it") }

    // ---- Bilens Tab/Enter går forbi tilgjengelighetsfilteret, rett til vinduet som har fokus.
    // Mens joysticken brukes, tar prikk-laget fokus og spiser dem, så appen under ikke hopper.
    private var overlayLp: WindowManager.LayoutParams? = null
    private var keyFocus = false
    private val dropFocus = Runnable { setKeyFocus(false) }

    private fun joyActive() {
        main.removeCallbacks(dropFocus)
        val now = SystemClock.uptimeMillis(); joyAt = now
        when (typing.step(now, keyFocus, CarLinkKeyboard.showing, CarLinkKeyboard.hiddenAt, noFocusUntil,
            CarLinkKeyboard.app != packageName && !MapLink.inField && !mapHeld && fieldWait == null, CarLinkKeyboard.field, CarLinkKeyboard.startedAt, backAt, CarLinkKeyboard.inText) { keyboardShown() }) {
            TypingFocus.Step.STAY -> return
            TypingFocus.Step.DROP -> { setKeyFocus(false); return }
            TypingFocus.Step.TYPE -> { setKeyFocus(true, whileTyping = true); return }
            TypingFocus.Step.WAIT -> noFocusUntil = SystemClock.uptimeMillis() + 2000     // et annet tastatur er framme: la appen beholde fokuset
            TypingFocus.Step.KEYS -> setKeyFocus(true)
            TypingFocus.Step.REST -> {}
        }
        main.postDelayed(dropFocus, 3000)
    }

    // ---- Mens du skriver med CarLink-tastaturet i en annen app ([TypingFocus])
    private val typing = TypingFocus()
    private var joyAt = -1_000_000L

    /** Tastaturet er oppe i et felt. Brukes stikka, tar laget tastene straks feltet er i gang. */
    fun keyboardUp() {
        typing.started(CarLinkKeyboard.field)
        val ms = SystemClock.uptimeMillis() - pressAt
        if (pressAt > 0 && ms < 15_000) AppLog.i("keyboard", "up $ms ms after the press ($pressHow)")
        pressAt = 0L
        if (typing.held && !CarLinkKeyboard.inText) { regain(); return }
        if (!typing.held && watch == null && CarLinkKeyboard.inText && typing.fresh(CarLinkKeyboard.startedAt) && SystemClock.uptimeMillis() - joyAt < 3000) watchField(null, false)
        if (SystemClock.uptimeMillis() - joyAt < 3000) main.postDelayed({ if (CarLinkKeyboard.showing) joyActive() }, TypingFocus.SETTLE_MS + 10)
    }

    /** Tastaturet er borte. [asked] = du trykket Hide. Laget går tilbake til vanlig etter [TypingFocus.AFTER_MS], også når stikka ligger i ro. */
    fun keyboardGone(asked: Boolean) {
        if (!typing.held) return
        val field = CarLinkKeyboard.field
        if (!asked && typing.early(SystemClock.uptimeMillis())) main.postDelayed({
            if (typing.held && !(CarLinkKeyboard.showing && CarLinkKeyboard.inText)) {
                AppLog.w("keyboard", "the field lost the keyboard when the mouse layer took the keys: not used again in this field")
                typing.giveUp(field); setKeyFocus(false)
            }
        }, 300)
        main.removeCallbacks(endTyping); main.postDelayed(endTyping, TypingFocus.AFTER_MS)
    }
    private val endTyping = Runnable {
        if (typing.held && !CarLinkKeyboard.showing) { if (SystemClock.uptimeMillis() - joyAt < 1000) joyActive() else setKeyFocus(false) }
    }

    /** [pkg] er framme. Er det en annen enn den det skrives i, slipper laget og tastaturet skjules. CarLinks side sier fra selv, før Androids hendelse. */
    fun pageInFront(pkg: String?) { if (typing.left(CarLinkKeyboard.showing, typingApp(), pkg)) stopTyping("$pkg is in front") }

    /** Maps i feltet på musikksiden er en del av CarLinks side. */
    private fun typingApp() = if (MapLink.inField) packageName else CarLinkKeyboard.app

    private fun stopTyping(why: String) {
        if (!CarLinkKeyboard.showing && !typing.held) return
        fieldWait = null; stopWatch()
        if (keyFocus) setKeyFocus(false) else typing.freed(SystemClock.uptimeMillis())
        if (CarLinkKeyboard.showing) CarLinkKeyboard.close()
        AppLog.i("keyboard", "put away: $why")
    }

    /** Den grønne knappen på tastaturet: se [TypingFocus.press]. */
    fun typingPress(later: (Long, () -> Unit) -> Unit, send: () -> Unit): Boolean {
        stopWatch()                     // appen skal selv gå videre fra feltet nå
        return typing.press(SystemClock.uptimeMillis(), CarLinkKeyboard.showing, false, { setKeyFocus(false) }, later, send)
    }

    // ---- Mens appen har tastene: markøren skal stå i skrivefeltet når laget tar dem ([FieldGuard]). Likt i alle apper
    private var watch: FieldGuard? = null
    private var guardNode: AccessibilityNodeInfo? = null
    private var guardFrom = 0L
    private var freeAt = 0L
    private fun stopWatch() { watch = null; guardNode = null }
    /** Et trykk til i det samme feltet: fortsett å passe på det. */
    private fun inWatched(x: Float, y: Float) = watch != null && guardNode?.let { n -> Rect().also { n.getBoundsInScreen(it) }.contains(x.toInt(), y.toInt()) } == true

    /** [node] = feltet du trykket på (null = appen åpnet tastaturet, og feltet er det markøren står i). */
    private fun watchField(node: AccessibilityNodeInfo?, pressed: Boolean) {
        if (!CarLinkKeyboard.alive) return              // et annet tastatur er valgt: alt som før
        val now = SystemClock.uptimeMillis()
        watch = FieldGuard(if (pressed) now else CarLinkKeyboard.startedAt, pressed).also { guardNode = node; guardFrom = now; look(it) }
    }

    private fun look(g: FieldGuard) {
        val node = guardNode
        tapHandler().postDelayed({
            val (at, found) = cursor(node)
            main.post { if (watch === g && !typing.held) decide(g, at, found) }
        }, FieldGuard.STEP_MS)
    }

    private fun decide(g: FieldGuard, at: FieldGuard.At, found: AccessibilityNodeInfo?) {
        val now = SystemClock.uptimeMillis(); val up = CarLinkKeyboard.showing
        when (val d = g.look(now, up, CarLinkKeyboard.inText, CarLinkKeyboard.startedAt, at, backAt > guardFrom || CarLinkKeyboard.hidAt > guardFrom)) {
            FieldGuard.Do.STOP -> { if (!up || !CarLinkKeyboard.inText) AppLog.i("keyboard", "the field was left: cursor $at, keyboard ${if (up) "up" else "down"}, ${g.tries} tries"); stopWatch(); return }
            FieldGuard.Do.TAKE -> {
                if (fieldWait != null) { fieldWait = null; AppLog.i("keyboard", "the app opened the field itself: the press is not needed") }
                if (found != null) guardNode = found
                typing.ready()
                if (now - joyAt < 3000) joyActive()
            }
            FieldGuard.Do.FOCUS, FieldGuard.Do.CLICK -> guardNode?.let { n ->
                AppLog.i("keyboard", "${if (at == FieldGuard.At.ELSEWHERE) "the field lost the cursor" else "the keyboard did not come"} ${now - freeAt} ms after the layer let go: ${if (d == FieldGuard.Do.FOCUS) "cursor" else "keyboard"} asked for again (${g.tries} of ${FieldGuard.TRIES})")
                tapHandler().post { runCatching { n.performAction(if (d == FieldGuard.Do.FOCUS) AccessibilityNodeInfo.ACTION_FOCUS else AccessibilityNodeInfo.ACTION_CLICK) } }
            }
            FieldGuard.Do.WAIT -> {}
        }
        if (watch === g && !typing.held) look(g)
    }

    /** Laget tok tastene idet Tab flyttet markøren: slipp, gi feltet den tilbake, og ta dem på nytt. */
    private fun regain() {
        val g = watch; val now = SystemClock.uptimeMillis()
        if (g == null || guardNode == null || !typing.early(now) || !g.again(now)) return
        AppLog.i("keyboard", "the keyboard is not in the field any more: the layer lets go to give the field the cursor")
        guardFrom = now; setKeyFocus(false); look(g)
    }

    /** Hvor er markøren i appen foran? [node] = feltet det gjelder. Bare i klikktråden. */
    private fun cursor(node: AccessibilityNodeInfo?): Pair<FieldGuard.At, AccessibilityNodeInfo?> = runCatching {
        val there = node != null && node.refresh() && node.isVisibleToUser
        if (there && node!!.isFocused && node.isEditable) return@runCatching FieldGuard.At.FIELD to null
        var app = false; var hit: AccessibilityNodeInfo? = null
        for (w in windows) {
            if (hit == null && w.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) w.root?.let { root ->
                if (root.packageName != packageName) { app = true; root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let { c -> if (c.isEditable) hit = c else c.recycle() } }
                root.recycle()
            }
            w.recycle()
        }
        when { hit != null -> FieldGuard.At.NEW_FIELD to hit; app && there -> FieldGuard.At.ELSEWHERE to null; else -> FieldGuard.At.UNKNOWN to null }
    }.getOrDefault(FieldGuard.At.UNKNOWN to null)

    /**
     * Android 9 legger ut vinduene før fokuset flyttes (WindowManagerService.relayoutWindow), og ber så om en utlegging til som ingen utfører. Da sto
     * statuslinja til noe annet utløste den (bilen 28. desember 17:26: over 54 s). Å sende de samme målene en gang til er nok: ingenting flyttes.
     */
    private val layOut = Runnable {
        val o = overlay; val lp = overlayLp
        if (typing.held && o != null && lp != null) runCatching { wm?.updateViewLayout(o, lp) }.onSuccess {
            AppLog.i("keyboard", "asked for a new layout ${SystemClock.uptimeMillis() - freeAt} ms after the layer let go (status bar)") }
    }

    private fun setKeyFocus(on: Boolean, whileTyping: Boolean = false) {
        val o = overlay ?: return; val lp = overlayLp ?: return
        val now = SystemClock.uptimeMillis()
        if (!on) freeAt = now
        if (typing.held != whileTyping) AppLog.i("keyboard", if (whileTyping) "the mouse layer took the keys (the app had them ${now - freeAt} ms)" else "the mouse layer let go of the keys")
        if (whileTyping) typing.took(now) else if (on) typing.ordinary() else typing.freed(now)
        // Med dette flagget blir appen stående som den tastaturet skriver i. Uten fokus må det være av: da betyr det det motsatte
        lp.flags = if (whileTyping) lp.flags or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM else lp.flags and WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM.inv()
        keyFocus = on
        @Suppress("DEPRECATION") run { o.systemUiVisibility = barsFlags() }
        lp.flags = if (on) lp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
                   else lp.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        runCatching { wm?.updateViewLayout(o, lp) }
        if (on) { o.isFocusableInTouchMode = true; o.requestFocus() }
        main.removeCallbacks(layOut)
        if (whileTyping) { main.postDelayed(layOut, 80); main.postDelayed(layOut, 400) }
    }

    /**
     * Når prikk-laget har fokus, er det laget som bestemmer om status- og navigasjonslinja vises.
     * Det må derfor be om å skjule dem på samme måte som CarLink (valg under Settings → Screen).
     */
    @Suppress("DEPRECATION")
    private fun barsFlags(): Int =
        if (prefs().getBoolean("showBars", false)) 0
        else View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

    private val mediaKeys = setOf(KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MUTE, KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MEDIA_STOP, KeyEvent.KEYCODE_MEDIA_NEXT,
        KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_RECORD, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)

    private inner class KeyEater(ctx: Context, private val inMap: Boolean = false) : FrameLayout(ctx) {
        init { isFocusable = true; isFocusableInTouchMode = true }
        override fun onWindowFocusChanged(has: Boolean) {
            // Mens du skriver, skal ikke laget melde seg for tastaturet (View gjør det når vinduet får fokus)
            if (inMap || !has || !typing.held) super.onWindowFocusChanged(has)
            if (inMap) AppLog.i("map", if (has) "key window has the keys" else "key window let go of the keys")
        }
        override fun dispatchKeyEvent(e: KeyEvent): Boolean = runCatching { eat(e) }.getOrDefault(true)

        private var nextStarts = false
        private fun eat(e: KeyEvent): Boolean {
            log("KEY ${KeyEvent.keyCodeToString(e.keyCode)} ${if (e.action == KeyEvent.ACTION_DOWN) "down" else "up"} meta=${e.metaState}")
            when (e.keyCode) {
                KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) { if (inMap) MapLink.keyStopped() else if (typing.held) typingStopped++ }
                    return true
                }
                KeyEvent.KEYCODE_BACK -> { if (e.action == KeyEvent.ACTION_UP) { backAfterTap(); sendBack() }; return true }
            }
            // Avgjøres når knappen trykkes ned, så ned og opp alltid behandles likt
            if (e.keyCode == KeyEvent.KEYCODE_MEDIA_NEXT && e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) nextStarts = Hub.nextStarts()
            if (e.keyCode == KeyEvent.KEYCODE_MEDIA_NEXT && nextStarts) {
                // «Neste» når ingenting spiller: start musikken
                if (e.action == KeyEvent.ACTION_UP) Hub.mediaCommand("next")
                return true
            }
            if (e.keyCode in mediaKeys) {
                // Rattknappene skal fortsatt styre musikken
                runCatching { getSystemService(android.media.AudioManager::class.java).dispatchMediaKeyEvent(e) }
                return true
            }
            return false
        }
    }

    // ------------------------------------------------------------------ «skjerm av»

    private var black: View? = null
    private var blackAt = 0L
    private var blackRawX = -1
    private var blackRawY = -1
    private var lastRawX = -1
    private var lastRawY = -1

    /** Stikka sklir litt etter trykket på «skjerm av»: vent 1,5 s, og krev en tydelig bevegelse. */
    private fun shouldWake(x: Int, y: Int): Boolean {
        if (SystemClock.uptimeMillis() - blackAt < 1500) { blackRawX = x; blackRawY = y; return false }
        if (blackRawX < 0) { blackRawX = x; blackRawY = y; return false }
        return abs(x - blackRawX) + abs(y - blackRawY) > 12
    }

    /** Svart skjerm og lyset av. Musikken spiller videre. Beveg joysticken eller trykk for å vekke. */
    fun blackout(on: Boolean) = main.post { if (on) showBlack() else hideBlack() }

    @Suppress("DEPRECATION")
    private fun showBlack() {
        if (black != null) return
        val w = wm ?: return
        val v = object : FrameLayout(this) {
            init { isFocusable = true; isFocusableInTouchMode = true; setBackgroundColor(0xFF000000.toInt()) }
            override fun onTouchEvent(e: android.view.MotionEvent): Boolean { if (e.action == android.view.MotionEvent.ACTION_UP) hideBlack(); return true }
            override fun dispatchKeyEvent(e: KeyEvent): Boolean {
                if (e.keyCode in mediaKeys) { runCatching { getSystemService(android.media.AudioManager::class.java).dispatchMediaKeyEvent(e) }; return true }
                if (e.keyCode == KeyEvent.KEYCODE_VOLUME_UP || e.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) return false
                if (e.action == KeyEvent.ACTION_UP) hideBlack()
                return true
            }
        }
        v.systemUiVisibility = barsFlags() or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE)
        runCatching { w.addView(v, lp); black = v; v.requestFocus() }
        blackAt = SystemClock.uptimeMillis(); blackRawX = lastRawX; blackRawY = lastRawY
        dot?.alpha = 0f
        Brightness.blackout(this, true)
        blackPkg = currentPkg
        // Svart bilde er ikke nok (baklyset skinner svakt gjennom): slå selve panelet av også
        PanelOff.off(this) { main.post { hideBlack() } }
        AppLog.i("screen", "screen off")
    }

    private var blackPkg: String? = null

    private fun hideBlack() {
        val v = black ?: return
        black = null
        PanelOff.on(this)
        runCatching { wm?.removeView(v) }
        Brightness.blackout(this, false)
        AppLog.i("screen", "screen on")
    }

    private fun removeOverlay() {
        overlay?.let { o -> runCatching { wm?.removeView(o) } }
        main.removeCallbacks(dropFocus); main.removeCallbacks(layOut)
        if (typing.held) { typing.freed(SystemClock.uptimeMillis()); AppLog.i("keyboard", "the mouse layer let go of the keys (it was laid on top again)") }
        overlay = null; dot = null; overlayLp = null; keyFocus = false
    }


}

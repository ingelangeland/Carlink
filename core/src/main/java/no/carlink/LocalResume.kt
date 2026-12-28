package no.carlink

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.coroutines.coroutineContext

/**
 * Fortsetter musikken i appen som spilte på bilskjermen sist (YouTube Music, Tidal …)
 * når skjermen våkner igjen eller starter på nytt. Valg under Settings → Music.
 *
 * «Spilte sist» = musikken gikk (nesten) helt til skjermen ble slått av. Pauset du selv
 * en stund før, fortsetter den ikke.
 */
object LocalResume {
    /** Du pauset musikken selv (ny nøkkel: den gamle kunne bli satt feil når musikken ikke startet). */
    const val USER_PAUSED = "resumeUserPaused3"
    @Volatile private var wasPlaying = false
    @Volatile private var pausedAt = 0L
    @Volatile private var carOffAt = 0L
    /** CarLink startet på nytt mens du hadde musikken på pause: den skal ikke starte av seg selv ([PauseMemory]). */
    @Volatile private var keptPause = false
    private var markSaved = true   // kan ligge et merke fra før: fjernes første gang det ikke gjelder

    /** Skal musikken la være å starte av seg selv fordi du hadde satt den på pause før CarLink startet på nytt? */
    fun pauseKept() = keptPause && Hub.localMedia.value?.playing != true

    private fun bootCount(ctx: Context) = runCatching { android.provider.Settings.Global.getInt(ctx.contentResolver, android.provider.Settings.Global.BOOT_COUNT) }.getOrDefault(-1)

    private fun restorePause(ctx: Context) {
        val p = ctx.prefs()
        val at = p.getLong("resumeMarkPausedAt", 0)
        if (at <= 0) return
        val now = SystemClock.elapsedRealtime()
        val m = PauseMemory.Mark(at, p.getLong("resumeMarkSeenAt", 0), p.getInt("resumeMarkBoot", -1))
        if (!PauseMemory.stillPaused(m, p.getBoolean("carIsOff", false), now, bootCount(ctx))) return
        // Som om CarLink aldri hadde startet på nytt: også regelen når bilen slås av, ser pausen
        wasPlaying = true; pausedAt = at; keptPause = true
        AppLog.i("music", "CarLink restarted – you had paused the music ${(now - at) / 1000} s ago, it stays paused")
    }

    private fun saveMark(ctx: Context, p: android.content.SharedPreferences.Editor) {
        val m = PauseMemory.mark(Hub.localMedia.value?.playing == true, pausedAt, carPaused || PauseMemory.atCarOff(pausedAt, carOffAt),
            Hub.parked.value || ctx.prefs().getBoolean("carIsOff", false), SystemClock.elapsedRealtime(), bootCount(ctx))
        if (m != null) { markSaved = true; p.putLong("resumeMarkPausedAt", m.pausedAt).putLong("resumeMarkSeenAt", m.seenAt).putInt("resumeMarkBoot", m.boot) }
        else if (markSaved) { markSaved = false; p.remove("resumeMarkPausedAt").remove("resumeMarkSeenAt").remove("resumeMarkBoot") }
    }

    /**
     * Bilen slås av (hvileskjermen kommer / forbindelsen faller). Bilskjermen pauser selv musikken
     * i samme øyeblikk – det er ikke deg. Var musikken pauset minst 5 s FØR dette, var det deg:
     * da startes den ikke av seg selv neste gang.
     */
    fun carOff(ctx: Context) {
        val t = SystemClock.elapsedRealtime()
        if (t - carOffAt < 30_000) return
        carOffAt = t
        val lm = Hub.localMedia.value
        val mine = lm != null && lm.playing != true && pausedAt > 0 && t - pausedAt > 5_000 && !carPaused
        ctx.prefs().edit().putBoolean(USER_PAUSED, mine).remove("resumeMarkPausedAt").apply()   // herfra gjelder USER_PAUSED
        keptPause = false
        AppLog.i("music", if (mine) "car off – you had paused ${lm?.app} ${(t - pausedAt) / 1000} s before, it won't start by itself"
                          else "car off – music will start by itself next time")
    }
    /** Bilens eget system kom fram på skjermen: det pauser gjerne musikken av seg selv. Da er det ikke du som har pauset. */
    fun carSystemShown() {
        carSystemAt = SystemClock.elapsedRealtime()
        if (pausedAt > 0 && carSystemAt - pausedAt < 3_000) carPaused = true   // pausen ble sett like før bildet kom
    }
    /** Lyden i bilen ble slått av, og CarLink pauser musikken imens. Det er heller ikke du som pauser for godt. */
    fun carMuted() { mutedAt = SystemClock.elapsedRealtime() }
    /** Samtale: bilen tar lyden, og musikken settes på pause. Det er heller ikke du som pauser. */
    fun call(on: Boolean) {
        val t = SystemClock.elapsedRealtime()
        inCall = on
        if (!on) callEndAt = t
        else if (pausedAt > 0 && t - pausedAt < 2_000) carPaused = true   // pausen ble sett like før samtalen
    }
    @Volatile private var inCall = false
    @Volatile private var callEndAt = -1_000_000L
    @Volatile private var mutedAt = -1_000_000L
    @Volatile private var carSystemAt = -1_000_000L
    @Volatile private var carPaused = false

    private val main = Handler(Looper.getMainLooper())
    private var offAt = 0L
    private var startedOnce = false
    private var lastWrite = 0L
    private var lastWake = -1_000_000L   // ikke 0: klokka starter på 0 etter en omstart

    fun enabled(ctx: Context) = ctx.prefs().getBoolean("resumeLocal", true)

    /** Kjører så lenge tjenesten går: noterer når musikken spilte og når skjermen var i bruk. */
    suspend fun track(ctx: Context) {
        if (!startedOnce) { startedOnce = true; restorePause(ctx); val snap = snapshot(ctx); forgetList(ctx, System.currentTimeMillis() - snap.third); main.postDelayed({ wake(ctx, "start", snap) }, 2500) }
        // Skjermen kan sove uten å si fra (bilen av en kort stund): da står «oppetiden» stille
        // mens klokka går. Et hopp i forskjellen betyr at den nettopp våknet.
        var slept = SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()
        var lost = 0

        while (coroutineContext.isActive) {
            // Pauset du musikken selv (pause i mer enn 10 s mens bilen er på)? Da skal den ikke startes
            // av seg selv neste gang. (Bilskjermens egen pause når bilen slås av varer bare et øyeblikk.)
            val lm = Hub.localMedia.value
            if (lm?.playing == true) { wasPlaying = true; pausedAt = 0; carPaused = false; keptPause = false }
            else if (lm != null && wasPlaying && pausedAt == 0L) {
                pausedAt = SystemClock.elapsedRealtime()
                carPaused = pausedAt - carSystemAt < 8_000
                if (carPaused) AppLog.i("music", "paused by the car's own system, not by you")
                else if (pausedAt - mutedAt < 8_000) carPaused = true
                else if (inCall || pausedAt - callEndAt < 8_000) { carPaused = true; AppLog.i("music", "paused by the call, not by you") }
            }
            if (Hub.parked.value) forgetList(ctx, 0)
            // Ser CarLink fortsatt musikken? (og er tjenesten som ser den, i gang?)
            MediaListener.check()
            if (MediaListener.connected() || !MediaListener.isEnabled(ctx)) lost = 0
            else if (++lost >= 6) {
                lost = 0
                AppLog.i("music", "music listener not connected – asking Android to connect it again")
                runCatching { android.service.notification.NotificationListenerService.requestRebind(android.content.ComponentName(ctx, MediaListener::class.java)) }
            }
            val s = SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()
            if (s - slept > 30_000) {
                AppLog.i("music", "screen woke from sleep (${(s - slept) / 1000} s)")
                val snap = snapshot(ctx)
                lastWrite = System.currentTimeMillis()
                main.postDelayed({ wake(ctx, "after sleep", snap) }, 2000)
            }
            slept = s
            val now = System.currentTimeMillis()
            if (now - lastWrite >= 15_000) {
                lastWrite = now
                val p = ctx.prefs().edit().putLong("resumeAliveAt", now)
                saveMark(ctx, p)
                // Pauset av bilens system: regnes som om den spilte, så den starter av seg selv neste gang
                Hub.localMedia.value?.takeIf { (it.playing || carPaused) && it.pkg.isNotBlank() && it.pkg != ctx.packageName }?.let {
                    p.putLong("resumePlayingAt", now).putString("resumePkg", it.pkg)
                }
                p.apply()
            }
            delay(5_000)
        }
    }

    /** Bilen har vært av siden den faste lista ble startet: da kan den startes igjen ([EmptyQueue.Once]). */
    private fun forgetList(ctx: Context, awayMs: Long) {
        val p = ctx.prefs()
        val mark = p.getInt(EmptyQueue.Once.KEY, Int.MIN_VALUE)
        if (mark == Int.MIN_VALUE) return
        if (EmptyQueue.Once.forget(mark, bootCount(ctx), Hub.parked.value || p.getBoolean("carIsOff", false), awayMs)) p.edit().remove(EmptyQueue.Once.KEY).apply()
    }

    /** Lista som skal startes hvis køen viser seg å være tom. Null = alt som før. */
    private fun listFor(ctx: Context, pkg: String, byCarLink: Boolean): String? {
        if (pkg != PlayerState.YTM || !byCarLink) return null
        val id = Hub.emptyQueueList?.invoke() ?: return null
        if (ctx.prefs().getInt(EmptyQueue.Once.KEY, Int.MIN_VALUE) == Int.MIN_VALUE) return id
        AppLog.i("music", "empty queue: your list has been started once since the car was switched on – not again")
        return null
    }

    fun screen(ctx: Context, on: Boolean) {
        if (!on) {
            offAt = SystemClock.elapsedRealtime()
            val now = System.currentTimeMillis()
            val p = ctx.prefs().edit().putLong("resumeAliveAt", now)
            if (Hub.localMedia.value?.playing == true) p.putLong("resumePlayingAt", now)
            p.apply()
        } else if (offAt > 0 && SystemClock.elapsedRealtime() - offAt > 30_000) {
            val snap = snapshot(ctx)
            lastWrite = System.currentTimeMillis()
            main.postDelayed({ wake(ctx, "screen on", snap) }, 2000)
        }
    }

    /** Hva som gjaldt da skjermen sist var i bruk – leses før noe nytt skrives over det. */
    private fun snapshot(ctx: Context) = ctx.prefs().let { Triple(it.getString("resumePkg", null), it.getLong("resumePlayingAt", 0), it.getLong("resumeAliveAt", 0)) }

    private fun wake(ctx: Context, why: String, snap: Triple<String?, Long, Long>) {
        if (!enabled(ctx)) return
        val t = SystemClock.elapsedRealtime()
        if (t - lastWake < 20_000) return
        lastWake = t
        val pr = ctx.prefs()
        val pkg = snap.first ?: return
        val playingAt = snap.second
        val aliveAt = snap.third
        if (pr.getString("lastSource", "phone") != "car") { AppLog.i("music", "no resume ($why): phone was the last source"); return }
        if (pr.getBoolean(USER_PAUSED, false)) { AppLog.i("music", "no resume ($why): you had paused the music"); return }
        if (pauseKept()) { AppLog.i("music", "no resume ($why): you had paused the music before CarLink restarted"); return }
        // Bilskjermen pauser musikken når bilen slås av, men CarLink lever en stund til før den
        // avsluttes – derfor godtas det at musikken stoppet inntil 2 minutter før slutten
        if (playingAt == 0L || playingAt < aliveAt - 120_000) { AppLog.i("music", "no resume ($why): music was paused before the car was switched off"); return }
        if (Hub.localMedia.value?.playing == true || Hub.remoteMedia.value?.playing == true) return
        resumeNow(ctx, pkg, why)
    }

    /** Start musikken i [pkg]: spill direkte hvis appen lever, ellers åpne den et øyeblikk først. */
    private var lastResume = -1_000_000L

    /** Du trykket play/neste og ingenting spiller: start den siste musikkappen (samme vei som ved oppstart). */
    fun playLast(ctx: Context): Boolean {
        // Var telefonen siste kilde (og den er koblet til), skal play gå dit som før
        if (Hub.connected.value && ctx.prefs().getString("lastSource", "phone") != "car") return false
        val pkg = Hub.localMedia.value?.pkg?.takeIf { it.isNotBlank() } ?: ctx.prefs().getString("resumePkg", null)
        if (pkg == null) { MediaListener.control("play"); return true }
        if (SystemClock.elapsedRealtime() - lastResume < 25_000) { play(ctx, pkg); return true }   // er allerede i gang
        lastResume = -1_000_000L
        resumeNow(ctx, pkg, "you pressed play", byCarLink = false)
        return true
    }

    fun resumeNow(ctx: Context, pkg: String, why: String, byCarLink: Boolean = true) {
        val t = SystemClock.elapsedRealtime()
        // Bilens startbilde vises: start musikken når det er ferdig
        if (Hub.introUntil > t) { main.postDelayed({ resumeNow(ctx, pkg, why, byCarLink) }, Hub.introUntil - t + 300); return }
        if (t - lastResume < 60_000) return            // allerede i gang (oppstart og telefon samtidig)
        lastResume = t
        AppLog.i("music", "resuming $pkg ($why)")
        if (Hub.localMedia.value?.playing == true) return
        Hub.backgroundNet?.invoke(pkg, false)
        // Er køen tom, kan en fast liste startes. Det som alt står i systemloggen, leses før den første play og teller aldri
        val list = listFor(ctx, pkg, byCarLink)
        val empty = if (list == null) null else EmptyQueue { AppLog.i("music", it) }.also { q ->
            stateCheck.execute { val log = PlayerState.ask(pkg); if (PlayerState.complete(log)) main.post { q.before(log) } }
        }
        // 1) Lever appen ikke (bilskjermen lukker alle apper når bilen slås av): vekk den i bakgrunnen
        //    slik Android Auto gjør (kobler til appens musikktjeneste) – uten å vise den på skjermen.
        //    Å åpne appen teller som «du brukte den», og da gidder ikke YouTube Music å hente køen din.
        val alive = Hub.localMedia.value?.pkg == pkg
        if (!alive) {
            playButton(ctx, pkg, play = false)
            if (!connectBrowser(ctx, pkg)) ctx.packageManager.getLaunchIntentForPackage(pkg)?.let { launch ->
                AppLog.i("music", "opening $pkg briefly so it starts up")
                showHidden(ctx, pkg, launch)
                main.postDelayed({ backHome(ctx, pkg) }, 3000)
            }
        }
        // 2) Vent på internett (høyst 2 minutter), så spill – og sjekk at det faktisk spiller
        waitForInternet(ctx, SystemClock.elapsedRealtime(), minWaitMs = if (alive) 0 else 3500) { waited ->
            AppLog.i("music", "internet ready after ${waited / 1000} s – pressing play")
            val t0 = SystemClock.elapsedRealtime()
            val a = Attempt(t0, t, list, empty)
            newest = a
            playLoop(ctx, pkg, a)
        }
    }

    /**
     * Får musikken i gang uten å vise appen:
     *  1) Vent til appen er klar (har en mediesesjon eller bakgrunnstilkobling) – høyst 15 s.
     *  2) Play i bakgrunnen: med en gang den er klar, etter 2 s og etter 4 s.
     *  3) «Neste sang» etter 6 s, så «spill noe» (din vanlige miks) etter 8 s – hvis køen er tom.
     *  2b) YouTube Music: så lenge den selv sier at den henter køen eller laster sangen, får den være i fred ([PlayerState]).
     *     Er køen tom, hjelper ingenting: YouTube Music avviser «spill denne sangen» fra CarLink (prøvd 22. desember 2026).
     *  4) Fortsatt stille etter 5 s (YouTube Music: 12 s, 20 s hvis den jobber): åpne appen, skjult bak CarLink – når du ikke holder på med noe på skjermen (da først 3).
     *     (Å starte den på nytt i bakgrunnen hjalp ikke: den nektes nett der, loggen 11. desember 14:28.)
     * Etter en vanlig standby er appen klar med en gang og spiller på første play.
     */
    private class Attempt(val start: Long, val asked: Long, /** Tom kø: lista, og reglene for den. Null = ikke valgt. */ val list: String?, val empty: EmptyQueue?) {
        var readyAt = 0L; var opened = 0L; var lastSend = 0L; var step = 0
        /** Du bruker skjermen: venter med å åpne appen. */
        var waiting = false
        /** Hva appen selv sier den gjør, og når det sist ble spurt. */
        @Volatile var state = PlayerState.Now.UNKNOWN
        var stateAt = 0L
    }
    /** Bare det nyeste forsøket skal gå (du kan trykke play mens et annet pågår). */
    private var newest: Attempt? = null

    private var openedForLoad = false
    private var openedPkg: String? = null
    /** Musikkappen CarLink selv har åpnet for å få i gang musikken: den skal få stå. null når forsøket er ferdig eller gitt opp ([backHome]). */
    val openedPlayer: String? get() = openedPkg.takeIf { openedForLoad }
    /** Da musikkstarten sist ba om å komme tilbake til CarLink (Androids Hjem). Ikke et trykk på Hjem. */
    var cameBackAt = 0L; private set

    // ---- bakgrunnstilkobling til musikkappen (MediaBrowser, slik Android Auto gjør)
    private var browser: android.media.browse.MediaBrowser? = null
    @Volatile private var browserCtl: android.media.session.MediaController? = null
    @Volatile private var browserPkg: String? = null

    private fun connectBrowser(ctx: Context, pkg: String): Boolean = runCatching {
        val svc = ctx.packageManager.queryIntentServices(Intent("android.media.browse.MediaBrowserService").setPackage(pkg), 0)
            .firstOrNull()?.serviceInfo ?: return false
        main.post {
            runCatching { browser?.disconnect() }
            browserCtl = null; browserPkg = pkg
            val app = ctx.applicationContext
            lateinit var b: android.media.browse.MediaBrowser
            b = android.media.browse.MediaBrowser(app, android.content.ComponentName(svc.packageName, svc.name), object : android.media.browse.MediaBrowser.ConnectionCallback() {
                override fun onConnected() {
                    browserCtl = runCatching { android.media.session.MediaController(app, b.sessionToken) }.getOrNull()
                    AppLog.i("music", "woke $pkg in the background (without showing it)")
                    learnBrowser(app, pkg, true)
                }
                override fun onConnectionFailed() { AppLog.i("music", "$pkg refused a background connection"); learnBrowser(app, pkg, false) }
                override fun onConnectionSuspended() { browserCtl = null }
            }, null)
            browser = b
            runCatching { b.connect() }.onFailure { AppLog.i("music", "background connection failed: ${it.message}") }
        }
        true
    }.getOrDefault(false)

    private fun disconnectBrowser() {
        main.postDelayed({ runCatching { browser?.disconnect() }; browser = null; browserCtl = null; browserPkg = null }, 5000)
    }

    private fun ctl(pkg: String) = browserCtl?.takeIf { browserPkg == pkg }

    private fun playLoop(ctx: Context, pkg: String, a: Attempt) {
        val now = SystemClock.elapsedRealtime()
        if (newest !== a) return
        if (Hub.parked.value) { newest = null; backHome(ctx, pkg); disconnectBrowser(); return }
        MediaListener.check()
        // Det kommer allerede lyd, selv om CarLink ikke ser hvilken sang: aldri «neste», og ikke åpne appen
        val sound = a.step >= 1 && runCatching { ctx.getSystemService(android.media.AudioManager::class.java).isMusicActive }.getOrDefault(false)
        if (Hub.localMedia.value?.playing == true || Hub.remoteMedia.value?.playing == true) {
            AppLog.i("music", "$pkg is playing (after ${(now - a.start) / 1000} s${if (a.opened > 0) ", app was opened" else ""})")
            val byList = a.empty?.started == true && Hub.localMedia.value?.playing == true
            if (byList) AppLog.i("music", "empty queue: your list is playing, ${(now - a.start) / 100 / 10.0} s after the first play")
            if (Hub.localMedia.value?.playing == true && !byList) learn(ctx, pkg, when {
                a.opened > 0 -> "opened"; a.step <= 3 -> "play"; a.step == 4 -> "next"; else -> "search"
            }, now - a.start)
            newest = null; backHome(ctx, pkg); disconnectBrowser(); return
        }
        if (a.readyAt == 0L && (MediaListener.hasSession(pkg) || ctl(pkg) != null)) {
            a.readyAt = now
            if (now - a.start > 500) AppLog.i("music", "$pkg is ready after ${(now - a.start) / 1000} s")
        }
        if (a.empty != null && emptyStep(ctx, pkg, a, a.empty, now, sound)) return
        if (if (a.opened > 0) now - a.opened > 15_000 else now - a.start > 45_000) { AppLog.i("music", "$pkg still not playing – giving up${if (sound) " (but there is sound)" else ""}"); if (!sound) learn(ctx, pkg, "failed", now - a.start); newest = null; backHome(ctx, pkg); disconnectBrowser(); return }
        watch(ctx, pkg, a, now)
        when {
            a.opened > 0 -> if (!sound && now - a.lastSend >= 2000) { a.lastSend = now; play(ctx, pkg, a) }
            a.readyAt == 0L -> {
                if (now - a.start > 15_000) openApp(ctx, pkg, a, "never got ready")
                else if (now - a.lastSend >= 3000) { a.lastSend = now; playButton(ctx, pkg) }
            }
            else -> {
                val since = now - a.readyAt
                val openAfter = PlayerState.openAfterMs(pkg, a.state)
                when {
                    a.step == 0 -> { a.step = 1; play(ctx, pkg, a) }
                    sound -> Unit
                    a.step == 1 && since >= 2000 -> { a.step = 2; play(ctx, pkg, a) }
                    a.step == 2 && since >= 4000 -> { a.step = 3; play(ctx, pkg, a) }
                    a.step >= 3 && since >= openAfter && canOpen(ctx) -> openApp(ctx, pkg, a, "ignores play")
                    a.step == 3 && since >= openAfter + 1000 -> {
                        a.step = 4
                        val c = ctl(pkg)
                        if (c != null) { c.transportControls.skipToNext(); AppLog.i("music", "next sent to $pkg (in the background)") }
                        else if (MediaListener.controlPkg(pkg, "next")) AppLog.i("music", "next sent to $pkg (in the background)")
                    }
                    a.step == 4 && since >= openAfter + 3000 -> {
                        a.step = 5
                        // Køen er tom (YouTube Music har glemt den): be den spille noe – din vanlige miks
                        ctl(pkg)?.let { c -> c.transportControls.playFromSearch("", android.os.Bundle()); AppLog.i("music", "asked $pkg to play something (queue empty?)") }
                    }
                    a.step == 5 && now - a.lastSend >= 2000 -> {
                        if (!a.waiting) { a.waiting = true; AppLog.i("music", "$pkg ignores play and next – not opening it yet (you are using the screen: ${Hub.frontApp?.invoke()})") }
                        a.lastSend = now; play(ctx, pkg, a)
                    }
                }
            }
        }
        main.postDelayed({ playLoop(ctx, pkg, a) }, 500)
    }

    /** Tom kø (bare når eieren har valgt en liste): gjør det [EmptyQueue] sier. True = den styrer nå, og resten av [playLoop] skal stå over. */
    private fun emptyStep(ctx: Context, pkg: String, a: Attempt, q: EmptyQueue, now: Long, sound: Boolean): Boolean {
        val inApp = a.opened == 0L && !openedForLoad && Hub.frontApp?.invoke() == pkg
        when (q.step(now, Hub.musicPressedAt > a.asked || inApp, sound || inCall, MediaListener.hasSession(pkg), canOpen(ctx), a.step >= 3 && a.opened == 0L)) {
            EmptyQueue.Do.AS_BEFORE -> return false
            EmptyQueue.Do.PLAY_AGAIN -> { play(ctx, pkg, a); return false }
            EmptyQueue.Do.SEND -> {
                val ok = MediaListener.playUri(pkg, PlaylistLink.playUrl(a.list!!))
                if (ok) useList(ctx)
                q.sent(ok, now)
            }
            EmptyQueue.Do.WAKE -> playButton(ctx, pkg)
            EmptyQueue.Do.OPEN -> {
                useList(ctx); a.opened = now
                showHidden(ctx, pkg, Intent(Intent.ACTION_VIEW, android.net.Uri.parse(PlaylistLink.playUrl(a.list!!))).setPackage(pkg))
            }
            EmptyQueue.Do.WAIT -> {}
            EmptyQueue.Do.STOP -> { newest = null; backHome(ctx, pkg); disconnectBrowser(); return true }
        }
        watch(ctx, pkg, a, now)
        main.postDelayed({ playLoop(ctx, pkg, a) }, 500)
        return true
    }

    private fun useList(ctx: Context) = ctx.prefs().edit().putInt(EmptyQueue.Once.KEY, bootCount(ctx)).apply()

    private val stateCheck = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "carlink-playerstate").apply { isDaemon = true } }

    /** Hvert andre sekund mens et forsøk pågår: hva sier YouTube Music selv? Svaret kommer i en egen tråd. */
    private fun watch(ctx: Context, pkg: String, a: Attempt, now: Long) {
        if (pkg != PlayerState.YTM || a.step == 0 || now - a.start < 1_500 || now - a.stateAt < 2_000) return
        a.stateAt = now
        val doubting = a.empty?.doubting == true
        stateCheck.execute {
            val log = PlayerState.ask(pkg)
            val s = PlayerState.read(log)
            if (a.empty != null && PlayerState.complete(log)) {
                val online = doubting && hasInternet(ctx)
                main.post { if (newest === a) a.empty.read(log, online, SystemClock.elapsedRealtime()) }
            }
            main.post { if (newest === a && s != a.state) { AppLog.i("music", "$pkg is ${when (s) { PlayerState.Now.WORKING -> "loading – leaving it alone"; PlayerState.Now.EMPTY -> "out of songs (empty queue)"; else -> "not telling what it does" }}"); a.state = s } }
        }
    }

    private fun canOpen(ctx: Context): Boolean {
        val front = Hub.frontApp?.invoke()
        return SystemClock.elapsedRealtime() - Hub.userActiveAt >= 10_000 && (front == null || front == ctx.packageName)
    }

    /** Åpne appen på skjermen – men aldri midt i noe du holder på med (meny, en annen app). */
    private fun openApp(ctx: Context, pkg: String, a: Attempt, why: String) {
        a.opened = SystemClock.elapsedRealtime(); a.lastSend = a.opened
        Hub.backgroundNet?.invoke(pkg, true)
        if (!canOpen(ctx)) {
            AppLog.i("music", "$pkg $why – not opening it (you are using the screen: ${Hub.frontApp?.invoke()})"); return
        }
        val launch = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return
        AppLog.i("music", "$pkg $why – opening it so it loads")
        showHidden(ctx, pkg, launch)
    }

    /** Åpner appen, skjult bak CarLink når det går. */
    private fun showHidden(ctx: Context, pkg: String, launch: Intent) {
        openedForLoad = true; openedPkg = pkg
        val open = { runCatching { ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }; Unit }
        Hub.openHidden?.invoke(pkg, open) ?: open()
    }

    /** Tilbake til hjemmeskjermen – bare hvis appen vi åpnet fortsatt er den som vises. */
    private fun backHome(ctx: Context, pkg: String) {
        if (!openedForLoad) return
        openedForLoad = false
        main.postDelayed({
            val front = Hub.frontApp?.invoke()
            if (front != null && front != pkg) return@postDelayed
            cameBackAt = SystemClock.elapsedRealtime()
            runCatching {
                ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION))
            }
        }, 500)
    }

    private fun play(ctx: Context, pkg: String, a: Attempt? = null) {
        if (Hub.localMedia.value?.playing == true) return
        a?.empty?.played(SystemClock.elapsedRealtime())
        // Styr akkurat denne appen direkte; har den ingen økt ennå, send «play»-knappen til den
        val c = ctl(pkg)
        if (c != null) { c.transportControls.play(); AppLog.i("music", "play sent to $pkg") }
        else if (MediaListener.controlPkg(pkg, "play")) AppLog.i("music", "play sent to $pkg")
        else { AppLog.i("music", "play button sent to $pkg"); Hub.ownKeyUntil = SystemClock.elapsedRealtime() + 1_000; playButton(ctx, pkg); AutoPlay.resume(ctx) }
    }

    // ---------------------------------------------------------------- læring per app
    // Husker for hver musikkapp hva som fikk den til å spille de siste 6 gangene (play, neste,
    // «spill noe», eller at den måtte åpnes) og om den godtar bakgrunnstilkobling. Vises i Settings → Music og i loggen.

    fun learnOn(ctx: Context) = ctx.prefs().getBoolean("resumeLearn", true)

    private fun stats(ctx: Context, pkg: String) =
        runCatching { org.json.JSONObject(ctx.prefs().getString("rl_$pkg", null) ?: "{}") }.getOrDefault(org.json.JSONObject())

    private fun learn(ctx: Context, pkg: String, outcome: String, ms: Long) {
        if (!learnOn(ctx)) return
        val s = stats(ctx, pkg)
        val last = (s.optString("last").split(',').filter { it.isNotBlank() } + outcome).takeLast(6)
        s.put("last", last.joinToString(",")).put(outcome, s.optInt(outcome) + 1)
        if (outcome != "failed") s.put("avgMs", if (s.has("avgMs")) (s.optLong("avgMs") * 3 + ms) / 4 else ms)
        ctx.prefs().edit().putString("rl_$pkg", s.toString()).apply()
        AppLog.i("music", "learned for $pkg: $outcome after ${ms / 1000} s · last: ${last.joinToString(" ")}")
    }

    private fun learnBrowser(ctx: Context, pkg: String, ok: Boolean) {
        if (!learnOn(ctx)) return
        val s = stats(ctx, pkg)
        val k = if (ok) "bgOk" else "bgRefused"
        ctx.prefs().edit().putString("rl_$pkg", s.put(k, s.optInt(k) + 1).toString()).apply()
    }

    /** Til Settings: hva som er lært per app. */
    fun learnedSummary(ctx: Context): String {
        val pm = ctx.packageManager
        val rows = ctx.prefs().all.keys.filter { it.startsWith("rl_") }.map { k ->
            val pkg = k.removePrefix("rl_")
            val s = stats(ctx, pkg)
            val name = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
            val ok = listOf("play", "next", "search", "opened").sumOf { s.optInt(it) }
            val how = listOf("play", "next", "search", "opened").maxByOrNull { s.optInt(it) }?.takeIf { s.optInt(it) > 0 }
            "$name: started $ok×" + (how?.let { " (mostly: ${if (it == "search") "«play something»" else it})" } ?: "") +
                (if (s.optInt("failed") > 0) ", failed ${s.optInt("failed")}×" else "")
        }
        return if (rows.isEmpty()) "Nothing learned yet" else rows.joinToString(" · ")
    }

    fun resetLearning(ctx: Context) {
        val e = ctx.prefs().edit()
        ctx.prefs().all.keys.filter { it.startsWith("rl_") }.forEach { e.remove(it) }
        e.apply()
        AppLog.i("music", "music learning reset by user")
    }

    private fun hasInternet(ctx: Context): Boolean = runCatching {
        val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(false)

    /**
     * Spør Android om nettet i en egen tråd: svaret kom av og til svært sent når skjermen var travel (20. desember 14:36:04–14:36:21:
     * 16 s), og mens spørsmålet sto i skjermtråden frøs CarLink og musa helt («CarLink svarer ikke»). Samme spørsmål, samme svar og
     * samme ventetid (hvert sekund, høyst 2 min); bare avgjørelsen og [then] kjøres i skjermtråden, som før.
     */
    private val netCheck = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "carlink-netcheck").apply { isDaemon = true } }

    private fun waitForInternet(ctx: Context, started: Long, minWaitMs: Long, then: (Long) -> Unit) {
        netCheck.execute {
            val online = hasInternet(ctx)
            main.post {
                val waited = SystemClock.elapsedRealtime() - started
                if ((online && waited >= minWaitMs) || waited > 120_000) {
                    if (waited > 120_000) AppLog.i("music", "no internet after 2 min – trying anyway")
                    then(waited)
                } else main.postDelayed({ waitForInternet(ctx, started, minWaitMs, then) }, 1000)
            }
        }
    }

    /** Medieknapp til appen. [play] = false: bare vekk den (starter prosessen uten å spille). */
    private fun playButton(ctx: Context, pkg: String, play: Boolean = true) {
        val t = SystemClock.uptimeMillis()
        if (!play) {
            runCatching { ctx.sendBroadcast(Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(pkg)
                .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(t, t, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_UNKNOWN, 0))) }
            return
        }
        for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            runCatching {
                ctx.sendBroadcast(Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(pkg)
                    .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(t, t, action, KeyEvent.KEYCODE_MEDIA_PLAY, 0)))
            }
        }
    }
}

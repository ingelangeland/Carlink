package no.carlink

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.graphics.drawable.toBitmap
import androidx.core.app.NotificationManagerCompat
import java.util.Objects

/**
 * Leser hvilken musikk som spilles i andre apper (Spotify, YouTube Music, osv.)
 * via medieøktene. Krever at brukeren gir "varseltilgang" til CarLink.
 */
class MediaListener : NotificationListenerService() {

    companion object {
        @Volatile private var instance: MediaListener? = null
        /** Er lytteren (som ser musikken som spilles på denne enheten) koblet til? */
        fun connected() = instance != null
        /** Ser CarLink det som faktisk spilles? Kobler seg til musikken på nytt hvis ikke (kan svikte etter en oppdatering). */
        fun check() { Handler(Looper.getMainLooper()).post { instance?.checkSessions() } }
        private fun playing(s: Int?) = s in setOf(PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING,
            PlaybackState.STATE_SKIPPING_TO_NEXT, PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
            PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM, PlaybackState.STATE_CONNECTING)
        fun control(action: String) { Handler(Looper.getMainLooper()).post { instance?.doControl(action) } }
        /** Styr akkurat denne appen (ikke bare den som er valgt nå). Gir false hvis appen ikke har noen aktiv økt. */
        fun controlPkg(pkg: String, action: String): Boolean = instance?.doControlPkg(pkg, action) ?: false
        /** Køen i musikkappen som vises nå. YouTube Music deler bare de nærmeste sangene (25 sett 22. desember 2026). */
        fun songs(): List<Hub.Song> = instance?.current?.let { c ->
            runCatching {
                val on = c.playbackState?.activeQueueItemId ?: -1L
                c.queue.orEmpty().map { q -> Hub.Song(q.queueId, q.description.title?.toString().orEmpty(), q.description.subtitle?.toString().orEmpty(), q.queueId == on, q.description.iconUri?.toString()) }
            }.getOrNull()
        }.orEmpty()
        /** Køen til akkurat denne appen, for [PlayingList]. Tom hvis den ikke har noen. */
        fun queueOf(pkg: String): List<ListName.Song> = instance?.current?.takeIf { it.packageName == pkg }?.let { c -> runCatching { listSongs(c.queue) }.getOrNull() }.orEmpty()
        private fun listSongs(q: List<android.media.session.MediaSession.QueueItem>?) =
            q.orEmpty().map { ListName.Song(it.queueId, it.description.title?.toString().orEmpty(), it.description.subtitle?.toString().orEmpty()) }
        /** Gi køen som er der nå til [PlayingList] (CarLink har nettopp startet). */
        fun readQueue() { instance?.run { newQueue(); publish() } }
        /** Hopp rett til en sang i køen. */
        fun playSong(id: Long) { Hub.musicPressedAt = SystemClock.elapsedRealtime(); runCatching { instance?.current?.transportControls?.skipToQueueItem(id) }; AppLog.i("music", "song chosen from the list") }
        /** Be appen spille det som ligger på adressen, uten å åpne den. false = appen har ingen økt, eller sier at den ikke kan det. */
        fun playUri(pkg: String, uri: String): Boolean = instance?.let { l ->
            runCatching {
                val c = l.msm?.getActiveSessions(l.cn())?.firstOrNull { it.packageName == pkg } ?: return@runCatching false
                if ((c.playbackState?.actions ?: 0L) and PlaybackState.ACTION_PLAY_FROM_URI == 0L) return@runCatching false
                c.transportControls.playFromUri(android.net.Uri.parse(uri), null); true
            }.getOrNull()
        } ?: false
        /** Har appen en aktiv mediesesjon (er den klar til å ta imot play)? */
        fun hasSession(pkg: String): Boolean = instance?.let { l ->
            runCatching { l.msm?.getActiveSessions(l.cn())?.any { it.packageName == pkg } }.getOrNull()
        } ?: false
        /** Varslene som ligger på enheten nå. */
        fun active(): List<StatusBarNotification> = runCatching { instance?.activeNotifications?.toList() }.getOrNull().orEmpty()
        const val MAPS_PKG = "com.google.android.apps.maps"
        private const val NAV_CHECK_MS = 30_000L
        /** Google Maps har merket en rute som navigasjon siden CarLink startet (se [NavRule.posted]). */
        @Volatile private var marksRoutes = false
        /** Google Maps på skjermen navigerer sikkert nå: varselet er merket som navigasjon. Telefonens navigasjon og en rute som bare vises, teller ikke. */
        val navigates get() = Hub.localNav.value != null && marksRoutes
        private var navSince = 0L
        private val navLost = Runnable { if (instance?.navKey == null) clearNav("CarLink lost the notifications") }
        private val navHandler = Handler(Looper.getMainLooper())     // felles for alle utgaver av lytteren
        private fun clearNavLater() { navHandler.removeCallbacks(navLost); navHandler.postDelayed(navLost, NavRule.LOST_MS) }
        private fun clearNav(why: String) {
            if (Hub.localNav.value == null) return
            Hub.localNav.value = null
            AppLog.i("nav", "arrow gone after ${(SystemClock.elapsedRealtime() - navSince) / 1000} s: $why")
        }
        fun isEnabled(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    }

    private var msm: MediaSessionManager? = null
    private var current: MediaController? = null
    private val main = Handler(Looper.getMainLooper())

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onQueueChanged(queue: MutableList<android.media.session.MediaSession.QueueItem>?) { Hub.queueChanged.value++; current?.let { if (PlayingList.active) PlayingList.queue(it.packageName, listSongs(queue)) } }
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onSessionDestroyed() = select(null)
    }
    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { select(it) }

    private fun cn() = ComponentName(this, MediaListener::class.java)
    private var lastState = ""
    private var lastSong = ""

    override fun onListenerConnected() {
        instance = this
        msm = getSystemService(MediaSessionManager::class.java)
        try { msm?.addOnActiveSessionsChangedListener(sessionsListener, cn(), main) }
        catch (e: SecurityException) { AppLog.w("music", "could not follow the music: ${e.message}") }
        select(null)
        try {
            val all = activeNotifications
            // Merkede ruter først: ellers kunne en kartnedlasting vises som pil et øyeblikk rett etter oppstart
            all?.sortedByDescending { it.notification.category == Notification.CATEGORY_NAVIGATION }?.forEach { onNotificationPosted(it) }
            // En pil fra før lytteren falt ut, der ruten tok slutt i mellomtiden: ingen andre ville fjernet den.
            // Fikk vi ikke lest varslene, vet vi ikke: vent litt på en oppdatering fra Maps
            if (navKey == null) { if (all != null) clearNav("the route ended while CarLink could not see it") else clearNavLater() }
        } catch (e: Exception) { AppLog.caught("music: reading notifications", e) }
    }

    // ---------------- Navigasjon: les Google Maps sitt navigasjonsvarsel (neste sving, avstand, ankomst)

    private var navKey: String? = null
    private var navMissing = false
    private var navPictureLogged = false

    /** Sikkerhetsnett, bare mens pila vises: står varselet der fortsatt? Henter bare det ene varselet, og spør to ganger før pila tas bort. */
    private val navCheck = object : Runnable {
        override fun run() {
            val key = navKey ?: return
            val there = runCatching { getActiveNotifications(arrayOf(key)) }.getOrNull()   // null = fikk ikke svar: prøv igjen senere
            val gone = there != null && there.none { it.key == key }
            if (gone && navMissing) return endNav("the notification was gone (safety check)")
            navMissing = gone
            main.postDelayed(this, if (gone) NavRule.DOUBT_MS else NAV_CHECK_MS)
        }
    }
    private val endNotNavigation = Runnable { endNav("Google Maps no longer navigates (the notification changed)") }
    private val endEmpty = Runnable { endNav("the notification became empty") }

    private fun stopNavTimers() { main.removeCallbacks(navCheck); main.removeCallbacks(endNotNavigation); main.removeCallbacks(endEmpty) }

    /** Vent på neste oppdatering før pila tas bort. Nye tvilsomme oppdateringer forlenger ikke ventetiden. */
    private fun endSoon(end: Runnable) {
        main.removeCallbacks(if (end === endEmpty) endNotNavigation else endEmpty)
        if (navDoubtAt == 0L) navDoubtAt = SystemClock.uptimeMillis()
        main.removeCallbacks(end); main.postAtTime(end, navDoubtAt + NavRule.DOUBT_MS)
    }
    private var navDoubtAt = 0L

    /** Pila bort, med grunnen i loggen. */
    private fun endNav(why: String) {
        if (navKey == null) return
        navKey = null
        stopNavTimers()
        clearNav(why)
    }

    /** Én linje per rute: hvor stort pilbildet fra Google Maps egentlig er (PLAN 2.16). Ingen tekst fra ruten – stedsnavn er private. */
    private fun logNavPicture(n: Notification, d: android.graphics.drawable.Drawable) = runCatching {
        val type = if (android.os.Build.VERSION.SDK_INT >= 28) n.getLargeIcon()?.type else null
        val kind = mapOf(1 to "bitmap", 2 to "resource", 5 to "adaptive bitmap")[type] ?: "type $type"
        val b = (d as? android.graphics.drawable.BitmapDrawable)?.bitmap
        AppLog.i("nav", "arrow picture: $kind, ${d.javaClass.simpleName}, ${if (b != null) "${b.width}x${b.height} at ${b.density} dpi" else "${d.intrinsicWidth}x${d.intrinsicHeight}"}, " +
            "screen ${resources.displayMetrics.densityDpi} dpi, read as 96x96")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        runCatching { Hub.onNotif?.invoke(sbn, true) }
        if (sbn.packageName != MAPS_PKG) return
        val n = sbn.notification
        val marked = n.category == Notification.CATEGORY_NAVIGATION
        val e = n.extras
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        val sub = e.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
        when (NavRule.posted(navKey, marksRoutes, sbn.key, marked, (n.flags and Notification.FLAG_ONGOING_EVENT) != 0, title.isNotBlank() || text.isNotBlank())) {
            NavRule.Do.IGNORE -> return
            NavRule.Do.END -> { endNotNavigation.run(); return }
            NavRule.Do.WAIT_NOT_NAVIGATION -> { endSoon(endNotNavigation); return }
            NavRule.Do.WAIT_EMPTY -> { endSoon(endEmpty); return }
            NavRule.Do.SHOW -> {}
        }
        val picture = try { n.getLargeIcon()?.loadDrawable(this) } catch (_: Exception) { null }
        val icon = try { picture?.toBitmap(96, 96) } catch (_: Exception) { null }
        val iconId = icon?.let { b ->
            val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); px.contentHashCode()
        } ?: 0
        if (marked) marksRoutes = true
        if (navKey != sbn.key) navPictureLogged = false
        if (navKey == null) { stopNavTimers(); main.postDelayed(navCheck, NAV_CHECK_MS) }
        if (navDoubtAt != 0L) { navDoubtAt = 0L; main.removeCallbacks(endNotNavigation); main.removeCallbacks(endEmpty) }
        navKey = sbn.key; navMissing = false
        if (Hub.localNav.value == null) {
            navSince = SystemClock.elapsedRealtime()
            AppLog.i("nav", "arrow shown: Google Maps navigates on this device" + if (marked) "" else " (not marked as navigation)")
        }
        if (picture != null && !navPictureLogged) { navPictureLogged = true; logNavPicture(n, picture) }
        Hub.localNav.value = Hub.NavInfo(title, text, sub, icon, iconId)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        runCatching { Hub.onNotif?.invoke(sbn, false) }
        if (sbn.key == navKey) endNav("the notification was removed (the route ended or Maps was closed)")
    }

    override fun onListenerDisconnected() {
        try { msm?.removeOnActiveSessionsChangedListener(sessionsListener) } catch (_: Exception) {}
        current?.unregisterCallback(callback)
        current = null
        stopNavTimers(); navKey = null
        // En ny utgave av tjenesten kan alt være koblet til (flere oppstarter på rad): ikke ødelegg for den
        if (instance !== this) return
        instance = null
        Hub.localMedia.value = null
        // Uten varslene kan ingen se når ruten slutter. Android kobler oftest til igjen på sekunder: da skal ikke pila blinke
        if (Hub.localNav.value != null) clearNavLater()
    }

    private fun pick(ctrls: List<MediaController>): MediaController? {
        // Hopp over tomme økter (f.eks. Google-appen uten noe som spilles)
        val real = ctrls.filter { it.packageName != packageName }.filter { !it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank() ||
            it.playbackState?.state == PlaybackState.STATE_PLAYING }
        return real.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: real.firstOrNull()
    }

    private var mismatches = 0

    /** Loggen 10. desember: etter tre oppstarter på rad spilte YouTube Music uten at CarLink fikk vite det. */
    private fun checkSessions() {
        val ctrls = runCatching { msm?.getActiveSessions(cn()) }.getOrNull() ?: return
        val best = pick(ctrls)
        val shown = Hub.localMedia.value
        val ok = if (best == null) shown == null else shown != null && shown.pkg == best.packageName &&
            shown.playing == playing(best.playbackState?.state) &&
            (best.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank() || shown.title == best.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE))
        if (ok) { mismatches = 0; return }
        if (++mismatches < 2) return          // kan være midt i et sangbytte: sjekk én gang til
        mismatches = 0
        AppLog.i("music", "CarLink had lost track of the music (${best?.packageName ?: "nothing playing"}) – connected again")
        runCatching { msm?.removeOnActiveSessionsChangedListener(sessionsListener) }
        runCatching { msm?.addOnActiveSessionsChangedListener(sessionsListener, cn(), main) }
            .onFailure { AppLog.w("music", "could not follow the music: ${it.message}") }
        runCatching { current?.unregisterCallback(callback) }
        current = null
        select(ctrls)
    }

    private fun select(list: List<MediaController>?) {
        val ctrls = list ?: try { msm?.getActiveSessions(cn()) } catch (_: SecurityException) { null } ?: emptyList()
        val best = pick(ctrls)
        if (best?.sessionToken != current?.sessionToken) {
            current?.unregisterCallback(callback)
            current = best
            best?.registerCallback(callback, main)
            if (best != null && PlayingList.active) { PlayingList.session(best.packageName); newQueue() }
        }
        publish()
    }

    private fun newQueue() { current?.let { c -> if (PlayingList.active) PlayingList.queue(c.packageName, runCatching { listSongs(c.queue) }.getOrDefault(emptyList())) } }

    private fun publish() {
        val c = current ?: run { Hub.localMedia.value = null; return }
        val md = c.metadata
        val ps = c.playbackState
        var art: Bitmap? = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        if (art != null && Build.VERSION.SDK_INT >= 26 && art.config == Bitmap.Config.HARDWARE) art = art.copy(Bitmap.Config.ARGB_8888, false)

        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md?.description?.title?.toString() ?: ""
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: md?.description?.subtitle?.toString() ?: ""
        // Uten bilde i sesjonen (f.eks. første sang etter en kald start): hent coveret et annet sted fra
        if (art == null && title.isNotBlank()) art = artCache["$title|$artist"] ?: run { findArt(c, md, "$title|$artist"); null }
        val album = md?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        // Bytte av sang (buffring/hopping) regnes som «spiller», så visningen ikke blinker mellom sangene
        val playing = playing(ps?.state)
        var pos = ps?.position ?: 0L
        if (ps?.state == PlaybackState.STATE_PLAYING && ps.lastPositionUpdateTime > 0) {
            pos += ((SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime) * ps.playbackSpeed).toLong()
        }
        val appName = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(c.packageName, 0)).toString()
        } catch (_: Exception) { c.packageName }

        // Sangbytte (uten tittel): så det kan ses om neste/forrige virket
        val song = "$title|$artist"
        if (title.isNotBlank() && song != lastSong) { if (lastSong.isNotEmpty()) AppLog.i("music", "new song"); lastSong = song }
        val state = "${c.packageName}:" + if (playing) "playing" else "paused"
        if (state != lastState) { lastState = state; AppLog.i("music", "on this device: $appName ${if (playing) "playing" else "paused"}") }
        val m = Hub.Media(
            title = title, artist = artist, album = album, playing = playing,
            durationMs = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
            positionMs = pos.coerceAtLeast(0), updatedAt = SystemClock.elapsedRealtime(),
            art = art, artId = Objects.hash(title, artist, album, art?.width, art?.height), app = appName, pkg = c.packageName,
        )
        Hub.noteStop(Hub.localMedia.value, m)
        Hub.localMedia.value = m
        PlayingList.song(c.packageName, title, artist, ps?.activeQueueItemId ?: -1L)
    }

    // ---------------- Cover når musikkappen ikke legger det ved (kommer ofte først ved neste sang)

    private val artCache = LinkedHashMap<String, Bitmap>()
    private val artTries = HashMap<String, Int>()

    private fun findArt(c: MediaController, md: MediaMetadata?, key: String) {
        val n = artTries[key] ?: 0
        if (n >= 4) return
        artTries[key] = n + 1
        if (artTries.size > 50) artTries.clear()
        // 1) Bildet i appens avspillingsvarsel
        val fromNotif = runCatching {
            // Bare hvis varselet gjelder denne sangen: ved sangbytte står det gamle varselet (og coveret) litt til
            activeNotifications?.filter { it.packageName == c.packageName && it.notification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString() == md?.getString(MediaMetadata.METADATA_KEY_TITLE) }
                ?.firstNotNullOfOrNull { it.notification.getLargeIcon()?.loadDrawable(this)?.toBitmap(512, 512, Bitmap.Config.ARGB_8888) }
        }.getOrNull()
        if (fromNotif != null) { AppLog.i("music", "cover taken from the notification"); gotArt(key, fromNotif); return }
        // 2) Bildeadressen i sesjonen (fil i appen eller på nett)
        val uris = listOf(MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_ART_URI, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
            .mapNotNull { md?.getString(it)?.takeIf { u -> u.isNotBlank() } } + listOfNotNull(md?.description?.iconUri?.toString())
        if (uris.isNotEmpty()) Thread {
            for (u in uris) {
                val b = runCatching {
                    val input = if (u.startsWith("http")) (java.net.URL(u).openConnection().apply { connectTimeout = 5000; readTimeout = 8000 }).getInputStream()
                        else contentResolver.openInputStream(android.net.Uri.parse(u))
                    input?.use { android.graphics.BitmapFactory.decodeStream(it) }
                }.getOrNull()
                if (b != null) { AppLog.i("music", "cover taken from the address"); main.post { gotArt(key, b) }; return@Thread }
            }
        }.start()
        // 3) Prøv igjen litt senere (appen legger ofte ved bildet etter et par sekunder)
        main.postDelayed({ publish() }, 2500L * (n + 1))
    }

    private fun gotArt(key: String, b: Bitmap) {
        val bmp = if (b.width > 800) Bitmap.createScaledBitmap(b, 800, 800 * b.height / b.width, true) else b
        artCache[key] = bmp
        while (artCache.size > 20) artCache.remove(artCache.keys.first())
        publish()
    }

    private fun doControlPkg(pkg: String, action: String): Boolean {
        val c = try { msm?.getActiveSessions(cn()) } catch (_: SecurityException) { null }?.firstOrNull { it.packageName == pkg } ?: return false
        when (action) { "play" -> c.transportControls.play(); "pause" -> c.transportControls.pause(); "next" -> c.transportControls.skipToNext() }
        return true
    }

    private fun doControl(action: String) {
        val c = current ?: run { select(null); current } ?: return
        val t = c.transportControls
        when (action) {
            "play" -> t.play()
            "pause" -> t.pause()
            "toggle" -> if (c.playbackState?.state == PlaybackState.STATE_PLAYING) t.pause() else t.play()
            "next" -> t.skipToNext()
            "prev" -> t.skipToPrevious()
            else -> MediaCommand.seekMs(action)?.let { ms ->
                if ((c.playbackState?.actions ?: 0L) and PlaybackState.ACTION_SEEK_TO != 0L) { t.seekTo(ms); AppLog.i("music", "moved to ${ms / 1000} s in the song") }
                else AppLog.i("music", "${c.packageName} does not allow moving in this song")
            }
        }
    }
}

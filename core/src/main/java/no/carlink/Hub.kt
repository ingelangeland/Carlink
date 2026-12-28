package no.carlink

import android.graphics.Bitmap
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

/** Felles tilstand i appen – deles mellom tjenesten og skjermene. */
object Hub {
    data class Media(
        val title: String = "",
        val artist: String = "",
        val album: String = "",
        val playing: Boolean = false,
        val durationMs: Long = 0,
        val positionMs: Long = 0,
        val updatedAt: Long = SystemClock.elapsedRealtime(),
        val art: Bitmap? = null,
        val artId: Int = 0,
        val app: String = "",
        val pkg: String = "",
    ) {
        fun currentPosition(): Long {
            if (!playing) return positionMs
            val p = positionMs + (SystemClock.elapsedRealtime() - updatedAt)
            return if (durationMs > 0) p.coerceAtMost(durationMs) else p
        }
    }

    data class Loc(
        val lat: Double, val lon: Double, val bearing: Float, val speed: Float, val hasBearing: Boolean,
        val accuracy: Float = 5f, val altitude: Double = 0.0,
    )

    /** Neste manøver fra Google Maps-navigasjonen på telefonen. */
    data class NavInfo(val title: String, val text: String, val sub: String, val icon: Bitmap?, val iconId: Int)

    val status = MutableStateFlow("Not started")
    val connected = MutableStateFlow(false)
    /** Bilen er slått av (bilskjermen står i hvilemodus): CarLink holder ingenting våkent. Settes av bilskjerm-appen. */
    val parked = MutableStateFlow(false)
    /** Telefonen: del musikken (hva som spiller, cover og lyd) med bilen? Av = bilen ser ingenting av telefonens musikk. */
    val shareMusic = MutableStateFlow(true)
    /** Bilens batterispenning i tideler av volt (137 = 13,7 V), lest fra bilskjermens logg. */
    val voltage = MutableStateFlow<Int?>(null)
    /** Bilens startbilde vises til dette tidspunktet (elapsedRealtime): ikke åpne andre apper før. */
    @Volatile var introUntil = 0L
    val peerName = MutableStateFlow("")
    /** Sender: lyd strømmes ut. Mottaker: lyd fra telefonen spilles av her. */
    val audioStreaming = MutableStateFlow(false)

    /** Musikk som spilles på denne enheten (via MediaListener). */
    val localMedia = MutableStateFlow<Media?>(null)
    /** Musikk mottatt fra den andre enheten. */
    val remoteMedia = MutableStateFlow<Media?>(null)
    /** Posisjon mottatt fra senderen. */
    val remoteLoc = MutableStateFlow<Loc?>(null)
    /** Når siste posisjon kom fra telefonen (elapsedRealtime) – samme posisjon to ganger gir ingen ny verdi i [remoteLoc]. */
    @Volatile var remoteLocAt = -1_000_000L
    /**
     * Googles blandede posisjon (GPS + sensorer) fra telefonen. Tunneldimmingen bruker den aldri – den bruker bare [remoteLoc] (GPS).
     */
    val fusedLoc = MutableStateFlow<Loc?>(null)
    @Volatile var fusedLocAt = -1_000_000L
    /**
     * Beste posisjon for alt unntatt tunneldimmingen (eier, 19. desember): kart, fart, GPS til andre apper på skjermen, vær, dag/natt.
     * Den blandede når den er fersk (< 3 s, så GPS tar over raskt om den uteblir) og presis (≤ 40 m), ellers GPS-posisjonen. Bare én kilde om gangen, så den ikke hopper.
     */
    val loc = MutableStateFlow<Loc?>(null)
    fun fusedActive(): Boolean { val f = fusedLoc.value; return f != null && android.os.SystemClock.elapsedRealtime() - fusedLocAt < 3000 && f.accuracy <= 40f }
    /** Sving-for-sving fra Google Maps på denne enheten (telefonen). */
    val localNav = MutableStateFlow<NavInfo?>(null)
    /** Sving-for-sving mottatt fra telefonen (bilskjermen). */
    val remoteNav = MutableStateFlow<NavInfo?>(null)
    /** Google Maps-lenker (sted/rute) delt fra telefonen. */
    val mapsLinks = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** Navigasjonsmål sendt fra telefonen. */
    val navRequests = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Lydnivå (bass/diskant, 0–1) fra lyden som spilles på skjermen – brukes av lydbølgene. */
    @Volatile var audioLow = 0f
    @Volatile var audioHigh = 0f
    @Volatile var audioLevelAt = 0L

    @Volatile var sender: ((JSONObject) -> Unit)? = null

    fun send(o: JSONObject): Boolean {
        val s = sender ?: return false
        s(o); return true
    }

    /** play / pause / toggle / next / prev – går til telefonen hvis den spiller, ellers lokalt. */
    /** Settes av demomodus, så knappene virker uten telefon. */
    @Volatile var demoHandler: ((String) -> Unit)? = null

    /** Hvilken kilde som sist begynte å spille: true = telefonen, false = musikk på denne skjermen. */
    @Volatile var remoteActive = true

    /**
     * Skal knappene/visningen følge telefonens musikk? Den som spiller vinner; spiller ingen
     * (f.eks. et lite opphold mellom to sanger), gjelder den som sist startet avspilling.
     */
    fun useRemote(c: Boolean, r: Media?, l: Media?): Boolean {
        if (!c || r == null) return false
        if (l == null) return true
        if (r.playing != l.playing) return r.playing
        return remoteActive
    }

    /**
     * Bare én kilde skal spille om gangen: starter du musikk på telefonen, pauses musikken på
     * skjermen – og omvendt. Kjøres på bilskjermen mens telefonen er koblet til.
     */
    suspend fun arbitrate() = kotlinx.coroutines.coroutineScope {
        launch {
            var was = remoteMedia.value?.playing == true
            remoteMedia.collect { r ->
                val now = r?.playing == true
                if (now && !was) {
                    remoteActive = true
                    if (localMedia.value?.playing == true) { MediaListener.control("pause"); AppLog.i("music", "phone started – paused music on the screen") }
                }
                was = now
            }
        }
        launch {
            var was = localMedia.value?.playing == true
            localMedia.collect { l ->
                val now = l?.playing == true
                if (now && !was) {
                    remoteActive = false
                    if (remoteMedia.value?.playing == true) { send(JSONObject().put("t", "cmd").put("a", "pause")); AppLog.i("music", "screen started – paused the phone") }
                }
                was = now
            }
        }
    }

    /** Bilskjermen: start musikken på skjermen fra bunnen av (også etter en kald start). Settes av CarLinkApp. */
    @Volatile var startLocalMusic: (() -> Boolean)? = null
    /** Bilskjermen: appen som vises nå (settes av CarLinkApp). */
    /** Telefonen: varsler (samtaler og SMS) mens skjermen er tilkoblet. true = nytt/endret, false = borte. */
    @Volatile var onNotif: ((android.service.notification.StatusBarNotification, Boolean) -> Unit)? = null

    /** Skjermen: telefonen sier fra at en samtale ringer/pågår (true) eller er slutt (false). */
    @Volatile var onCall: ((Boolean) -> Unit)? = null

    @Volatile var frontApp: (() -> String?)? = null
    /** Bilskjermens klokke er stilt (fra telefonen): lyset regnes ut på nytt. */
    @Volatile var clockChanged: (() -> Unit)? = null
    /** Bilskjermen: la musikkappen bruke nettet i bakgrunnen (true = appen er fortsatt stille: skriv i loggen hva som sperrer). */
    @Volatile var backgroundNet: ((String, Boolean) -> Unit)? = null
    /** Bilskjermen: åpne en app skjult bak et bilde av CarLink. Kalles på hovedtråden; den siste funksjonen åpner appen. */
    @Volatile var openHidden: ((String, () -> Unit) -> Unit)? = null
    /** Sist du trykket eller beveget joysticken/knappene (elapsedRealtime). */
    @Volatile var userActiveAt = 0L

    /** Når musikken sist gikk fra å spille til å stå stille (elapsedRealtime), på skjermen eller telefonen. null = ikke siden oppstart. */
    @Volatile private var stoppedAt: Long? = null
    /** Kalles før [localMedia] / [remoteMedia] får ny verdi. */
    fun noteStop(before: Media?, after: Media?) { if (before?.playing == true && after?.playing != true) stoppedAt = SystemClock.elapsedRealtime() }
    /** En sang i musikkappens kø. [now] = den som spilles. */
    data class Song(val id: Long, val title: String, val artist: String, val now: Boolean, val cover: String? = null)
    /** Teller opp når musikkappen på denne enheten endrer køen. */
    val queueChanged = MutableStateFlow(0)
    /** Bilskjermen: en spilleliste er delt fra telefonen (id, navn, video). Settes av CarLinkApp. */
    @Volatile var onPlaylist: ((String, String, Boolean) -> Unit)? = null
    /** Sist eieren selv styrte musikken (elapsedRealtime). */
    @Volatile var musicPressedAt = -1_000_000L
    /** CarLink sender selv en play-knapp: den kan komme tilbake hit, og er ikke et trykk fra eieren. */
    @Volatile var ownKeyUntil = -1_000_000L
    /** Bilskjermen: id-en til lista eieren har valgt for tom kø, eller null. Settes av CarLinkApp. */
    @Volatile var emptyQueueList: (() -> String?)? = null
    /** Bilskjermen: står bilen i R? null = ikke kjent (musetjenesten, som leser bilens signaler, går ikke). Settes av CarLinkApp. */
    @Volatile var reversing: (() -> Boolean?)? = null
    /** Skal «neste» starte musikken nå, i stedet for å hoppe? */
    fun nextStarts(): Boolean = MediaCommand.nextStarts(localMedia.value?.playing == true || remoteMedia.value?.playing == true, stoppedAt, SystemClock.elapsedRealtime())

    fun mediaCommand(action0: String) {
        SystemClock.elapsedRealtime().let { if (action0 != "play" || it > ownKeyUntil) musicPressedAt = it }
        demoHandler?.let { it(action0); return }
        // «Neste» når ingenting spiller: start musikken i stedet for å hoppe over en sang
        val silent = localMedia.value?.playing != true && remoteMedia.value?.playing != true
        val action = if (action0 == "next" && nextStarts()) "play" else action0
        if (action != action0) AppLog.i("music", "next pressed while nothing plays – starting the music")
        if (action == "play" && silent && startLocalMusic?.invoke() == true) return
        if (useRemote(connected.value, remoteMedia.value, localMedia.value)) {
            send(JSONObject().put("t", "cmd").put("a", action))
        } else {
            MediaListener.control(action)
        }
    }
}

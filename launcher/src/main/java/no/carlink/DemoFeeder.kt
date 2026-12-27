package no.carlink

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import no.carlink.launcher.R
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Demomodus: en simulert telefon inne i bilskjerm-appen. Gir alt skjermen ellers får fra
 * telefonen – musikk med cover og fremdrift, GPS langs en rute i Oslo i ca. 60 km/t,
 * sving-for-sving-navigasjon og lydnivåer til lydbølgene – så alt kan prøves uten telefon og bil.
 * Musikknappene (spill/pause, neste, forrige) virker også.
 */
object DemoFeeder {

    var active = false
        private set
    /** Vis navigasjonskort (neste sving). */
    @Volatile var showNav = false
    /** Lang veitekst og lang rest i navigasjonskortet (simuleringen: ingenting skal kuttes med stor skrift). */
    @Volatile var longNav = false

    private var job: Job? = null
    private var app: Context? = null
    private var idx = 0
    private var playing = true
    private var posMs = 0L
    private var posAt = 0L

    private data class Song(val title: String, val artist: String, val album: String, val durationMs: Long)

    private val songs = listOf(
        Song("Night Drive", "Northern Lights Express", "Fjord Light", 215_000),
        Song("Sea Breeze", "The Coastline", "Salt Water", 188_000),
        Song("Neon Mountain", "Polar Night", "Midwinter", 242_000),
    )

    // En runde gjennom Oslo sentrum (lat, lon)
    private val route = listOf(
        59.9111 to 10.7528, 59.9139 to 10.7450, 59.9170 to 10.7363, 59.9220 to 10.7310,
        59.9275 to 10.7335, 59.9300 to 10.7440, 59.9268 to 10.7560, 59.9200 to 10.7610, 59.9140 to 10.7600,
    )

    /**
     * Tunneltest (simuleringen): kjører i 80 km/t gjennom Lørentunnelen (Ring 3 mot Ryen, 1153 m) med åpen veg
     * før og etter. Som en ekte telefon mister den GPS-en like etter innkjøringen og får den tilbake like
     * etter utkjøringen. Punktene er hentet fra tunnelens forløp i Statens vegvesens vegdatabase.
     */
    @Volatile var tunnelTest = false
    private val tunnelRoute = listOf(
        59.937919 to 10.782016,                                                   // 400 m før tunnelen (Sinsen)
        59.936123 to 10.788238, 59.935613 to 10.789662, 59.935223 to 10.791175, 59.934804 to 10.793036,
        59.934399 to 10.794837, 59.933890 to 10.797106, 59.933337 to 10.799009, 59.932522 to 10.800554,
        59.931538 to 10.801541, 59.930558 to 10.801935, 59.929566 to 10.802048,  // tunnelen
        59.926897 to 10.803016,                                                   // 300 m etter
    )
    private const val TUNNEL_IN = 1
    private const val TUNNEL_OUT = 11

    /** Én tur gjennom tunnelen (ca. 1,9 km i 80 km/t). GPS av fra 40 m inn i tunnelen til 20 m etter. */
    private suspend fun tunnelDrive() {
        val pts = tunnelRoute
        val cum = DoubleArray(pts.size)
        for (i in 1 until pts.size) cum[i] = cum[i - 1] + RoadGeo.distance(RoadGeo.Pt(pts[i - 1].first, pts[i - 1].second), RoadGeo.Pt(pts[i].first, pts[i].second))
        val v = 22.2
        var d = 0.0
        var gpsWasOff = false
        // Står stille ved starten i 20 s, så vegdata for området rekker å lastes ned (første gang)
        android.util.Log.i("CarLinkDemo", "tunnel test: waiting 20 s at the start (road data)")
        repeat(20) {
            if (!tunnelTest || !active) return
            Hub.remoteLocAt = SystemClock.elapsedRealtime()
            Hub.remoteLoc.value = Hub.Loc(pts[0].first, pts[0].second, 0f, 0f, false, 5f, 100.0); Hub.loc.value = Hub.remoteLoc.value
            delay(1000)
        }
        android.util.Log.i("CarLinkDemo", "tunnel test: driving through Lørentunnelen")
        while (d <= cum.last() && tunnelTest && active) {
            var i = 0
            while (i < pts.size - 2 && cum[i + 1] < d) i++
            val f = ((d - cum[i]) / (cum[i + 1] - cum[i])).coerceIn(0.0, 1.0)
            val a = RoadGeo.Pt(pts[i].first, pts[i].second); val b = RoadGeo.Pt(pts[i + 1].first, pts[i + 1].second)
            val p = RoadGeo.Pt(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f)
            val gpsOff = d > cum[TUNNEL_IN] + 40 && d < cum[TUNNEL_OUT] + 20
            if (gpsOff != gpsWasOff) { gpsWasOff = gpsOff; android.util.Log.i("CarLinkDemo", if (gpsOff) "tunnel test: GPS lost (inside the tunnel)" else "tunnel test: GPS back (after the tunnel)") }
            if (!gpsOff) {
                Hub.remoteLocAt = SystemClock.elapsedRealtime()
                Hub.remoteLoc.value = Hub.Loc(p.lat, p.lon, RoadGeo.bearing(a, b).toFloat(), v.toFloat(), true, 5f, 100.0); Hub.loc.value = Hub.remoteLoc.value
            }
            d += v
            delay(1000)
        }
        android.util.Log.i("CarLinkDemo", "tunnel test: done")
    }

    private lateinit var covers: List<Bitmap?>
    private var arrow: Bitmap? = null

    fun start(ctx: Context) {
        if (active) return
        active = true
        val app = ctx.applicationContext; this.app = app
        covers = listOf(
            runCatching { BitmapFactory.decodeResource(app.resources, R.drawable.placeholder_cover) }.getOrNull(),
            gradientCover(0xFF06283D.toInt(), 0xFF1363DF.toInt(), 0xFF47B5FF.toInt()),
            gradientCover(0xFF2B0A3D.toInt(), 0xFFF72585.toInt(), 0xFFFFB703.toInt()),
        )
        arrow = turnArrow()
        Hub.demoHandler = { a -> onCommand(a) }
        Hub.peerName.value = "Demo phone"
        Hub.status.value = "Demo mode – simulated phone"
        Hub.connected.value = true
        Hub.voltage.value = 142
        Hub.audioStreaming.value = true
        idx = 0; playing = true; posMs = 0; posAt = SystemClock.elapsedRealtime()
        publish()

        job = MainScope().launch {
            // Neste låt når den er ferdig
            launch {
                while (isActive) {
                    delay(1000)
                    if (playing && currentPos() >= songs[idx].durationMs) next()
                }
            }
            // GPS: én posisjon i sekundet langs ruta, ca. 60 km/t
            launch {
                var seg = 0
                var f = 0.0
                while (isActive) {
                    if (tunnelTest) { tunnelDrive(); seg = 0; f = 0.0; continue }
                    val (aLat, aLon) = route[seg]
                    val (bLat, bLon) = route[(seg + 1) % route.size]
                    val lat = aLat + (bLat - aLat) * f
                    val lon = aLon + (bLon - aLon) * f
                    val brg = Math.toDegrees(atan2((bLon - aLon) * cos(Math.toRadians(aLat)), bLat - aLat)).let { (it + 360) % 360 }
                    Hub.remoteLocAt = android.os.SystemClock.elapsedRealtime()
                    Hub.remoteLoc.value = Hub.Loc(lat, lon, brg.toFloat(), 16.7f, true, 5f, 20.0); Hub.loc.value = Hub.remoteLoc.value
                    // segmentlengde i meter → hvor stor del av segmentet ett sekund er
                    val dy = (bLat - aLat) * 111_000.0
                    val dx = (bLon - aLon) * 111_000.0 * cos(Math.toRadians(aLat))
                    val len = max(1.0, kotlin.math.sqrt(dx * dx + dy * dy))
                    f += 16.7 / len
                    if (f >= 1.0) { f = 0.0; seg = (seg + 1) % route.size }
                    delay(1000)
                }
            }
            // Lydnivåer (bass/diskant) 50 ganger i sekundet, som når lyd strømmes
            launch {
                var t = 0.0
                while (isActive) {
                    t += 0.02
                    if (playing) {
                        val beat = 0.5 + 0.5 * max(0.0, sin(t * 2 * Math.PI * 2.0))      // 120 bpm
                        Hub.audioLow = (0.25 + 0.55 * beat * (0.7 + 0.3 * sin(t * 0.7))).toFloat()
                        Hub.audioHigh = (0.20 + 0.25 * (0.5 + 0.5 * sin(t * 9.0)) * (0.6 + 0.4 * sin(t * 0.4))).toFloat()
                        Hub.audioLevelAt = SystemClock.elapsedRealtime()
                    }
                    delay(20)
                }
            }
            // Navigasjon: avstanden telles ned, ny instruksjon når den er nådd
            launch {
                val steps = listOf(
                    "Turn right" to "onto Ringveien",
                    "Keep left" to "toward E18 Drammen",
                    "At the roundabout, take the 2nd exit" to "Kongsveien",
                    "Turn left" to "onto Fjordveien",
                )
                var step = 0
                var dist = 600
                var minutes = 14
                while (isActive) {
                    Hub.remoteNav.value = if (!showNav) null else if (longNav) Hub.NavInfo("1.2 km",
                        "At the roundabout, take the 2nd exit onto Ring 3 toward E18/Drammen/Ålgård and keep right at the fork",
                        "12 hr 45 min · 1,204 km · 11:45 PM ETA", arrow, 99) else {
                        val d = if (dist >= 1000) "%.1f km".format(dist / 1000f) else "${(dist / 10) * 10} m"
                        Hub.NavInfo(d, "${steps[step].first} ${steps[step].second}", "$minutes min · ${minutes * 1} km · arrive 14:46", arrow, step)
                    }
                    dist -= 17
                    if (dist <= 0) { step = (step + 1) % steps.size; dist = 400 + step * 250; if (minutes > 1) minutes-- }
                    delay(1000)
                }
            }
        }
    }

    fun stop() {
        job?.cancel(); job = null
        active = false
        Hub.demoHandler = null
        Hub.connected.value = false
        Hub.audioStreaming.value = false
        Hub.remoteMedia.value = null
        Hub.remoteNav.value = null
        Hub.remoteLoc.value = null; Hub.loc.value = Hub.remoteLoc.value
        Hub.status.value = "Demo mode off"
    }

    private fun currentPos() = if (playing) posMs + (SystemClock.elapsedRealtime() - posAt) else posMs

    /** Simuleringen: liksom-meldinger og liksom-samtale, så vinduene kan ses på bildene. */
    fun phoneDemo(what: String) {
        CarPhone.allowed.value = true
        val now = System.currentTimeMillis()
        fun m(id: String, conv: String, who: String, text: String, ago: Long, me: Boolean = false, app: String = "SMS", num: String = "") =
            CarPhone.Msg(id, conv, who, if (me) "" else who, text, now - ago, me, app, num)
        CarPhone.msgs.value = listOf(
            m("1", "sms:90000000", "Kari Nordmann", "Er du på vei hjem?", 780_000, num = "900 00 000"),
            m("2", "sms:90000000", "Kari Nordmann", "Ja, er der om 20 min", 540_000, me = true, num = "900 00 000"),
            m("3", "sms:90000000", "Kari Nordmann", "Hei! Kan du handle litt melk på vei hjem?", 120_000, num = "900 00 000"),
            m("4", "sms:22000000", "Tannlegen", "Påminnelse: Du har time i morgen kl. 10:15. Ring oss hvis det ikke passer.", 5_400_000, num = "22 00 00 00"),
            m("5", "com.whatsapp:Ola Nordmann", "Ola Nordmann", "Ses på trening i kveld?", 9_000_000, app = "WhatsApp"),
            m("6", "sms:41000000", "Mamma", "Takk for i går!", 90_000_000, num = "410 00 000")).sortedByDescending { it.at }
        CarPhone.unreadConvs.value = setOf("sms:90000000", "sms:22000000"); CarPhone.unread.value = 2
        fun n(id: String, pkg: String, app: String, ti: String, x: String, ago: Long) = CarNotifs.Notif(id, pkg, app, ti, x, now - ago)
        CarNotifs.list.value = listOf(
            n("n1", "com.snapchat.android", "Snapchat", "Kari Nordmann", "Added to their story", 60_000),
            n("n2", "com.google.android.calendar", "Calendar", "Dentist", "Tomorrow 10:15 · Storgata 12", 1_500_000),
            n("n3", "com.google.android.gm", "Gmail", "Statens vegvesen", "Your EU control is due in January", 3_000_000),
            n("n4", "com.instagram.android", "Instagram", "ola.nordmann", "liked your photo", 7_000_000),
            n("n5", "no.nrk.yr", "Yr", "Weather warning", "Icy roads tonight in Rogaland", 12_000_000))
        CarNotifs.unread.value = 3
        fun p(n: String, num: String, ty: String = "Mobile") = CarPhone.Person(n, num, "", 0, ty)
        val fav = listOf(p("Kari Nordmann", "900 00 000"), p("Ola Nordmann", "901 00 000"), p("Mamma", "410 00 000"), p("Pappa", "411 00 000"),
            p("Jobben", "22 00 00 01", "Work"), p("Barnehagen", "22 00 00 02", "Home"), p("Per Hansen", "412 34 567"), p("Lise Berg", "413 00 000"), p("Hytta", "61 00 00 00", "Home"))
        val contacts = (fav + listOf(p("Anne Berg", "414 00 000"), p("Arne Dahl", "415 00 000"), p("Bente Lie", "416 00 000"), p("Christoffer Holm", "417 00 000", "Work"),
            p("Jarle Bakke", "527 11 200"), p("Lars Jensen", "418 00 000", "Work"), p("Tannlegen", "22 00 00 00", "Work"), p("Verkstedet", "23 00 00 00", "Work"))).sortedBy { it.name }
        CarPhone.book.value = CarPhone.Book(fav,
            listOf(CarPhone.Person("Verkstedet", "23 00 00 00", "missed", now - 3_600_000), CarPhone.Person("Kari Nordmann", "900 00 000", "out", now - 7_200_000),
                CarPhone.Person("Mamma", "410 00 000", "in", now - 90_000_000), CarPhone.Person("Jobben", "22 00 00 01", "missed", now - 95_000_000)),
            contacts, true)
        // Meldingskortet: samme vei som fra telefonen – to nye meldinger, og en gammel som ikke skal telles med
        if (what == "message") {
            AppLog.mirror = true      // CarLinks egen logg også til systemloggen, så simuleringen kan sjekke at kortet kom
            CarPhone.received(app ?: return, org.json.JSONObject().put("t", "phone").put("on", true))
            fun j(id: String, at: Long, text: String) = org.json.JSONObject().put("id", id).put("c", "sms:90000000").put("ti", "Kari Nordmann").put("f", "Kari Nordmann")
                .put("x", text).put("at", at).put("me", false).put("a", "SMS").put("p", "900 00 000")
            CarPhone.received(app ?: return, org.json.JSONObject().put("t", "msgs").put("live", true).put("m", org.json.JSONArray()
                .put(j("d1", now - 3_600_000, "Gammel")).put(j("d2-$now", now + 1000, "Hei!")).put(j("d3-$now", now + 2000, "Er du framme snart?"))))
        }
        CarPhone.call.value = if (what == "ring") CarPhone.Call("ring", "Kari Nordmann", "900 00 000", "Mobile", last = "Last call yesterday 18:40") else null
    }

    /**
     * Simuleringen: oppdiktede avtaler og en oppdiktet turnus, regnet fra i dag og gjennom de samme meldingene som fra telefonen. «home», «work», «out»
     * (reisedag), «noshift», «long», «noaccess» eller «offline» (telefonen frakoblet). Bare fra simuleringen: turnusen lagres på skjermen.
     */
    fun calendarDemo(ctx: Context, what: String) {
        AppLog.mirror = true
        if (what == "offline") { Hub.connected.value = false; CarCalendar.disconnected(); return }
        Hub.connected.value = true
        val zone = java.util.TimeZone.getDefault(); val today = CalendarRules.dayOf(System.currentTimeMillis(), zone)
        fun at(day: Int, hour: Int, min: Int) = java.util.Calendar.getInstance(zone).run { val d = CalendarRules.date(today + day); clear(); set(d.year, d.month - 1, d.day, hour, min); timeInMillis }
        fun a(day: Int, hour: Int, min: Int, title: String, place: String = "") = Appointment(title, place, at(day, hour, min), at(day, hour, min) + 3_600_000, false)
        fun whole(day: Int, title: String, days: Int = 1) = Appointment(title, "", (today + day).toLong(), (today + day + days - 1).toLong(), true)
        val list = listOf(whole(-9, "Visit from the family", 3), a(-3, 14, 0, "Safety meeting", "Meeting room 2"), a(0, 9, 0, "Dentist", "Main street 12"),
            a(0, 12, 30, "Car service, summer tyres", "The workshop"), a(0, 18, 0, "Football practice", "Sports hall"), a(1, 17, 0, "Parents' meeting", "School"),
            a(3, 8, 15, "Annual inspection of the heat pump and the chimney, remember to clear the hallway first", "At home"), a(3, 19, 0, "Dinner with Kari and Ola", "Restaurant by the harbour"),
            whole(6, "Per's birthday"), a(9, 11, 0, "Haircut", "Main street 4"), a(15, 6, 40, "Train to the airport", "Platform 3"))
        val more = if (what == "long") (0..5).map { a(0, 19, it * 5, "Something more $it", "Somewhere") } else emptyList()
        val span = Appointments(CalendarSpan.first(today), CalendarSpan.last(today), if (what == "noaccess") emptyList() else list + more, access = what != "noaccess")
        CarCalendar.received(ctx, org.json.JSONObject(CalendarMessages.appointments(span).toString()))
        val into = when (what) { "work" -> 12; "out" -> 0; else -> 20 }
        CarCalendar.received(ctx, org.json.JSONObject(CalendarMessages.shift(if (what == "noshift") null else Rotation(15, 20, today - into)).toString()))
    }

    private fun onCommand(a: String) {
        when (a) {
            "toggle" -> { posMs = currentPos(); posAt = SystemClock.elapsedRealtime(); playing = !playing; Hub.audioStreaming.value = playing }
            "play" -> { posAt = SystemClock.elapsedRealtime(); playing = true }
            "pause" -> { posMs = currentPos(); playing = false }
            "next" -> { next(); return }
            "prev" -> { if (currentPos() > 3000) { posMs = 0 } else { idx = (idx + songs.size - 1) % songs.size; posMs = 0 }; posAt = SystemClock.elapsedRealtime() }
            else -> MediaCommand.seekMs(a)?.let { posMs = it; posAt = SystemClock.elapsedRealtime() }
        }
        publish()
    }

    private fun next() {
        idx = (idx + 1) % songs.size
        posMs = 0; posAt = SystemClock.elapsedRealtime(); playing = true
        publish()
    }

    /** Simuleringen: hvordan coveret er – «dark», «light», «nocover» (sang uten cover), «none» (ingen musikk) eller «pause» (coveret som det er). */
    private var special = ""
    fun songDemo(what: String) {
        if (what != "pause") special = what
        idx = 0; posMs = 60_000; posAt = SystemClock.elapsedRealtime(); playing = what != "pause" && what != "none"
        Hub.audioStreaming.value = playing
        publish()
    }
    private val light by lazy { gradientCover(0xFFF7E3BD.toInt(), 0xFFF2A65A.toInt(), 0xFFFFF6DC.toInt()) }

    private fun publish() {
        if (special == "none") { Hub.remoteMedia.value = null; return }
        if (special == "light" || special == "nocover") {
            Hub.remoteMedia.value = Hub.Media(title = "Golden Hour", artist = "Sunset Hills", album = special, playing = playing, durationMs = 215_000,
                positionMs = currentPos(), updatedAt = SystemClock.elapsedRealtime(), art = if (special == "light") light else null, artId = if (special == "light") 9010 else 9011, app = "TIDAL")
            return
        }
        val s = songs[idx]
        Hub.remoteMedia.value = Hub.Media(
            title = s.title, artist = s.artist, album = s.album, playing = playing,
            durationMs = s.durationMs, positionMs = currentPos(), updatedAt = SystemClock.elapsedRealtime(),
            art = covers.getOrNull(idx), artId = 9000 + idx, app = "TIDAL",
        )
    }

    /** Enkle, fargerike fiktive cover for låt 2 og 3 (så fargebyttet kan testes). */
    private fun gradientCover(c1: Int, c2: Int, c3: Int): Bitmap {
        val s = 512
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, s.toFloat(), c1, c2, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, s.toFloat(), s.toFloat(), p)
        p.shader = RadialGradient(s * 0.7f, s * 0.35f, s * 0.35f, c3, c3 and 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawCircle(s * 0.7f, s * 0.35f, s * 0.35f, p)
        p.shader = null; p.color = 0x66000000
        c.drawRect(0f, s * 0.72f, s.toFloat(), s.toFloat(), p)
        return b
    }

    private fun turnArrow(): Bitmap {
        val s = 96
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); style = Paint.Style.STROKE; strokeWidth = 10f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        val path = Path().apply { moveTo(30f, 86f); lineTo(30f, 46f); quadTo(30f, 30f, 46f, 30f); lineTo(72f, 30f) }
        c.drawPath(path, p)
        p.style = Paint.Style.FILL
        c.drawPath(Path().apply { moveTo(70f, 14f); lineTo(90f, 30f); lineTo(70f, 46f); close() }, p)
        return b
    }
}

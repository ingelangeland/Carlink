package no.carlink

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Følger telefonens posisjon mot vegdata: hvilken fartsgrense som gjelder, og om bilen er (eller
 * straks kommer) inn i en tunnel – da dempes skjermen (Brightness). Reglene ligger i [SpeedLimitLogic]
 * og [TunnelLogic] og testes automatisk. Står stille når bilen er av, og når ingen av funksjonene er på.
 */
object RoadWatch {
    data class Speed(val limit: Int?, val sure: Boolean)

    val speed = MutableStateFlow(Speed(null, false))
    val inTunnel = MutableStateFlow(false)

    private val speedLogic = SpeedLimitLogic()
    private val tunnelLogic = TunnelLogic()
    private val main = Handler(Looper.getMainLooper())
    private var job: Job? = null
    @Volatile private var lastGoodAt = -1_000_000_000L
    private var lastReason = ""
    private var lastLocAt = -1L
    private var lastSpeedLocAt = -1L
    private var hasData = false
    private var gpsLostLogged = false
    /** Sporet: de siste posisjonene (høyst [TRACK_MS] gamle), eldste først. */
    private val track = ArrayDeque<Pair<Long, RoadGeo.Pt>>()
    private const val TRACK_MS = 6_000L

    fun speedSignOn(ctx: Context) = ctx.prefs().getBoolean("speedSign", true)
    fun tunnelDimOn(ctx: Context) = ctx.prefs().getBoolean("tunnelDim", true)

    /** Vet vi hvor bilen er (god GPS siste 30 min, telefonen tilkoblet)? Ellers brukes reserveregelen for lys. */
    fun positionKnown(): Boolean = Hub.connected.value && SystemClock.elapsedRealtime() - lastGoodAt < 30 * 60_000L

    fun start(ctx: Context) {
        if (job != null) return
        val app = ctx.applicationContext
        job = CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            launch { Hub.remoteLoc.collect { runCatching { step(app) } } }
            // Den blandede posisjonen oppdaterer bare fartsgrensen – tunnelreglene får akkurat de samme kallene som før
            launch { Hub.fusedLoc.collect { runCatching { step(app, speedOnly = true) } } }
            // Også uten nye posisjoner (GPS-en borte i tunnelen): sjekk annethvert sekund
            while (isActive) { delay(2000); runCatching { step(app) } }
        }
    }

    @Synchronized private fun step(ctx: Context, speedOnly: Boolean = false) {
        if (Hub.parked.value) return
        if (!speedSignOn(ctx) && !tunnelDimOn(ctx)) return
        val now = SystemClock.elapsedRealtime()
        val l = Hub.remoteLoc.value
        val locAt = Hub.remoteLocAt
        val fresh = !speedOnly && locAt != lastLocAt
        if (!speedOnly) lastLocAt = locAt
        val gpsOk = l != null && now - Hub.remoteLocAt < 5000 && l.accuracy <= 40f
        val heading = if (l != null && l.hasBearing && l.speed > 2f) l.bearing.toDouble() else null
        var lines: List<RoadGeo.Line> = emptyList()
        var here: RoadGeo.Match? = null
        var ahead: RoadGeo.Match? = null
        var near = false
        // ---- Tunnel: bare telefonens GPS-posisjon, nøyaktig som før (eier, 19. desember)
        if (!speedOnly && gpsOk && l != null) {
            lastGoodAt = now
            val p = RoadGeo.Pt(l.lat, l.lon)
            lines = RoadData.around(ctx, p, heading?.let { RoadGeo.destination(p, it, 1500.0) })
            hasData = RoadData.has(p)
            val tunnelLines = lines.filter { it.kind == RoadGeo.Kind.TUNNEL }
            if (tunnelLines.isNotEmpty()) {
                if (inTunnel.value) near = RoadGeo.match(tunnelLines, p, null, 45.0, 90.0) != null
                here = RoadGeo.match(tunnelLines, p, heading, 25.0, 45.0)
                if (heading != null) ahead = RoadGeo.match(tunnelLines, RoadGeo.destination(p, heading, l.speed * 3.0), heading, 25.0, 45.0)
                // Hent vegdata ved begge endene av tunnelen nå, mens det er dekning – så neste tunnel er kjent ved utkjøring
                (here ?: ahead)?.line?.pts?.let { pts -> RoadData.prefetch(ctx, pts.first()); RoadData.prefetch(ctx, pts.last()) }
            }
        }
        // ---- Fartsgrense: Googles blandede posisjon når telefonen sender den (fersk og presis), ellers GPS-posisjonen som før
        val fl = Hub.fusedLoc.value
        val useFused = fl != null && now - Hub.fusedLocAt < 5000 && fl.accuracy <= 40f
        val sl = if (useFused) fl else l
        val slAt = if (useFused) Hub.fusedLocAt else locAt
        val sFresh = slAt != lastSpeedLocAt
        lastSpeedLocAt = slAt
        val sOk = useFused || gpsOk
        var candidates: List<RoadGeo.Match> = emptyList()
        if (sOk && sl != null) {
            val sp = RoadGeo.Pt(sl.lat, sl.lon)
            val sHeading = if (sl.hasBearing && sl.speed > 2f) sl.bearing.toDouble() else null
            // Vegdataene rundt GPS-posisjonen dekker også den blandede (noen meter unna); uten GPS hentes de rundt den blandede
            if (lines.isEmpty()) lines = RoadData.around(ctx, sp, sHeading?.let { RoadGeo.destination(sp, it, 1500.0) })
            val speedLines = lines.filter { it.kind == RoadGeo.Kind.SPEED }
            // Hele sporet de siste sekundene avgjør mellom veger som ligger nær hverandre (kryss, parallelle veger)
            while (track.isNotEmpty() && now - track.first().first > TRACK_MS) track.removeFirst()
            candidates = RoadGeo.withTrack(RoadGeo.candidates(speedLines, sp, sHeading), track.map { it.second })
            if (sFresh) track.addLast(now to sp)
        } else track.clear()
        if (!speedOnly) {
        val t = tunnelLogic.update(now, gpsOk, here, ahead, if (gpsOk) l?.speed?.toDouble() else null, hasData, Brightness.carLights(ctx), fresh, near)
        // Til feilsøking av tunneler som ikke ble dimmet: når GPS-en forsvinner i fart, og hva CarLink gjorde
        if (!gpsOk && !gpsLostLogged && now - lastGoodAt in 5_000..60_000 && l != null && l.speed > 5f) {
            gpsLostLogged = true
            AppLog.i("road", "GPS lost at ${(l.speed * 3.6f).toInt()} km/h (accuracy ${l.accuracy.toInt()} m, car lights ${if (Brightness.carLights(ctx)) "on" else "off"}, road data ${if (hasData) "yes" else "no"}) – ${if (t.inTunnel) "tunnel" else "not a tunnel"}")
        } else if (gpsOk && gpsLostLogged) { gpsLostLogged = false; AppLog.i("road", "GPS back") }
        if (t.changed) {
            inTunnel.value = t.inTunnel
            val msg = if (t.inTunnel) "tunnel – dimming the screen (${t.reason})" else "tunnel over – light back (${t.reason})"
            AppLog.i("road", msg)
            android.util.Log.i("CarLinkRoad", msg)   // også i systemloggen (få linjer), så simuleringen kan sjekke det
            main.post { Brightness.tick(ctx) }
        } else if (t.inTunnel && t.reason != lastReason) AppLog.i("road", "tunnel: ${t.reason}")
        lastReason = t.reason
        }
        val tIn = inTunnel.value
        val s = speedLogic.update(now, sOk, candidates, tIn, sFresh)
        val sp = Speed(s.limit, s.sure)
        if (sp != speed.value) {
            if (sp.limit != speed.value.limit) {
                val msg = "speed limit ${s.limit ?: "unknown"}${if (s.limit != null && !s.sure) " (not sure)" else ""}" +
                    (candidates.firstOrNull()?.let { " · road ${it.dist.toInt()} m away, ${it.headingDiff.toInt()}° off" } ?: "") +
                    if (tIn) " · in tunnel" else ""
                AppLog.i("road", msg)
                android.util.Log.i("CarLinkRoad", msg)
            }
            speed.value = sp
        }
    }
}

package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automatiske tester for vegdata, fartsgrense og tunnel. Kjøres på GitHub før hver ny versjon
 * publiseres, så en feil som er rettet ikke kommer tilbake.
 */
class RoadTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    // En rett veg nordover (80 km/h) og en kryssende veg østover (50 km/h), ved 60° nord
    private val north = RoadGeo.Line(RoadGeo.Kind.SPEED, 80, "", listOf(RoadGeo.Pt(60.0, 10.0), RoadGeo.Pt(60.01, 10.0)))
    private val east = RoadGeo.Line(RoadGeo.Kind.SPEED, 50, "", listOf(RoadGeo.Pt(60.005, 9.99), RoadGeo.Pt(60.005, 10.01)))
    private val tunnel = RoadGeo.Line(RoadGeo.Kind.TUNNEL, 0, "Testtunnelen", listOf(RoadGeo.Pt(60.004, 10.0), RoadGeo.Pt(60.006, 10.0)))

    // ---------------------------------------------------------------- lesing av vegdata

    @Test fun wktIsLatLon() {
        val l = RoadGeo.parseWkt("LINESTRING Z (59.907 10.762 5.1,59.908 10.763 5.4)")
        assertEquals(1, l.size)
        assertEquals(59.907, l[0][0].lat, 1e-9)
        assertEquals(10.762, l[0][0].lon, 1e-9)
    }

    @Test fun multiLineString() {
        val l = RoadGeo.parseWkt("MULTILINESTRING Z ((59.1 10.1 1,59.2 10.2 1),(59.3 10.3 1,59.4 10.4 1,59.5 10.5 1))")
        assertEquals(2, l.size)
        assertEquals(3, l[1].size)
    }

    @Test fun realNvdbSpeedLimits() {
        val page = RoadParse.parsePage(res("nvdb-105-oslo.json"), RoadParse.TYPE_SPEED)
        assertTrue(page.lines.isNotEmpty())
        assertTrue(page.lines.all { it.value in 5..130 && it.kind == RoadGeo.Kind.SPEED })
        assertEquals(50, page.lines.first().value)
        assertNotNull("a full page must give a token for the next page", page.next)
        // Koordinatene ligger i Oslo (breddegrad ~59.9, lengdegrad ~10.7): ikke byttet om
        assertTrue(page.lines.first().pts.all { it.lat in 59.0..60.5 && it.lon in 10.0..11.5 })
    }

    @Test fun realNvdbTunnels() {
        val page = RoadParse.parsePage(res("nvdb-67-oslo.json"), RoadParse.TYPE_TUNNEL)
        assertTrue(page.lines.isNotEmpty())
        assertTrue(page.lines.any { it.name.contains("Opera") })
    }

    /** Ekte hårnålssvinger (Trollstigen): etter klipping og forenkling skal vegen fortsatt ligge der den ligger. */
    @Test fun windingRoadKeepsItsBends() {
        val page = RoadParse.parsePage(res("nvdb-105-svinger.json"), RoadParse.TYPE_SPEED)
        val longest = page.lines.maxByOrNull { it.pts.size }!!
        assertTrue("the road must not be a straight line", longest.pts.size > 100)
        val lines = page.lines.flatMap { l -> RoadGeo.clip(l.pts, 62.437, 7.634, 62.463, 7.686).map { RoadGeo.Line(l.kind, l.value, l.name, RoadGeo.simplify(it)) } }
        assertTrue(lines.sumOf { it.pts.size } < page.lines.sumOf { it.pts.size })
        var checked = 0
        for (i in 0 until longest.pts.size - 1) {
            val p = longest.pts[i]
            if (p.lat !in 62.44..62.46 || p.lon !in 7.64..7.68) continue
            val m = RoadGeo.candidates(lines, p, RoadGeo.bearing(p, longest.pts[i + 1])).firstOrNull()
            assertNotNull("no road found at point $i", m)
            assertTrue("road ${m!!.dist} m away at point $i", m.dist < 3.0)
            checked++
        }
        assertTrue(checked > 50)
    }

    @Test fun storageRoundTrip() {
        val lines = listOf(north, tunnel)
        val back = RoadParse.decode(RoadParse.encode(lines))
        assertEquals(2, back.size)
        assertEquals(80, back[0].value)
        assertEquals("Testtunnelen", back[1].name)
        assertEquals(60.01, back[0].pts[1].lat, 1e-6)
    }

    // ---------------------------------------------------------------- kartmatching

    @Test fun matchesRoadInDrivingDirection() {
        val p = RoadGeo.Pt(60.0049, 10.00005)   // like ved krysset, rett ved den nordgående vegen
        assertEquals(80, RoadGeo.match(listOf(north, east), p, heading = 0.0)!!.line.value)
        assertEquals(50, RoadGeo.match(listOf(north, east), p, heading = 90.0)!!.line.value)
        // Kjører sørover på samme veg: fortsatt samme veg
        assertEquals(80, RoadGeo.match(listOf(north, east), RoadGeo.Pt(60.002, 10.0001), heading = 180.0)!!.line.value)
    }

    @Test fun noMatchFarFromRoad() {
        assertNull(RoadGeo.match(listOf(north), RoadGeo.Pt(60.005, 10.002), heading = 0.0))   // ca. 110 m unna
    }

    // ---------------------------------------------------------------- fartsgrense

    @Test fun speedLimitIsSureOnClearRoad() {
        val s = SpeedLimitLogic()
        val c = RoadGeo.candidates(listOf(north), RoadGeo.Pt(60.002, 10.00002), 0.0)
        val out = s.update(0, true, c, false)
        assertEquals(80, out.limit); assertTrue(out.sure)
    }

    @Test fun speedLimitGreyAtCrossing() {
        val s = SpeedLimitLogic()
        val c = RoadGeo.candidates(listOf(north, east), RoadGeo.Pt(60.00502, 10.00002), null)
        val out = s.update(0, true, c, false)
        assertNotNull(out.limit); assertFalse("two roads equally near: not sure", out.sure)
    }

    @Test fun speedLimitKeptInTunnelThenForgotten() {
        val s = SpeedLimitLogic()
        s.update(0, true, RoadGeo.candidates(listOf(north), RoadGeo.Pt(60.002, 10.0), 0.0), false)
        assertEquals(80, s.update(60_000, false, emptyList(), inTunnel = true).limit)
        // Like etter tunnelen, før GPS-en er tilbake: fortsatt grå (19. desember – før ble det «ukjent» her)
        val after = s.update(61_000, false, emptyList(), inTunnel = false)
        assertEquals(80, after.limit); assertFalse(after.sure)
        assertNull(s.update(60_000 + SpeedLimitLogic.HOLD_MS + 1, false, emptyList(), inTunnel = false).limit)
    }

    @Test fun limitKeptGreyShortlyWithoutRoad() {
        val s = SpeedLimitLogic()
        s.update(0, true, RoadGeo.candidates(listOf(north), RoadGeo.Pt(60.002, 10.0), 0.0), false)
        val gap = s.update(30_000, true, emptyList(), false)
        assertEquals(80, gap.limit); assertFalse(gap.sure)
        assertNull(s.update(SpeedLimitLogic.HOLD_MS + 1, true, emptyList(), false).limit)
    }

    @Test fun newSignOnTheSameRoadAtOnce() {
        val s = SpeedLimitLogic()
        val next = RoadGeo.Line(RoadGeo.Kind.SPEED, 50, "", listOf(RoadGeo.Pt(60.01, 10.0), RoadGeo.Pt(60.02, 10.0)))
        val both = listOf(north, next)
        assertEquals(80, s.update(0, true, RoadGeo.candidates(both, RoadGeo.Pt(60.009, 10.0), 0.0), false).limit)
        // 12 m fra vegen (ikke et «sterkt» treff), men strekningen fortsetter vegen bilen var på: nytt skilt med en gang
        val out = s.update(1000, true, RoadGeo.candidates(both, RoadGeo.Pt(60.0102, 10.000216), 0.0), false)
        assertEquals(50, out.limit); assertTrue(out.sure)
    }

    @Test fun trackDecidesBetweenParallelRoads() {
        val side = RoadGeo.Line(RoadGeo.Kind.SPEED, 40, "", listOf(RoadGeo.Pt(60.0, 10.00036), RoadGeo.Pt(60.01, 10.00036)))
        val both = listOf(north, side)
        // GPS-en hopper 14 m mot sidevegen, men sporet de siste sekundene ligger på hovedvegen
        val p = RoadGeo.Pt(60.005, 10.00025)
        assertEquals(40, RoadGeo.candidates(both, p, 0.0).first().line.value)
        val track = (1..4).map { RoadGeo.Pt(60.005 - it * 0.0002, 10.0) }
        assertEquals(80, RoadGeo.withTrack(RoadGeo.candidates(both, p, 0.0), track).first().line.value)
        // Uten spor (eller bare én veg) endres ingenting
        assertEquals(40, RoadGeo.withTrack(RoadGeo.candidates(both, p, 0.0), emptyList()).first().line.value)
    }

    @Test fun distanceToLine() {
        assertEquals(0.0, RoadGeo.distToLine(north, RoadGeo.Pt(60.005, 10.0)), 0.01)
        assertEquals(RoadGeo.TRACK_CAP_M, RoadGeo.distToLine(north, RoadGeo.Pt(60.005, 10.01)), 0.01)
    }

    @Test fun joinedRoads() {
        val next = RoadGeo.Line(RoadGeo.Kind.SPEED, 50, "", listOf(RoadGeo.Pt(60.01, 10.0), RoadGeo.Pt(60.02, 10.0)))
        assertTrue(SpeedLimitLogic.joined(north, next))
        assertTrue(SpeedLimitLogic.joined(north, north))
        assertFalse(SpeedLimitLogic.joined(next, RoadGeo.Line(RoadGeo.Kind.SPEED, 50, "", listOf(RoadGeo.Pt(60.0, 10.0), RoadGeo.Pt(60.005, 10.0)))))
    }

    // ---------------------------------------------------------------- tunnel (avspilt kjøretur)

    /** Kjører nordover gjennom testtunnelen med 72 km/h; GPS-en forsvinner inne i tunnelen. */
    @Test fun driveThroughTunnel() {
        val t = TunnelLogic()
        val lines = listOf(tunnel)
        val v = 20.0   // m/s
        var entered = -1L; var left = -1L
        var now = 0L
        var lat = 60.0
        while (lat < 60.0075) {
            val p = RoadGeo.Pt(lat, 10.0)
            val insideTrueTunnel = lat in 60.0042..60.0058
            val gpsOk = !insideTrueTunnel
            val here = if (gpsOk) RoadGeo.match(lines, p, 0.0, 25.0, 45.0) else null
            val ahead = if (gpsOk) RoadGeo.match(lines, RoadGeo.destination(p, 0.0, v * 3), 0.0, 25.0, 45.0) else null
            val out = t.update(now, gpsOk, here, ahead, v, hasRoadData = true, lights = false)
            if (out.changed && out.inTunnel) entered = now
            if (out.changed && !out.inTunnel) left = now
            now += 1000; lat += v / 110_574.0
        }
        assertTrue("dims before the tunnel mouth", entered in 0..((60.004 - 60.0) * 110_574 / v * 1000).toLong())
        assertTrue("light comes back after the tunnel", left > 0)
        val exitAt = ((60.006 - 60.0) * 110_574 / v * 1000).toLong()
        assertTrue("not long after the exit", left - exitAt in 0..4000)
    }

    /**
     * Samme tur som simuleringens demotur: 80 km/t gjennom Lørentunnelen (Ring 3 mot Ryen) med ekte
     * tunneldata fra vegdatabasen. GPS borte fra 40 m inn i tunnelen til 20 m etter.
     */
    @Test fun driveThroughLorentunnelen() {
        val tunnels = RoadParse.parsePage(res("nvdb-67-loren.json"), RoadParse.TYPE_TUNNEL).lines
        val route = listOf(
            59.937919 to 10.782016,
            59.936123 to 10.788238, 59.935613 to 10.789662, 59.935223 to 10.791175, 59.934804 to 10.793036,
            59.934399 to 10.794837, 59.933890 to 10.797106, 59.933337 to 10.799009, 59.932522 to 10.800554,
            59.931538 to 10.801541, 59.930558 to 10.801935, 59.929566 to 10.802048,
            59.926897 to 10.803016,
        ).map { RoadGeo.Pt(it.first, it.second) }
        val cum = DoubleArray(route.size)
        for (i in 1 until route.size) cum[i] = cum[i - 1] + RoadGeo.distance(route[i - 1], route[i])
        val v = 22.2
        val t = TunnelLogic()
        var d = 0.0; var now = 0L
        var dimAt = -1.0; var brightAt = -1.0
        while (d <= cum.last()) {
            var i = 0
            while (i < route.size - 2 && cum[i + 1] < d) i++
            val f = ((d - cum[i]) / (cum[i + 1] - cum[i])).coerceIn(0.0, 1.0)
            val a = route[i]; val b = route[i + 1]
            val p = RoadGeo.Pt(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f)
            val h = RoadGeo.bearing(a, b)
            val gpsOk = !(d > cum[1] + 40 && d < cum[11] + 20)
            val here = if (gpsOk) RoadGeo.match(tunnels, p, h, 25.0, 45.0) else null
            val ahead = if (gpsOk) RoadGeo.match(tunnels, RoadGeo.destination(p, h, v * 3), h, 25.0, 45.0) else null
            val out = t.update(now, gpsOk, here, ahead, if (gpsOk) v else null, hasRoadData = true, lights = false)
            if (out.changed && out.inTunnel && dimAt < 0) dimAt = d
            if (out.changed && !out.inTunnel) brightAt = d
            d += v; now += 1000
        }
        assertTrue("dims at or just before the tunnel mouth (dimmed at ${dimAt.toInt()} m, mouth at ${cum[1].toInt()} m)",
            dimAt in (cum[1] - 80)..(cum[1] + 40))
        assertTrue("light back after the tunnel (at ${brightAt.toInt()} m, exit at ${cum[11].toInt()} m)",
            brightAt in cum[11]..(cum[11] + 120))
    }

    @Test fun greyWeatherIsNotTunnel() {
        val t = TunnelLogic()
        // Lysene på, GPS i orden, ingen tunnel i nærheten: aldri tunnel
        for (i in 0 until 600) assertFalse(t.update(i * 1000L, true, null, null, 20.0, true, lights = true).inTunnel)
    }

    @Test fun gpsLossWithLightsIsTunnelFallback() {
        val t = TunnelLogic()
        t.update(0, true, null, null, 25.0, hasRoadData = false, lights = true)
        assertTrue(t.update(5000, false, null, null, null, hasRoadData = false, lights = true).inTunnel)
        // Uten lys: ikke tunnel (f.eks. dårlig GPS i byen)
        val u = TunnelLogic()
        u.update(0, true, null, null, 25.0, hasRoadData = false, lights = false)
        assertFalse(u.update(5000, false, null, null, null, hasRoadData = false, lights = false).inTunnel)
    }

    // ---------------------------------------------------------------- feil sett i bilen 9. desember

    @Test fun samePositionTwiceIsNotOutOfTunnel() {
        val t = TunnelLogic()
        val m = RoadGeo.match(listOf(tunnel), RoadGeo.Pt(60.005, 10.0), 0.0, 25.0, 45.0)
        assertTrue(t.update(0, true, m, m, 20.0, true, lights = true).inTunnel)
        // GPS-en driver 30 m til siden like innenfor munningen, og samme posisjon regnes flere ganger
        for (i in 1..5) assertTrue(t.update(i * 1000L, true, null, null, 20.0, true, lights = true, fresh = true, near = true).inTunnel)
        for (i in 6..9) assertTrue(t.update(i * 1000L, true, null, null, 20.0, true, lights = true, fresh = false).inTunnel)
        t.update(10_000, true, null, null, 20.0, true, lights = true)
        assertFalse(t.update(11_000, true, null, null, 20.0, true, lights = true).inTunnel)
    }

    @Test fun shortGpsGapWithRoadDataIsNotTunnel() {
        val t = TunnelLogic()
        t.update(0, true, null, null, 20.0, true, lights = true)
        assertFalse(t.update(6000, false, null, null, null, true, lights = true).inTunnel)
        assertTrue(t.update(12_000, false, null, null, null, true, lights = true).inTunnel)
    }

    @Test fun limitDoesNotFlipBetweenParallelRoads() {
        val s = SpeedLimitLogic()
        val side = RoadGeo.Line(RoadGeo.Kind.SPEED, 40, "", listOf(RoadGeo.Pt(60.0, 10.0001), RoadGeo.Pt(60.01, 10.0001)))
        val both = listOf(north, side)
        s.update(0, true, RoadGeo.candidates(both, RoadGeo.Pt(60.001, 10.0), 0.0), false)
        for (i in 1..3) assertEquals(80, s.update(i * 1000L, true, RoadGeo.candidates(both, RoadGeo.Pt(60.001 + i * 0.0002, 10.00006), 0.0), false).limit)
    }

    @Test fun limitKeptInTunnelWithoutRoadHit() {
        val s = SpeedLimitLogic()
        s.update(0, true, RoadGeo.candidates(listOf(north), RoadGeo.Pt(60.002, 10.0), 0.0), false)
        assertEquals(80, s.update(60_000, true, emptyList(), inTunnel = true).limit)
    }
}

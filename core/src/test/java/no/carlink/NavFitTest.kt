package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/** Pilboksen på hjemmeskjermen: ingenting skal kuttes, uansett skriftstørrelse og tekst. */
class NavFitTest {
    /** Omtrent som Roboto: brede og smale tegn, og linjehøyden Android gir (0,928 opp og 0,244 ned). */
    private object Font : NavFit.Ruler by Letters(false)
    /** Som Android 9: hvert tegn får en hel piksel i bredde, så mindre skrift gir ikke alltid like mye smalere tekst. */
    private object RoundedFont : NavFit.Ruler by Letters(true)
    private class Letters(private val round: Boolean) : NavFit.Ruler {
        private fun em(c: Char) = when (c) { ' ', '.', ',', ':', '·', 'i', 'l', 'j', 'I' -> 0.27f; 'm', 'w', 'M', 'W' -> 0.88f; else -> if (c.isUpperCase()) 0.65f else 0.56f }
        override fun width(text: String, px: Float, bold: Boolean) = text.sumOf { c -> (em(c) * px * (if (bold) 1.02f else 1f)).let { if (round) ceil(it) else it }.toDouble() }.toFloat()
        override fun line(px: Float, bold: Boolean) = (0.927734f * px).roundToInt() + (0.244141f * px).roundToInt()
    }

    /** Plassen på hjemmeskjermen (1920×720), regnet som HomeView og UiScale gjør det. */
    private class Screen(sys: Int, factor: Float) {
        val dpi = ((if (720 * 160 / sys > 600) 720 * 160 / 500 else sys) * factor).toInt()
        val k = dpi / 160f
        fun dp(v: Int) = (v * k + 0.5f).toInt()
        val room = 720 - dp(16) - dp(18) - dp(56) - (dp(120) - 2 * dp(16)) - dp(10) - dp(14)
        val column = ((1920 - 3 * dp(28)) * 0.375f).roundToInt()
    }
    private val factors = listOf(0.85f, 1f, 1.15f, 1.3f)
    private val screens = listOf(240, 160).flatMap { s -> factors.map { Screen(s, it) } }
    private val large = Screen(240, 1.15f)

    private val titles = listOf("", "0 m", "300 m", "1.2 km", "1,204 km", "Continue to the route", "Searching for GPS signal, please wait a moment", "Kristiansandsvegenytterstesideveg")
    private val roads = listOf("", "Head east", "Turn right onto Ringveien",
        "At the roundabout, take the 2nd exit onto Ring 3 toward E18/Drammen/Kristiansand and keep right at the fork",
        "Keep left at the fork to continue on E6 toward Trondheim/Hamar/Lillehammer, follow signs for Gardermoen and then keep right toward Oslo lufthavn and the long term parking area")
    private val trips = listOf("", "1 min · 40 m · 2:46 PM ETA", "5 hr 34 min · 354 km · 7:33 PM ETA", "12 hr 45 min · 1,204 km · 11:45 PM ETA", "no dots here but a very long sentence that does not end for a while")

    private fun plan(s: Screen, title: String, road: String, trip: String, arrow: Boolean = true, column: Int = s.column, room: Int = s.room, font: NavFit.Ruler = Font) =
        NavFit.plan(column, room, s.k, s.k, arrow, title, road.isNotBlank(), trip, font)

    /** Høyden veiteksten får: hele linjer, høyst så mange som planen gir (slik en TextView med maxLines gjør). */
    private fun roadHeight(p: NavFit.Plan, road: String): Int {
        if (road.isBlank() || p.roadLines == 0) return 0
        return min(p.roadLines, ceil(Font.width(road, p.roadPx, false) / p.inner * 1.15f).toInt().coerceAtLeast(1)) * p.roadLine
    }

    @Test fun theOldBoxWasTooHighOnTheOwnersScreen() {
        // Dagens feil, fra bilen 23. des. 13:58: ikon 84, avstand 30, veitekst 17, rest 14 under hverandre
        fun old(px: Float, lines: Int) = floor(1.05615f * px).toInt() + 1 + ceil(0.270996f * px).toInt() + (lines - 1) * (1.171875f * px).roundToInt()
        fun need(s: Screen, lines: Int) = 2 * s.dp(22) + s.dp(84) + s.dp(6) + old(30 * s.k, 1) + s.dp(4) + old(17 * s.k, lines) + s.dp(6) + old(14 * s.k, 1)
        assertEquals(276, large.dpi)
        assertEquals(372, large.room)
        assertEquals(390, need(large, 1))
        assertTrue(need(Screen(240, 1f), 3) <= Screen(240, 1f).room)       // derfor så ikke simuleringene (Normal) feilen
    }

    @Test fun theCaseFromTheCar() {
        val p = plan(large, "0 m", "Head east", "5 hr 34 min · 354 km · 7:33 PM ETA")
        assertEquals(listOf("5 hr 34 min · 354 km · 7:33 PM ETA"), p.trip)
        assertEquals(1, p.titleLines)
        assertTrue("arrow ${p.row}", p.row > 145)              // større enn før
        assertTrue("distance ${p.titlePx}", p.titlePx > 80f)   // 52 før
        assertTrue(p.roadLines >= 2)
        assertTrue(p.top + p.height(p.roadLine) <= large.room)
    }

    @Test fun aDistanceIsAlwaysOnOneLine() {
        // Funnet på Android 9: Extra large med det største fartsskiltet til høyre delte «1.2 km»
        for (font in listOf(Font, RoundedFont)) for (s in screens) for (sign in 0..142) for (t in listOf("0 m", "300 m", "1.2 km", "1,204 km")) for (trip in trips) {
            val p = plan(s, t, roads[3], trip, column = s.column - s.dp(sign), font = font); val name = "${s.dpi} dpi sign $sign «$t»"
            assertEquals(name, 1, p.titleLines)
            assertTrue("$name: ${font.width(t, p.titlePx, true)} of ${p.inner - p.titleX}", font.width(t, p.titlePx, true) <= p.inner - p.titleX)
            if ("·" in trip) assertTrue("$name: trip ${p.trip}", p.trip.all { font.width(it, p.tripPx, true) <= p.inner })
        }
    }

    @Test fun aTripThatIsAlmostTooWideGetsSmallerTextInsteadOfTwoLines() {
        val w = Font.width(trips[2], 16 * large.k, true)
        val p = plan(large, "0 m", "Head east", trips[2], column = (w * 0.95f).toInt() + 2 * large.dp(22))
        assertEquals(1, p.trip.size)
        assertTrue(Font.width(trips[2], p.tripPx, true) <= p.inner)
    }

    private fun check(p: NavFit.Plan, road: String, column: Int, room: Int, name: String) {
        val h = p.height(roadHeight(p, road))
        assertTrue("$name: $h of $room", p.top >= 0 && p.top + h <= room)
        assertTrue("$name: wide", p.width <= column && p.arrow <= p.row && (p.titleX == 0 || p.arrow < p.titleX) && p.titleX < p.inner)
        assertTrue("$name: distance ${p.titleLines} lines in ${p.row}", p.titleLines >= 1 && p.titleLines * Font.line(p.titlePx, true) <= p.row)
        assertEquals("$name: trip", p.tripHeight, if (p.trip.isEmpty()) 0 else p.tripGap + p.trip.size * Font.line(p.tripPx, true))
    }

    @Test fun nothingIsCutOnTheCarScreen() {
        for (s in screens) for (t in titles) for (road in roads) for (trip in trips) for (a in listOf(true, false)) {
            val name = "${s.dpi} dpi «$t» «${road.take(12)}» «${trip.take(12)}» arrow=$a"
            val p = plan(s, t, road, trip, a)
            check(p, road, s.column, s.room, name)
            // Extra large med resten av turen på to linjer: da er det plass til én linje veitekst, ellers alltid to
            if (road.isNotBlank()) assertTrue("$name: ${p.roadLines} road lines", p.roadLines >= if (s.dpi > 300 && p.trip.size > 1) 1 else 2)
            if ("·" in trip) {
                assertEquals("$name: all of the trip is shown", trip, p.trip.joinToString(" · "))
                assertTrue("$name: trip wide", p.trip.all { Font.width(it, p.tripPx, true) <= p.inner })
            }
        }
    }

    @Test fun nothingIsCutInAnyWidthOrHeight() {
        for (s in screens) for (column in 200..s.column step 23) for (room in 150..s.room step 11)
            for (t in titles) for (trip in trips) for (road in listOf(roads[0], roads[1], roads[4]))
                check(plan(s, t, road, trip, column = column, room = room), road, column, room, "${s.dpi} dpi $column×$room «$t» «${trip.take(12)}»")
    }

    @Test fun roomForTheSpeedSignOnTheRight() {
        // Skiltet i største og vanlig størrelse (SpeedSignView: 124 og 81 dp bredt)
        for (s in screens) for (sign in listOf(81, 136)) for (trip in trips.filter { "·" in it }) {
            val c = s.column - s.dp(sign); val p = plan(s, "1.2 km", roads[3], trip, column = c)
            check(p, roads[3], c, s.room, "${s.dpi} dpi sign $sign")
            assertEquals(trip, p.trip.joinToString(" · "))
        }
    }

    @Test fun theArrowStandsStillWhenTheRoadTextChanges() {
        for (s in screens) {
            val all = roads.map { plan(s, "300 m", it, trips[2]) }
            assertEquals(1, all.map { listOf(it.row, it.top, it.titleX, it.titlePx) }.toSet().size)
        }
    }

    /** Eier, 27. desember 2026: pila midt i ruta uten avstand, og til venstre når metrene kommer. Boksen står stille. */
    @Test fun withoutADistanceTheArrowIsInTheMiddle() {
        for (s in screens) for (sign in listOf(0, 81, 136)) for (road in roads) for (trip in trips) for (arrow in listOf(true, false)) {
            fun of(t: String) = plan(s, t, road, trip, arrow, column = s.column - s.dp(sign))
            fun box(p: NavFit.Plan) = listOf(p.width, p.padH, p.padV, p.row, p.arrow, p.titleX, p.roadGap, p.roadPx, p.roadLines, p.tripPx, p.trip, p.tripHeight, p.top)
            val name = "${s.dpi} dpi sign $sign «${road.take(12)}» «${trip.take(12)}» arrow=$arrow"
            val far = of("300 m")
            assertEquals(name, far.padH, far.arrowX)
            for (t in listOf("", " ")) {
                val p = of(t)
                assertEquals("$name: the box is the same", box(far), box(p))
                if (!arrow) { assertEquals(name, p.padH, p.arrowX); continue }
                val left = p.arrowX; val right = p.width - p.arrowX - p.arrow
                assertTrue("$name: $left left, $right right", right - left in 0..1 && left > p.padH)
            }
        }
    }

    @Test fun theTripIsOnlySplitAtTheDots() {
        val w = { s: String -> s.length.toFloat() }
        val t = "12 hr 45 min · 1,204 km · 11:45 PM ETA"
        assertEquals(listOf(t), NavFit.split(t, 60, w))
        assertEquals(listOf("12 hr 45 min · 1,204 km", "11:45 PM ETA"), NavFit.split(t, 24, w))
        assertEquals(listOf("12 hr 45 min", "1,204 km", "11:45 PM ETA"), NavFit.split(t, 13, w))
        assertEquals(listOf("no dots"), NavFit.split("no dots", 3, w))
    }

    @Test fun withoutArrowTheDistanceStartsAtTheEdge() {
        assertEquals(0, plan(large, "300 m", "", "", arrow = false).titleX)
        assertEquals(0, plan(large, "300 m", "", "").tripHeight)
        assertEquals(0, plan(large, "300 m", "", "").roadLines)
    }
}

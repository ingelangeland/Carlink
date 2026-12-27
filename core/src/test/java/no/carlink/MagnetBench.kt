package no.carlink

import no.carlink.SnapLogic.Box
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/** Prøvebenken for magneten: skjermbilder med knapper, musa slik den er i dag, og en sjåfør som bruker stikka. */
object MagnetBench {
    const val W = 1919f
    const val H = 719f

    class Layout(val name: String, val boxes: List<Box>)

    private fun c(x: Int, y: Int, w: Int, h: Int) = Box(x - w / 2f, y - h / 2f, x + w / 2f, y + h / 2f)
    private fun r(l: Int, t: Int, r: Int, b: Int) = Box(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat())

    /** Mål fra eierens skjerm: musopptaket 20. desember 2026 (feltene magneten holdt) og skjermbildene fra 22. desember. */
    val home = Layout("Home screen", (0..8).map { c(560 + it * 100, 76, 78, 78) } + listOf(
        r(439, 214, 800, 321), r(796, 214, 1158, 321), r(439, 328, 800, 435), r(796, 328, 1158, 435), r(48, 196, 433, 459),
        c(112, 613, 84, 84), c(216, 613, 106, 106), c(322, 613, 84, 84), r(384, 555, 490, 672), r(490, 555, 1054, 672), r(1054, 574, 1833, 653), c(1800, 76, 130, 84)))
    private val rail = listOf(166, 273, 380, 487).map { c(76, it, 130, 98) } + c(76, 620, 72, 66) + c(76, 692, 72, 54)
    private val tabs = listOf(c(227, 54, 90, 56), c(322, 54, 96, 48), c(421, 54, 90, 56))
    val allApps = Layout("All apps", rail + tabs + (0..38).map { c(224 + it % 13 * 133, 150 + it / 13 * 148, 124, 138) })
    val ytList = Layout("YouTube Music list", (0..4).flatMap { listOf(r(40, 150 + it * 96, 1880, 246 + it * 96), c(1835, 198 + it * 96, 72, 72)) }.filter { it.b <= 646f } +
        listOf(c(44, 38, 80, 72), c(1650, 38, 72, 72), c(1726, 38, 72, 72), c(1798, 38, 72, 72), r(336, 550, 1500, 646), c(1546, 598, 84, 84), r(0, 650, 640, 719), r(640, 650, 1280, 719), r(1280, 650, 1919, 719)))
    val keyboard = Layout("CarLink keyboard", (0..3).flatMap { y -> (0..2).map { x -> r(480 + x * 238, 437 + y * 68, 708 + x * 238, 495 + y * 68) } + r(1205, 437 + y * 68, 1440, 495 + y * 68) } +
        listOf(r(490, 361, 640, 427), r(654, 361, 840, 427), r(854, 361, 990, 427), r(380, 20, 1540, 96)))
    val smallKeys = Layout("Small keys (QWERTY)", (0..9).map { r(480 + it * 96, 432, 570 + it * 96, 494) } + (0..8).map { r(528 + it * 96, 504, 618 + it * 96, 566) } +
        (0..6).map { r(624 + it * 96, 576, 714 + it * 96, 638) } + r(672, 648, 1248, 710) + r(480, 576, 618, 638) + r(1296, 576, 1440, 638))
    val music = Layout("Large areas with small buttons", rail + tabs + listOf(c(1820, 54, 216, 90), c(1596, 54, 178, 90), r(204, 110, 754, 660), r(790, 440, 1860, 640),
        c(1196, 516, 88, 88), c(1330, 516, 116, 116), c(1466, 516, 88, 88), r(822, 340, 1840, 400)))
    val few = Layout("Few buttons (map)", listOf(c(1830, 200, 96, 96), c(1830, 330, 96, 96), c(1830, 460, 96, 96), c(110, 90, 100, 100), r(40, 590, 520, 690)))
    val none = Layout("No buttons known", emptyList())
    val all = listOf(home, allApps, ytList, keyboard, smallKeys, music, few)

    // ------------------------------------------------------------------ stikka → skjermen, som JoyLearn uten læring

    fun toX(v: Int) = ((SnapLogic.spread(v.toFloat()) - 10f) / 235f).coerceIn(0f, 1f) * W
    fun toY(v: Int) = (1f - ((v - 10) / 235f).coerceIn(0f, 1f)) * H
    val stops = FloatArray(SnapLogic.DETENTS.size) { ((SnapLogic.DETENTS[it] - 10f) / 235f).coerceIn(0f, 1f) * W }

    // ------------------------------------------------------------------ musene

    interface Mouse {
        val x: Float; val y: Float
        /** Knappen som lyser, eller -1. */
        val lit: Int
        fun sample(t: Long, x: Float, y: Float)
        fun frame(t: Long)
        /** Knappen trykket treffer (den minste flata under punktet), eller -1. */
        fun press(t: Long): Int
        fun released(t: Long, x: Float, y: Float)
    }

    fun hit(boxes: List<Box>, x: Float, y: Float): Int {
        var b = -1
        for (i in boxes.indices) boxes[i].let { if (x >= it.l && x <= it.r && y >= it.t && y <= it.b && (b < 0 || it.area < boxes[b].area)) b = i }
        return b
    }

    /** Musa slik den er i dag (JoyMouseService på bil-mus2: frame, snap, choose, onPress), med lett magnet. [fast] = Fast response. */
    class Today(private val boxes: List<Box>, private val fast: Boolean, private val base: Float = 0.5f) : Mouse {
        override var x = -1f; override var y = -1f; override var lit = -1
        private var tx = -1f; private var ty = -1f; private var speed = 0f; private var posAt = 0L; private var lpx = 0f; private var lpy = 0f
        private val motion = PointerMotion(); private val trail = PointerTrail<Box>(); private var holdUntil = 0L; private var hx = 0f; private var hy = 0f
        private var pressed = false
        override fun sample(t: Long, x: Float, y: Float) {
            tx = x; ty = y; motion.sample(t, x, y)
            speed = speed * 0.4f + hypot(x - lpx, y - lpy) / (t - posAt).coerceIn(20, 200) * 0.6f
            lpx = x; lpy = y; posAt = t
        }
        override fun frame(t: Long) {
            if (tx < 0) return
            val (px, py) = if (fast) motion.predict(t) else tx to ty
            var gx = px; var gy = py
            if (pressed || t < holdUntil) { gx = hx; gy = hy }
            else if (speed > 1.2f && t - posAt < 120) lit = -1
            else {
                lit = SnapLogic.pick(boxes, px, py, 36f, 36f / 95f, lit)
                if (lit >= 0) { val b = boxes[lit]; if (!(px >= b.l && px < b.r && py >= b.t && py < b.b)) { val (lx, ly) = SnapLogic.land(b, px, py); gx = px + (lx - px) * 0.7f; gy = py + (ly - py) * 0.7f } }
            }
            if (x < 0) { x = gx; y = gy }
            x += (gx - x) * base; y += (gy - y) * base
            trail.record(t, tx, ty, x, y, boxes.getOrNull(lit))
        }
        override fun press(t: Long): Int {
            val (ax, ay, _) = trail.aimBefore(t, tx, ty, x, y)
            var p = ax to ay
            if (trail.aim >= 0) (trail.aimTarget() ?: boxes.getOrNull(SnapLogic.pick(boxes, trail.aimRawX(), trail.aimRawY(), 36f, 36f / 95f)))?.let { p = SnapLogic.land(it, ax, ay) }
            pressed = true; hx = p.first; hy = p.second; x = hx; y = hy
            return hit(boxes, hx, hy)
        }
        override fun released(t: Long, x: Float, y: Float) { pressed = false; holdUntil = t + 250 }
    }

    /**
     * Magneten «lys, ikke dra» slik musa bruker den (JoyMouseService.snap og onPress): prikken går som med «Snap to buttons» på Off, og LightMagnet
     * sier hva som lyser. [on] = false: musa helt uten magnet – det alle ubedte flytt måles mot.
     */
    class Light(private val boxes: List<Box>, private val on: Boolean = true, private val base: Float = 0.5f) : Mouse {
        override var x = -1f; override var y = -1f; override val lit get() = m.lit
        private val m = LightMagnet()
        private var tx = -1f; private var ty = -1f; private var speed = 0f; private var posAt = 0L; private var lpx = 0f; private var lpy = 0f
        private val trail = PointerTrail<Box>(); private var holdUntil = 0L; private var hx = 0f; private var hy = 0f; private var pressed = false
        /** Det siste trykket, og hva som lyste da det kom. */
        lateinit var last: LightMagnet.Press
        var litThen = -1; private set
        override fun sample(t: Long, x: Float, y: Float) {
            tx = x; ty = y
            speed = speed * 0.4f + hypot(x - lpx, y - lpy) / (t - posAt).coerceIn(20, 200) * 0.6f
            lpx = x; lpy = y; posAt = t
        }
        override fun frame(t: Long) {
            if (tx < 0) return
            var gx = tx; var gy = ty
            if (pressed || t < holdUntil) { gx = hx; gy = hy }
            else if (on) m.frame(t, boxes, if (x < 0) tx else x, if (y < 0) ty else y, speed > 1.2f && t - posAt < 120)
            if (x < 0) { x = gx; y = gy }
            x += (gx - x) * base; y += (gy - y) * base
            trail.record(t, tx, ty, x, y, null)
        }
        override fun press(t: Long): Int {
            val (ax, ay, _) = trail.aimBefore(t, tx, ty, x, y)
            litThen = lit; last = if (on) m.press(t, ax, ay, x, y) else LightMagnet.Press(-1, ax, ay, ax, ay)
            pressed = true; hx = last.dotX; hy = last.dotY; x = hx; y = hy       // prikken går dit du siktet, som i dag – ikke til knappen
            return hit(boxes, last.x, last.y)
        }
        override fun released(t: Long, x: Float, y: Float) { pressed = false; holdUntil = t + 250 }
    }

    // ------------------------------------------------------------------ sjåføren

    /** FULL = hele veien, slik man gjør i dag. STOP = det samme, men stopper når riktig knapp lyser. NUDGE = ett hakk sidelengs eller 90 punkter opp/ned om gangen. */
    enum class How { FULL, STOP, NUDGE }

    /**
     * En sjåfør som skal treffe en bestemt knapp: ser prikken og knappen som lyser med 0,2 s forsinkelse, beveger stikka i ett eller flere
     * strekk (myk start og stopp, unøyaktig lengde og retning, skjelving fra vei og hånd), og trykker når riktig knapp lyser og alt er i ro.
     * Stikka har de faste hakkene fra bilen, sender hele tall hvert 42./62. ms, og bare når noe er endret.
     * [how] = hvordan stikka brukes, se [How]. [amp] = han har vent seg til at prikken går så mange ganger lenger enn hånden.
     */
    class Driver(seed: Long, private val how: How, private val shake: Float, private val amp: Float = 1f) {
        private val rnd = java.util.Random(seed)
        var sx = 117.0; var sy = 120.0        // stikka, bilens enheter
        var t = 1000L
        var trace: ArrayList<String>? = null
        private var nextMsg = 0L; private var lastX = -1; private var lastY = -1; private var odd = false

        class Trip(val ms: Long, val hand: Double, val firstRight: Boolean, val wrongTap: Boolean, val changes: Int, val step: Float, val against: Int, val frames: Int, val moves: Int, val gaveUp: Boolean)

        private var step = 0f; private var changes = 0; private var against = 0; private var frames = 0; private var lit = -2
        private val seen = IntArray(64); private val seenX = FloatArray(64); private val seenY = FloatArray(64); private var si = 0
        private fun litSeen() = seen[(si - 13 + 64) % 64]        // 13 bilder ≈ 0,2 s siden
        private fun xSeen() = seenX[(si - 13 + 64) % 64]; private fun ySeen() = seenY[(si - 13 + 64) % 64]

        /** Ett bilde (16 ms) med stikka på ([nx],[ny]). */
        private fun tick(m: Mouse, nx: Double, ny: Double) {
            val dhx = (nx - sx) * 8.17; val dhy = -(ny - sy) * 3.06
            sx = nx.coerceIn(8.0, 248.0); sy = ny.coerceIn(8.0, 248.0)
            t += 16
            val qx = (sx + rnd.nextGaussian() * shake * 0.35).let { Math.round(it).toInt() }; val qy = (sy + rnd.nextGaussian() * shake).let { Math.round(it).toInt() }
            if (t >= nextMsg && (qx != lastX || qy != lastY)) { m.sample(t, toX(qx), toY(qy)); trace?.add("  $t raw %.0f,%.0f dot %.0f,%.0f lit ${m.lit}".format(toX(qx), toY(qy), m.x, m.y)); lastX = qx; lastY = qy; odd = !odd; nextMsg = t + if (odd) 42 else 62 }
            val ox = m.x; val oy = m.y
            m.frame(t)
            if (ox >= 0) {
                val d = hypot(m.x - ox, m.y - oy); step = max(step, d); frames++
                // Mot hånden: hånden beveger seg tydelig, og prikken går motsatt vei
                if (hypot(dhx, dhy) > 3 && (m.x - ox) * dhx + (m.y - oy) * dhy < -0.3 * hypot(dhx, dhy) * d && d > 1.5f) against++
            }
            if (m.lit != lit) { if (lit != -2) changes++; lit = m.lit }
            seen[si] = m.lit; seenX[si] = m.x; seenY[si] = m.y; si = (si + 1) % 64
        }

        private fun hold(m: Mouse, ms: Int) { repeat(ms / 16) { tick(m, sx, sy) } }

        /** Stedet på knappen han sikter på når prikken er sett på [x], [y]. */
        private fun aim(goal: Int, boxes: List<Box>, x: Float, y: Float): Pair<Float, Float> {
            val b = boxes[goal]
            var cx = if (b.r - b.l > 420) x.coerceIn(b.l + 40, b.r - 40) else (b.l + b.r) / 2; val cy = if (b.b - b.t > 420) y.coerceIn(b.t + 40, b.b - 40) else (b.t + b.b) / 2
            // Ligger en mindre knapp der (tre prikker ytterst på en rad), sikter han rett ved siden av den
            if (b.r - b.l > 420 && hit(boxes, cx, cy) != goal) cx = (1..40).firstNotNullOfOrNull { n -> listOf(cx - n * 20, cx + n * 20).firstOrNull { it > b.l + 20 && it < b.r - 20 && hit(boxes, it, cy) == goal } } ?: cx
            return cx to cy
        }

        /**
         * Som [go], men han kjører bil: han ser på skjermen i korte blikk ([LOOK] ms), og beveger stikka mens blikket er på veien ([ROAD] ms).
         * Det første han oppfatter, er bildet 0,2 s etter at blikket kom, og han bruker 0,2 s på å svare på det. Lyser riktig knapp i ro
         * (128 ms), trykker han. Ellers gjør han ett strekk mot knappen uten å se – like unøyaktig som i [go]. Han vet ikke hvilken mus han
         * bruker, og regner alltid med at prikken går like langt som hånden. Svært store flater lyser ikke: der ser han
         * bare at prikken er på flaten og at ingenting annet lyser. Et feil trykk fører ikke noe annet med seg enn at han må prøve igjen.
         * Han lærer ikke underveis: faller stikka i hakket rett ved siden av knappen, prøver han det samme om igjen, og gir opp etter 40 s.
         */
        fun drive(m: Mouse, goal: Int, boxes: List<Box>): Look {
            hold(m, 480)
            val t0 = t; var looks = 0; var eyes = 0L; var wrong = 0; var presses = 0; var afterFirst = false
            fun right(back: Int): Boolean {
                val k = (si - 1 - back + 128) % 64; val l = seen[k].let { if (it >= 0 && boxes[it].area >= DARK) -1 else it }
                return if (boxes[goal].area >= DARK) l < 0 && hit(boxes, seenX[k], seenY[k]) == goal else l == goal
            }
            while (t - t0 < 40_000) {
                // Blikket på skjermen
                val a = t; val n = (LOOK.first + rnd.nextInt(LOOK.last - LOOK.first)) / 16; var press = false; looks++
                for (i in 1..n) { tick(m, sx, sy); if (i >= 33 && (12..20).all { right(it) }) { press = true; break } }
                if (looks == 2) afterFirst = m.lit == goal
                if (press) {
                    val x0 = sx; val y0 = sy; val px = x0 + rnd.nextInt(5) - 2; val py = y0 + rnd.nextInt(7) - 3
                    for (k in 1..4) tick(m, x0 + (px - x0) * k / 4, y0 + (py - y0) * k / 4)
                    val got = m.press(t); presses++
                    if (got == goal) {
                        eyes += t - a; val ms = t - t0
                        hold(m, 112); m.released(t, toX(lastX), toY(lastY)); hold(m, 280)
                        return Look(ms, looks, eyes, presses == 1, wrong, afterFirst || looks == 1, false)
                    }
                    wrong++; hold(m, 112); m.released(t, toX(lastX), toY(lastY)); hold(m, 280)
                }
                val sawX = xSeen(); val sawY = ySeen()
                eyes += t - a
                // Blikket på veien: ett strekk etter det han sist så
                val r = t; val road = ROAD.first + rnd.nextInt(ROAD.last - ROAD.first)
                val (cx, cy) = aim(goal, boxes, sawX, sawY)
                var dx = (cx - sawX).toDouble(); var dy = (cy - sawY).toDouble()
                val full = hypot(dx, dy)
                if (full < 4) { dx = rnd.nextGaussian() * 20; dy = rnd.nextGaussian() * 20 }
                val k = if (full < 4) 1.0 else 1 + rnd.nextGaussian() * 0.09
                val turn = rnd.nextGaussian() * 0.07; val ax = (dx * cos(turn) - dy * kotlin.math.sin(turn)) * k; val ay = (dx * kotlin.math.sin(turn) + dy * cos(turn)) * k
                val x0 = sx; val y0 = sy; val steps = ((200 + 90 * ln(1 + full / 40) / ln(2.0)) / 16).toInt()
                for (i in 1..steps) { val u = i.toDouble() / steps; val s = u * u * u * (10 - 15 * u + 6 * u * u); tick(m, x0 + ax / 8.17 * s, y0 - ay / 3.06 * s) }
                if (rnd.nextFloat() < 0.89f) { hold(m, rnd.nextInt(120)); val d = SnapLogic.DETENTS.minByOrNull { abs(it - sx) }!!.toDouble(); val f = sx; if (abs(d - f) < 13) for (i in 1..6) tick(m, f + (d - f) * i / 6, sy) }
                hold(m, (road - (t - r)).toInt().coerceAtLeast(0))
            }
            return Look(t - t0, looks, eyes, false, wrong, afterFirst, true)
        }

        fun go(m: Mouse, goal: Int, boxes: List<Box>): Trip {
            hold(m, 480)
            step = 0f; changes = 0; against = 0; frames = 0; lit = m.lit
            val t0 = t; var hand = 0.0; var moves = 0; var firstRight = false; var first = true
            while (t - t0 < 12_000) {
                if (litSeen() == goal && m.lit == goal) {
                    hold(m, 128)
                    if (m.lit != goal) continue
                    // Trykket: stikka glir 0–3 enheter idet den trykkes ned
                    val px = sx + rnd.nextInt(5) - 2; val py = sy + rnd.nextInt(7) - 3
                    val ax = sx; val ay = sy
                    for (k in 1..4) tick(m, ax + (px - ax) * k / 4, ay + (py - ay) * k / 4)
                    val ms = t - t0
                    val got = m.press(t)
                    hold(m, 112); m.released(t, toX(lastX), toY(lastY)); hold(m, 280)
                    return Trip(ms, hand, firstRight, got != goal, changes, step, against, frames, moves, false)
                }
                // Hvor langt er det igjen, slik det så ut for 0,2 s siden
                val (cx, cy) = aim(goal, boxes, xSeen(), ySeen())
                var dx = (cx - xSeen()).toDouble() / amp; var dy = (cy - ySeen()).toDouble() / amp
                val full = hypot(dx, dy)
                if (full < 4) { dx = rnd.nextGaussian() * 20; dy = rnd.nextGaussian() * 20 }
                val want = if (how == How.NUDGE) min(full, if (abs(dx) > abs(dy)) 190.0 else 90.0) else full
                val k = if (full < 4) 1.0 else want / full * (1 + rnd.nextGaussian() * 0.09)
                val turn = rnd.nextGaussian() * 0.07; val ax = (dx * cos(turn) - dy * kotlin.math.sin(turn)) * k; val ay = (dx * kotlin.math.sin(turn) + dy * cos(turn)) * k
                // Bevegelsestid etter Fitts' lov, omtrent som i opptakene (0,25 s for korte, 0,7 s for lange)
                val ms = 200 + 90 * ln(1 + want / 40) / ln(2.0)
                val x0 = sx; val y0 = sy; val n = (ms / 16).toInt(); var stop = false
                for (i in 1..n) {
                    val u = i.toDouble() / n; val s = u * u * u * (10 - 15 * u + 6 * u * u)
                    val nx = x0 + ax / 8.17 * s; val ny = y0 - ay / 3.06 * s
                    hand += hypot((nx - sx) * 8.17, (ny - sy) * 3.06)
                    tick(m, nx, ny)
                    if (how != How.FULL && litSeen() == goal && m.lit == goal) { stop = true; break }
                }
                moves++; trace?.add("  -- moved %.0f,%.0f toward $goal".format(ax, ay))
                // Slapt grep: stikka faller i nærmeste hakk (i opptakene sto den i et hakk etter 132 av 149 stopp)
                if (rnd.nextFloat() < 0.89f) { hold(m, rnd.nextInt(120)); val d = SnapLogic.DETENTS.minByOrNull { abs(it - sx) }!!.toDouble(); val f = sx; if (abs(d - f) < 13) for (i in 1..6) tick(m, f + (d - f) * i / 6, sy) }
                hold(m, 208)
                if (first) { firstRight = m.lit == goal; first = false }
            }
            return Trip(t - t0, hand, firstRight, false, changes, step, against, frames, moves, true)
        }
    }

    /** Hvor lenge han ser på skjermen om gangen, og hvor lenge blikket er på veien imellom (ms). */
    val LOOK = 600..1000
    val ROAD = 1000..2000
    /** Fra denne størrelsen lyser ikke flaten (en åttedel av skjermen). */
    const val DARK = 1920f * 720f / 8

    /** Én tur med korte blikk: [first] = første trykk traff, [wrong] = feil trykk, [afterFirst] = riktig knapp var valgt etter bare ett strekk. */
    class Look(val ms: Long, val looks: Int, val eyes: Long, val first: Boolean, val wrong: Int, val afterFirst: Boolean, val gaveUp: Boolean)

    class Looks(val name: String, val trips: List<Look>) {
        private fun pct(f: (Look) -> Boolean) = trips.count(f) * 100.0 / trips.size
        val first = pct { it.first }; val afterFirst = pct { it.afterFirst }; val gaveUp = pct { it.gaveUp }
        val wrong = trips.sumOf { it.wrong } * 100.0 / trips.size
        val looks = trips.map { it.looks }.average(); val eyes = trips.map { it.eyes }.average() / 1000
        private fun p90(f: (Look) -> Double) = trips.map(f).sorted().let { it[it.size * 9 / 10] }
        override fun toString() = "%-11s first press %5.1f | wrong %5.1f | looks %5.2f p90 %3.0f | eyes %5.2f s p90 %5.2f | total %5.2f s | after 1 stroke %4.0f | gave up %4.1f"
            .format(java.util.Locale.US, name, first, wrong, looks, p90 { it.looks.toDouble() }, eyes, p90 { it.eyes / 1000.0 }, trips.map { it.ms }.average() / 1000, afterFirst, gaveUp)
        /** Forskjellen i blikktid mot [o] på de samme knappene, med ett standardavvik på snittet; også uten turene der en av dem ga opp. */
        fun against(o: Looks): String {
            fun diff(pick: (Int) -> Boolean): String { val d = trips.indices.filter(pick).map { (trips[it].eyes - o.trips[it].eyes) / 1000.0 }; val a = d.average()
                return "%+.2f s, sd of mean %.2f".format(java.util.Locale.US, a, kotlin.math.sqrt(d.sumOf { (it - a) * (it - a) } / d.size / d.size)) }
            return "$name - ${o.name}: eyes ${diff { true }} | without trips given up ${diff { !trips[it].gaveUp && !o.trips[it].gaveUp }}"
        }
    }

    fun looks(name: String, l: Layout, shake: Float, trips: Int, make: () -> Mouse): Looks {
        val d = Driver(42, How.FULL, shake); val m = make(); val out = ArrayList<Look>()
        goals(l, trips) { out.add(d.drive(m, it, l.boxes)) }
        return Looks(name, out)
    }

    class Sum(val name: String, val trips: List<Driver.Trip>) {
        private fun med(f: (Driver.Trip) -> Double) = trips.map(f).sorted().let { it[it.size / 2] }
        private fun p90(f: (Driver.Trip) -> Double) = trips.map(f).sorted().let { it[it.size * 9 / 10] }
        val ms = med { it.ms.toDouble() }; val ms90 = p90 { it.ms.toDouble() }; val hand = med { it.hand }
        val first = trips.count { it.firstRight } * 100.0 / trips.size; val wrong = trips.count { it.wrongTap } * 100.0 / trips.size
        val changes = trips.sumOf { it.changes }.toDouble() / trips.size; val step = trips.maxOf { it.step }; val step90 = p90 { it.step.toDouble() }
        val against = trips.sumOf { it.against } * 100.0 / trips.sumOf { it.frames }; val gaveUp = trips.count { it.gaveUp } * 100.0 / trips.size
        val moves = trips.sumOf { it.moves }.toDouble() / trips.size
        override fun toString() = "%-14s %5.0f %5.0f |%5.0f |%4.0f %5.2f |%5.1f |%5.1f |%4.0f %4.0f |%5.2f |%5.1f"
            .format(java.util.Locale.US, name, ms, ms90, hand, first, moves, wrong, changes, step, step90, against, gaveUp)
    }

    private fun goals(l: Layout, trips: Int, go: (Int) -> Unit) {
        val pick = java.util.Random(7); var last = -1
        // Knapper som er helt dekket av andre, kan ikke være mål
        val ok = l.boxes.indices.filter { i -> l.boxes[i].let { b -> hit(l.boxes, (b.l + b.r) / 2, (b.t + b.b) / 2) == i || (1..9).any { k -> hit(l.boxes, b.l + (b.r - b.l) * k / 10, (b.t + b.b) / 2) == i } } }
        repeat(trips) { var g: Int; do g = ok[pick.nextInt(ok.size)] while (g == last); last = g; go(g) }
    }

    /** [trips] turer til tilfeldige knapper på [l], samme knapper for alle musene. */
    fun run(name: String, l: Layout, how: How, shake: Float, trips: Int, amp: Float = 1f, make: () -> Mouse): Sum {
        val d = Driver(42, how, shake, amp); val m = make(); val out = ArrayList<Driver.Trip>()
        goals(l, trips) { out.add(d.go(m, it, l.boxes)) }
        return Sum(name, out)
    }

    // ------------------------------------------------------------------ ekte bevegelser fra bilen

    class S(val t: Long, val x: Float, val y: Float)
    /** Én ekte bevegelse som endte i et trykk: fra hånden sist var i ro til trykket. */
    class Real(s: List<S>, val press: Long) { val s = s.toMutableList().also { it[0] = S(it[1].t - 60, it[0].x, it[0].y) } }

    class Recording(val moves: List<S>, val presses: List<Long>)
    val recording: Recording by lazy {
        val m = ArrayList<S>(); val p = ArrayList<Long>()
        javaClass.classLoader!!.getResource("joystick-trykk-202612.txt")!!.readText().lines().filter { it.isNotBlank() }.forEach { l ->
            val a = l.trim().split(' '); if (a.size == 3) m.add(S(a[0].toLong(), toX(a[1].toInt()), toY(a[2].toInt()))) else if (a[1] == "D") p.add(a[0].toLong())
        }
        Recording(m, p)
    }

    /** Strøkene i opptakene: fra hånden har vært i ro (0,25 s) til den stopper igjen (0,15 s), minst 60 punkter. */
    val real: List<Real> by lazy {
        val m = recording.moves; val out = ArrayList<Real>(); var a = 0
        while (a < m.size - 1) {
            if (m[a + 1].t - m[a].t < 250) { a++; continue }
            var b = a + 1; while (b < m.size - 1 && m[b + 1].t - m[b].t < 150) b++
            if (hypot(m[b].x - m[a].x, m[b].y - m[a].y) >= 60 && b < m.size - 1 && m[b].t - m[a].t < 6000) out.add(Real(m.subList(a, b + 1), m[b].t + 150))
            a = b
        }
        out
    }

    /** Rutenett av knapper ([w]×[h], 10 punkter mellom), forskjøvet [ox],[oy]. */
    fun grid(w: Float, h: Float, ox: Float, oy: Float): List<Box> {
        val out = ArrayList<Box>(); var y = -oy
        while (y < H) { var x = -ox; while (x < W) { if (x + w > 20 && y + h > 20 && x < W - 20 && y < H - 20) out.add(Box(max(0f, x), max(0f, y), min(W, x + w), min(H, y + h))); x += w + 10 }; y += h + 10 }
        return out
    }

    /**
     * De ekte bevegelsene over [n] tilfeldige plasseringer av et rutenett. Riktig knapp = der hånden førte prikken om den fulgte hånden helt.
     * Gir: andel riktig ved trykket, hvor mye av bevegelsen som gjensto da riktig knapp lyste for godt (%), hvor lenge før trykket (ms), og bytter.
     */
    fun realTrips(w: Float, h: Float, n: Int, relative: Boolean, min: Float, make: (List<Box>) -> Mouse): DoubleArray {
        val r = java.util.Random(3); var right = 0; var all = 0; val saved = ArrayList<Double>(); val early = ArrayList<Double>(); var changes = 0
        for (tr in real) if (hypot(tr.s.last().x - tr.s[0].x, tr.s.last().y - tr.s[0].y) >= min) repeat(n) {
            val boxes = grid(w, h, r.nextFloat() * w, r.nextFloat() * h); val m = make(boxes); val s = tr.s; val t0 = s[0].t - 600
            m.sample(t0, s[0].x, s[0].y); var t = t0
            while (t < s[0].t) { m.frame(t); t += 16 }
            val ex = if (relative) m.x + s.last().x - s[0].x else s.last().x; val ey = if (relative) m.y + s.last().y - s[0].y else s.last().y
            val goal = boxes.indices.minByOrNull { boxes[it].distance(ex, ey) }!!
            val total = hypot(s.last().x - s[0].x, s.last().y - s[0].y).toDouble()
            var i = 1; var since = -1L; var left = 0.0; var lit = m.lit; var cur = s[0]
            while (t < tr.press) {
                while (i < s.size && s[i].t <= t) { cur = s[i]; m.sample(cur.t, cur.x, cur.y); i++ }
                m.frame(t)
                if (m.lit != lit) { changes++; lit = m.lit }
                if (lit != goal) since = -1 else if (since < 0) { since = t; left = hypot(s.last().x - cur.x, s.last().y - cur.y) / total }
                t += 16
            }
            all++; if (m.press(tr.press) == goal) { right++; if (since >= 0) { saved.add(left * 100); early.add((tr.press - since).toDouble()) } }
        }
        return doubleArrayOf(right * 100.0 / all, saved.average(), early.average(), changes.toDouble() / all)
    }

}

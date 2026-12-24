package no.carlink

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Den smarte magneten: bestemmer hele tiden hvilken knapp hånden er på vei mot, og lar prikken gli dit av seg selv. Uten Android –
 * prøvd i SmartMagnetTest på ekte joystickbevegelser fra bilen. (Eier, 23. desember 2026: «den må bestemme seg for hvilken knapp jeg vil
 * treffe til enhver tid og suge seg til den uten at jeg må bevege hele veien».)
 *
 * To måter:
 *  - [Way.NEAREST]: prikken hører til stikkas stilling som i dag, men nærmeste knapp fanger den på langt hold (bubble cursor).
 *  - [Way.NEXT]: hver bevegelse regnes fra knappen prikken ligger på. Et lett dytt går til neste knapp den veien, et langt dytt går så langt
 *    som hånden sier. Forskjellen mot stikkas egen stilling gis tilbake i kanten av skjermen (som når en vanlig mus når kanten).
 *
 * Prikken = det den følger (dagens utglatting, og en gang til for store rykk, så de fordeles på flere bilder) + et forsprang som glir mykt til null. Et nytt valg flytter aldri prikken med ett rykk,
 * og mens hånden beveger seg, går prikken aldri motsatt vei. Alt skjer på én tråd, og ingenting lages nytt per bilde.
 */
class SmartMagnet(private val w: Float, private val h: Float, private val way: Way, private val k: Tune = Tune()) {
    enum class Way { NEAREST, NEXT }

    /**
     * [strength] 0–1 er det eneste eieren stiller på: hvor lite hånden trenger å bevege seg ([amp], [reach]), og hvor langt unna en knapp
     * fanger prikken ([range]). De andre er målt i prøvebenken; små endringer i dem gjør nesten ingen forskjell.
     */
    class Tune(strength: Float = 0.5f,
        /** Så mye lenger enn hånden prikken går når du flytter deg. Når du sikter rolig, går den like langt som hånden. */
        val amp: Float = 1f + 0.6f * strength,
        /** Hvor langt unna en knapp fanger prikken. */
        val range: Float = 60f + 240f * strength,
        /** Et dytt på 1 rekker en knapp så mange ganger lenger fram. */
        val reach: Float = 3f + 5f * strength)

    private var boxes: List<SnapLogic.Box> = emptyList()
    /** Stikkas faste hakk sidelengs i skjermpunkter (SnapLogic.DETENTS gjennom læringen). Tom = ukjent. */
    var stops: FloatArray = FloatArray(0)

    /** Knappen som er valgt (lyser, og som et trykk treffer), eller -1. Nummer i lista fra [setTargets]. */
    var target = -1; private set
    var x = -1f; private set
    var y = -1f; private set

    // Stikka
    private var rawX = 0f; private var rawY = 0f
    private var sampleAt = -1L; private var frameAt = -1L
    private var vx = 0f; private var vy = 0f; private var speed = 0f
    // Siktet, og hvor langt prikken ligger fra det når ingen knapp holder den
    private var ax = 0f; private var ay = 0f
    private var gx = 0f; private var gy = 0f
    // Hånden (samlet bevegelse). o = punktet dyttet regnes fra, slepes etter hånden. far = lengst ute, for å se at du snur
    private var hx = 0f; private var hy = 0f
    private var ox = 0f; private var oy = 0f
    private var restX = 0f; private var restY = 0f
    private var farX = 0f; private var farY = 0f
    private var ux = 0f; private var uy = 0f
    private var side = 0f
    private var stepped = 0f
    private var lastX = 0f; private var lastY = 0f       // hvor hånden gikk i den siste meldingen
    private var slowed = false                  // strøket er bremset helt ned: nå kan stikka falle i hakket, begge veier
    private var stillX = 0f; private var stillY = 0f; private var stillAt = 0L
    private var settled = true
    private var from = -1                       // knappen du dyttet deg vekk fra
    private var left = -1                       // knappen som ikke kan velges igjen før du snur
    private var refused = -1; private var refusedAt = 0L
    private var pulled = false                  // valgt fra åpen flate, ikke fra en annen knapp
    private var shown = -1                      // knappen som lyste på det siste bildet
    private var previous = -1; private var changedAt = 0L     // knappen som lyste før valget sist skiftet, og når det skiftet
    // Prikken: p følger målet med dagens utglatting, off er forspranget som glir til null
    private var held = false
    private var goalX = 0f; private var goalY = 0f
    private var px = 0f; private var py = 0f
    private var softX = 0f; private var softY = 0f     // den samme utglattingen én gang til: følger p
    private var offX = 0f; private var offY = 0f; private var offVx = 0f; private var offVy = 0f

    private fun toX() = if (held) goalX else ax + gx
    private fun toY() = if (held) goalY else ay + gy

    /** Er det noe igjen å tegne? (Ellers kan bildene stoppe, som i dag.) */
    fun moving(now: Long): Boolean = !settled || now - sampleAt <= STILL_MS || hypot(toX() - x, toY() - y) > 0.5f

    fun reset() { sampleAt = -1L; frameAt = -1L; target = -1; left = -1; from = -1; refused = -1; shown = -1; previous = -1; held = false; x = -1f; y = -1f }

    /** Begynn med prikken på [atX], [atY] mens stikka står på [nx], [ny]. */
    fun startAt(t: Long, nx: Float, ny: Float, atX: Float, atY: Float) { reset(); sample(t, nx, ny); x = atX; y = atY; drag() }

    // ------------------------------------------------------------------ knappene

    /** Ny knappeliste (ca. tre ganger i sekundet). En liste kan være tom, gammel eller ha flyttet på seg: prikken blir stående. */
    fun setTargets(list: List<SnapLogic.Box>, now: Long) {
        val old = boxes
        if (list === old) return
        val t = same(old, target, list)
        from = same(old, from, list); left = same(old, left, list); refused = same(old, refused, list); previous = same(old, previous, list); shown = same(old, shown, list)
        boxes = list
        if (sampleAt < 0) return
        if (target >= 0 && t < 0) { letGo(); previous = -1 }
        target = t; landed = t
        if (!settled) { if (target >= 0) land(false); return }
        // I ro: knappen under prikken, uten at prikken flytter seg (en liste som ruller, drar den ikke med seg)
        val under = SnapLogic.pick(boxes, x, y, 0f, 1f)
        if (under >= 0 && inside(under, x, y)) { if (under != target) { target = under; previous = shown; changedAt = now; goalHere() } }
        else if (target >= 0) { target = -1; letGo() }
        from = target; left = -1
        if (way == Way.NEXT) rebase(toX(), toY())
    }

    private fun goalHere() { val qx = toX(); val qy = toY(); goalX = qx; goalY = qy; held = true }

    /** Den samme knappen i den nye lista: helt likt sted, eller nesten (en liten forskyvning). */
    private fun same(old: List<SnapLogic.Box>, i: Int, list: List<SnapLogic.Box>): Int {
        if (i !in old.indices) return -1
        val o = old[i]; var best = -1; var most = 0.6f
        for (n in list.indices) {
            val b = list[n]
            if (b.l == o.l && b.t == o.t && b.r == o.r && b.b == o.b) return n
            val iw = min(b.r, o.r) - max(b.l, o.l); val ih = min(b.b, o.b) - max(b.t, o.t)
            if (iw <= 0 || ih <= 0) continue
            val share = iw * ih / (b.area + o.area - iw * ih)
            if (share > most) { most = share; best = n }
        }
        return best
    }

    private fun inside(i: Int, qx: Float, qy: Float) = boxes[i].let { qx >= it.l && qx <= it.r && qy >= it.t && qy <= it.b }
    private fun contains(o: SnapLogic.Box, i: SnapLogic.Box) = o.l <= i.l && o.t <= i.t && o.r >= i.r && o.b >= i.b && o.area > i.area

    // ------------------------------------------------------------------ hånden

    /** En ny stilling fra bilen (skjermpunkter), [t] i ms. */
    fun sample(t: Long, nx: Float, ny: Float) {
        if (sampleAt < 0) {
            rawX = nx; rawY = ny; ax = nx; ay = ny; gx = 0f; gy = 0f; x = nx; y = ny; px = nx; py = ny; softX = nx; softY = ny
            offX = 0f; offY = 0f; offVx = 0f; offVy = 0f; vx = 0f; vy = 0f; speed = 0f; held = false; target = -1
            rest(); settled = false; sampleAt = t; stillX = hx; stillY = hy; stillAt = t
            return
        }
        val dt = (t - sampleAt).coerceIn(20L, 200L).toFloat()
        val dx = nx - rawX; val dy = ny - rawY
        vx = vx * 0.4f + dx / dt * 0.6f; vy = vy * 0.4f + dy / dt * 0.6f
        speed = speed * 0.4f + hypot(dx, dy) / dt * 0.6f
        // Slipper du taket litt, fjærer stikka tilbake i hakket sitt. Det er ikke et dytt tilbake
        if (hypot(dx, dy) / dt < SLOW || t - sampleAt > PAUSE_MS) slowed = true
        val back = recoil(dx)
        if (back == 0f && hypot(dx, dy) / dt > 0.5f) slowed = false
        val ex = dx - back; lastX = ex; lastY = dy; val amp = amplify(hypot(ex, dy) / dt)
        if (way == Way.NEAREST) { rawX = nx; rawY = ny; ax = nx; ay = ny }
        else {
            val fx = edge(ax + ex * amp * gain(ex, ax, rawX, w), nx, w); val fy = edge(ay + dy * amp * gain(dy, ay, rawY, h), ny, h)
            // Tvinges siktet ut i kanten, blir prikken der den var og tar det igjen mens hånden beveger seg
            if (nx <= 1f || nx >= w - 1f) gx += ax + ex * amp - fx
            if (ny <= 1f || ny >= h - 1f) gy += ay + dy * amp - fy
            ax = fx; ay = fy; rawX = nx; rawY = ny
        }
        if (!held) { val g = hypot(gx, gy); if (g > 0.01f) { val q = 1f - min(g, hypot(ex, dy) * 0.6f) / g; gx *= q; gy *= q } }
        hx += ex; hy += dy; stepped = hypot(ex, dy) * amp
        if (hypot(hx - stillX, hy - stillY) > STILL_PX) { stillX = hx; stillY = hy; stillAt = t }
        sampleAt = t
        direction()
        choose(t)
    }

    /** Hvor mye av en bevegelse sidelengs som bare er stikka som faller i hakket: tilbake etter et dytt, eller begge veier når strøket er over. */
    private fun recoil(dx: Float): Float {
        if (way == Way.NEAREST || target < 0 || stops.isEmpty() || !settled && !slowed && dx * side >= 0f) return 0f
        var n = 0f; var best = Float.MAX_VALUE
        for (s in stops) { val d = abs(s - rawX); if (d < best) { best = d; n = s } }
        val back = n - rawX
        return if (back * dx <= 0f || best > RECOIL) 0f else if (dx > 0) min(dx, back) else max(dx, back)
    }

    /**
     * Et dytt på 100 punkter flytter siktet 100 punkter, uansett hvor stikka står – det er slik hånden er vant til. Ligger siktet foran stikka,
     * stopper det i kanten av skjermen mens stikka tar igjen resten. Ligger det bak, går det litt fortere det siste stykket, så de kommer
     * til kanten samtidig. Slik kan hele skjermen alltid nås.
     */
    private fun gain(d: Float, a: Float, raw: Float, size: Float): Float {
        val room = if (d > 0) size - raw else raw
        val far = if (d > 0) size - a else a
        if (far <= room || room < 1f || room > (far - room) * 2.5f) return 1f
        return min(far / room, MAX_GAIN)
    }

    /** Prikken går lenger enn hånden når du flytter deg, og like langt som hånden når du sikter rolig – eller når ingen knapper er kjent. */
    private fun amplify(v: Float) = if (boxes.isEmpty() || way == Way.NEAREST) 1f else 1f + (k.amp - 1f) * clamp((v - 0.2f) / 0.6f, 0f, 1f)

    private fun edge(a: Float, raw: Float, size: Float) = if (raw <= 1f) 0f else if (raw >= size - 1f) size else a.coerceIn(0f, size)

    /** Hvilken vei hånden dytter, og hvor tydelig. Snur du, regnes det nye dyttet fra der du snudde. */
    private fun direction() {
        if ((hx - farX) * ux + (hy - farY) * uy >= 0f) { farX = hx; farY = hy }
        else if (hypot(hx - farX, hy - farY) > TURN) {
            ox = farX; oy = farY; restX = farX; restY = farY; farX = hx; farY = hy
            if (target >= 0 && way == Way.NEXT && !settled) {
                if (pulled) { refused = target; refusedAt = sampleAt }
                left = -1; from = target; settled = true
            }
        }
        val lx = hx - ox; val ly = hy - oy; val m = hypot(lx, ly)
        if (m > LEASH) { ox = hx - lx / m * LEASH; oy = hy - ly / m * LEASH }
        if (m > 12f) { ux = lx / m; uy = ly / m }
        if (abs(hx - ox) > 12f) side = hx - ox
    }

    private fun rest() {
        ox = hx; oy = hy; restX = hx; restY = hy; farX = hx; farY = hy; ux = 0f; uy = 0f
        settled = true; left = -1; from = target; pulled = false
    }

    /** Hånden er i ro: prikken legger seg midt på knappen, og neste dytt regnes derfra. */
    private fun settle(now: Long) {
        // Farten er borte: velg etter der hånden faktisk stoppet
        vx = 0f; vy = 0f; speed = 0f; changedAt -= DWELL_MS
        choose(now)
        if (target < 0) near(now)
        if (target >= 0) { land(true); hold() }
        if (way == Way.NEXT) rebase(toX(), toY())
        rest()
    }

    /** Flytt siktet dit – men ikke lenger enn at alt på skjermen fortsatt kan nås med det stikka har igjen å gå på. */
    private fun rebase(qx: Float, qy: Float) {
        ax = clamp(qx, max(0f, w - MAX_GAIN * (w - rawX)), min(w, MAX_GAIN * rawX))
        ay = clamp(qy, max(0f, h - MAX_GAIN * (h - rawY)), min(h, MAX_GAIN * rawY))
        gx = qx - ax; gy = qy - ay
    }

    // ------------------------------------------------------------------ valget

    /** Som dagens lette magnet: knappen du står på, eller den nærmeste rett ved. */
    private fun near(now: Long) {
        val i = SnapLogic.pick(boxes, ax + gx, ay + gy, NEAR, NEAR / NEAR_SIDE)
        if (i >= 0 && (i != refused || inside(i, ax + gx, ay + gy))) { pulled = true; take(i, now) }
    }

    private fun choose(now: Long) {
        if (refused >= 0 && now - refusedAt > REFUSE_MS) refused = -1
        if (hypot(hx - ox, hy - oy) < PUSH) { if (target < 0) { if (!fast(now)) { near(now); if (target >= 0) land(false) } } else if (!settled) land(false); return }
        if (settled) {
            // Dyttet du deg vekk fra knappen, kan den ikke velges igjen før du snur. En lang rad: bare når du går ut av den
            if (way == Way.NEXT && target >= 0) { val b = boxes[target]; if ((if (abs(ux) > abs(uy)) b.r - b.l else b.b - b.t) <= LONG) left = target }
            from = target; settled = false
        }
        val travel = hypot(hx - restX, hy - restY)
        val ex = (ax + vx * LEAD_MS).coerceIn(0f, w); val ey = (ay + vy * LEAD_MS).coerceIn(0f, h)
        val sx = ax - (hx - ox); val sy = ay - (hy - oy)
        var best = -1; var bc = Float.MAX_VALUE; var second = Float.MAX_VALUE; var mine = Float.MAX_VALUE
        for (i in boxes.indices) {
            if (i == left || i == refused && !inside(i, ax, ay)) continue
            val c = cost(i, ex, ey, sx, sy, travel)
            if (c == Float.MAX_VALUE) continue
            if (i == target) mine = c
            if (c < bc || c == bc && best >= 0 && boxes[i].area < boxes[best].area) { second = bc; bc = c; best = i } else if (c < second) second = c
        }
        when {
            // Ingenting den veien: hold litt, og slipp så hånden fri
            best < 0 -> if (target >= 0 && (target != left || travel > FREE)) { target = -1; from = -1; previous = -1; letGo() }
            best == target -> Unit
            mine != Float.MAX_VALUE && bc + KEEP > mine -> Unit
            now - changedAt < DWELL_MS -> Unit
            second - bc < DOUBT && travel < PUSH * 1.6f && !inside(best, ex, ey) -> Unit     // i tvil: vent litt til
            else -> { pulled = target < 0; take(best, now) }
        }
        if (target >= 0 && target != left) land(false)
    }

    /** Hvor godt knapp [i] passer med det hånden gjør (lavest er best). [ex],[ey] = dit hånden er på vei, [sx],[sy] = der dyttet begynte. */
    private fun cost(i: Int, ex: Float, ey: Float, sx: Float, sy: Float, travel: Float): Float {
        val b = boxes[i]
        val dx = if (ex < b.l) b.l - ex else if (ex > b.r) b.r - ex else 0f
        val dy = if (ey < b.t) b.t - ey else if (ey > b.b) b.b - ey else 0f
        if (dx == 0f && dy == 0f) return when {
            from >= 0 && from != i && way == Way.NEXT && contains(b, boxes[from]) -> 140f   // flata rundt knappen du kom fra: naboen går foran
            b.r - b.l > LONG || b.b - b.t > LONG -> if (way == Way.NEAREST) LONG_NEAR else LONG_COST       // stor flate: en knapp rett ved siden av hånden går foran
            else -> 0f
        }
        val d = hypot(dx, dy); val big = if (b.r - b.l > LONG || b.b - b.t > LONG) LONG_COST else 0f
        // Sidelengs faller stikka i hakk med ~190 punkter mellom, så en avstand sidelengs teller mindre (som i dagens magnet)
        if (way == Way.NEAREST) return if (d <= k.range) hypot(dx * NEAR / NEAR_SIDE, dy) + big else Float.MAX_VALUE
        // Retningen fra der dyttet begynte til knappens midtre del
        val kx = min((b.r - b.l) * 0.3f, 48f); val ky = min((b.b - b.t) * 0.3f, 48f)
        val qx = clamp(sx, b.l + kx, b.r - kx) - sx; val qy = clamp(sy, b.t + ky, b.b - ky) - sy
        val q = hypot(qx, qy); val c = if (q < 1f) 0f else (qx * ux + qy * uy) / q
        val short = from >= 0 && travel < SHORT
        // Ikke rett fram, men rett ved: knappen du nettopp passerte, eller den siste før kanten av skjermen
        if (c < CONE) return if (d > PAST || short && ax > 0f && ax < w && ay > 0f && ay < h) Float.MAX_VALUE else d + 20f + big
        val gap = if (from < 0) Float.MAX_VALUE else boxes[from].let { f -> hypot(max(0f, max(b.l - f.r, f.l - b.r)), max(0f, max(b.t - f.b, f.t - b.b))) }
        if (min(gap, b.distance(ax, ay)) > max(if (from >= 0 || !short) min(k.range, travel * k.reach) else 0f, min(k.reach * travel, if (from >= 0) FAR else k.range))) return Float.MAX_VALUE
        return if (short) abs(dx * ux + dy * uy) + ACROSS * abs(dx * uy - dy * ux) + (1f - c) * 150f + big else d + big
    }

    /** Skifter valget flere ganger mellom to bilder, er det fortsatt knappen som lyste på det siste bildet et raskt trykk skal treffe. */
    private fun take(i: Int, now: Long) { if (i == target) return; previous = shown; changedAt = now; target = i }
    /** Knappen holder prikken: den glir dit fra der den er. */
    private fun hold() { if (held) return; val wx = toX(); val wy = toY(); held = true; shift(goalX - wx, goalY - wy) }
    /** Målet flytter seg så langt uten at hånden gjorde det: prikken blir der den er, og glir dit. */
    private fun shift(dx: Float, dy: Float) { offX -= dx; offY -= dy; px += dx; py += dy; softX += dx; softY += dy }
    /** Prikken følger hånden igjen, fra der den er på vei nå. */
    private fun letGo() { if (!held) return; held = false; gx = goalX - ax; gy = goalY - ay }

    /**
     * Stedet på knappen. Mens hånden beveger seg: så nær hånden som mulig, så prikken går med den. [calm] = i ro: midt på små knapper, og på store
     * og lange der hånden er, litt innenfor kanten.
     */
    private fun land(calm: Boolean) {
        val b = boxes[target]; val wx = if (way == Way.NEAREST && !calm) ax else ax + gx; val wy = if (way == Way.NEAREST && !calm) ay else ay + gy
        val qx = spot(b.l, b.r, wx, calm); val qy = spot(b.t, b.b, wy, calm)
        spotX = qx; spotY = qy
        if (covered(target, qx, qy)) aside(qx, qy)
        // Ny knapp, midt på den når hånden er i ro, eller et sted som flytter seg mer enn hånden: prikken glir dit. Ellers går den med hånden, uten forsinkelse
        if (held && (calm || target != landed || hypot(spotX - goalX, spotY - goalY) > stepped + 12f)) shift(spotX - goalX, spotY - goalY)
        goalX = spotX; goalY = spotY; landed = target
    }
    private var landed = -1
    private var spotX = 0f; private var spotY = 0f

    private fun spot(lo: Float, hi: Float, p: Float, calm: Boolean): Float {
        val size = hi - lo; val m = if (!calm) min(size / 3, 24f) else if (size <= 160f) size / 2 else if (size <= LONG) size / 3 else 48f
        return clamp(p, lo + m, hi - m)
    }

    /** Som coerceIn, men tåler at grensene krysser hverandre med en avrunding (da ville coerceIn stoppet hele musa). */
    private fun clamp(v: Float, lo: Float, hi: Float) = min(max(v, lo), max(lo, hi))

    /** En mindre knapp ligger der: legg prikken rett ved siden av den, på den siden som er nærmest. */
    private fun aside(cx: Float, cy: Float) {
        var bd = Float.MAX_VALUE
        for (n in boxes.indices) {
            if (n == target || boxes[n].area >= boxes[target].area || !inside(n, cx, cy)) continue
            val c = boxes[n]; val b = boxes[target]
            for (s in 0..3) {
                val qx = when (s) { 0 -> c.l - min(24f, (c.l - b.l) / 2); 1 -> c.r + min(24f, (b.r - c.r) / 2); else -> cx }; val qy = when (s) { 2 -> c.t - min(16f, (c.t - b.t) / 2); 3 -> c.b + min(16f, (b.b - c.b) / 2); else -> cy }
                val d = abs(qx - cx) + abs(qy - cy)
                if (d < bd && inside(target, qx, qy) && !covered(target, qx, qy)) { bd = d; spotX = qx; spotY = qy }
            }
        }
    }

    private fun covered(i: Int, qx: Float, qy: Float): Boolean {
        for (n in boxes.indices) if (n != i && boxes[n].area < boxes[i].area && inside(n, qx, qy)) return true
        return false
    }

    // ------------------------------------------------------------------ prikken

    private fun fast(now: Long) = speed > FAST && now - sampleAt < 120

    /** Ett bilde. [follow] = dagens utglatting (JoyLearn.follow). Resultatet står i [x], [y] og [target]. */
    fun frame(now: Long, follow: Float) {
        if (sampleAt < 0) return
        val dt = if (frameAt < 0) 16f else (now - frameAt).coerceIn(1L, 50L).toFloat()
        frameAt = now
        if (now - sampleAt > STILL_MS) { speed = 0f; vx = 0f; vy = 0f }
        if (!settled && now - stillAt > STILL_MS) settle(now)
        else if (settled) { val q = min(1f, dt / DRIFT_MS); ox += (hx - ox) * q; oy += (hy - oy) * q; restX = ox; restY = oy }
        // Flytter du fort, følger prikken hånden som i dag (knappen den er på vei mot, lyser alt). Når du bremser, glir den på plass
        val want = target >= 0 && !fast(now)
        if (want) hold()
        else letGo()
        // Uten kjente knapper: dagens utglatting, på punktet. Med knapper: et rykk glattes en gang til, så det fordeles på flere bilder
        val once = boxes.isEmpty()
        if (once) { offX += softX - px; offY += softY - py; softX = px; softY = py }
        px += (toX() - px) * follow; py += (toY() - py) * follow
        if (once) { softX = px; softY = py }
        else { val f = follow + (1f - follow) * clamp(1f - hypot(px - softX, py - softY) / SOFT, 0f, 1f); softX += (px - softX) * f; softY += (py - softY) * f }
        // Forspranget glir til null: myk start og stopp uten å gå forbi (kritisk dempet, regnet nøyaktig, lik ved 30 og 60 bilder i sekundet)
        val wasX = offX; val wasY = offY; val e = exp(-GLIDE * dt); val cx = offVx + GLIDE * offX; val cy = offVy + GLIDE * offY
        offX = (offX + cx * dt) * e; offY = (offY + cy * dt) * e; offVx = (offVx - GLIDE * cx * dt) * e; offVy = (offVy - GLIDE * cy * dt) * e
        // Selve glidningen er aldri et stort steg på ett bilde
        val glide = hypot(offX - wasX, offY - wasY); val most = MAX_GLIDE * dt / 16f
        if (glide > most) { val q = most / glide; offX = wasX + (offX - wasX) * q; offY = wasY + (offY - wasY) * q; offVx *= q; offVy *= q }
        var nx = (softX + offX).coerceIn(0f, w); var ny = (softY + offY).coerceIn(0f, h)
        // Aldri mot hånden: det som går motsatt vei av den siste meldingen, venter til hånden er i ro
        val v = hypot(lastX, lastY)
        if (v > 6f && now - sampleAt <= STILL_MS && boxes.isNotEmpty()) {
            val back = ((nx - x) * lastX + (ny - y) * lastY) / v
            if (back < 0f) { nx -= back * lastX / v; ny -= back * lastY / v; offX = nx - softX; offY = ny - softY; offVx = 0f; offVy = 0f }
        }
        // Ingen fartsgrense på selve følgingen: det ble prøvd, og da hang prikken etter og gikk mot hånden når den snudde
        x = nx.coerceIn(0f, w); y = ny.coerceIn(0f, h); shown = target
    }

    // ------------------------------------------------------------------ trykket

    /**
     * Knappen et trykk nå skal treffe; stedet er [landX], [landY]. Byttet valget like før trykket (raskere enn noen rekker å se det), var det
     * trykket som flyttet stikka: da gjelder knappen som lyste før. Er skiftet ikke tegnet ennå, gjelder den som lyser. -1 = ingen; da brukes dagens regler.
     */
    fun press(now: Long): Int {
        if (target != shown && shown in boxes.indices) { target = shown; left = -1 }
        else if (now - changedAt < SEEN_MS && previous in boxes.indices) { target = previous; left = -1 }
        previous = -1
        if (target >= 0) { land(true); hold(); if (way == Way.NEXT) rebase(goalX, goalY) }
        rest(); shown = target
        return target
    }
    val landX get() = goalX
    val landY get() = goalY

    /** Trykket ble til å dra: magneten slipper, og prikken følger hånden derfra. */
    fun drag() { target = -1; shown = -1; previous = -1; held = false; gx = x - ax; gy = y - ay; if (way == Way.NEXT) rebase(x, y); px = x; py = y; softX = x; softY = y; offX = 0f; offY = 0f; offVx = 0f; offVy = 0f; rest() }

    /** Stikka fjærer når den slippes etter et trykk: det som skjedde imens, teller ikke. */
    fun released(nx: Float, ny: Float) {
        rawX = nx; rawY = ny; vx = 0f; vy = 0f; speed = 0f
        if (way == Way.NEXT) rebase(toX(), toY()) else { val qx = toX(); val qy = toY(); ax = nx; ay = ny; if (!held) { gx = qx - ax; gy = qy - ay } }
        rest()
    }

    companion object {
        /** Så langt må hånden dytte før valget går videre. Et trykk flytter stikka 8–24 punkter (opptakene fra bilen). */
        const val PUSH = 36f
        const val MAX_GLIDE = 60f
        /** Små bevegelser går rett gjennom den andre utglattingen, rykk på mer enn dette får hele. */
        const val SOFT = 150f
        const val LEAD_MS = 30f
        const val KEEP = 14f
        const val CONE = 0.6f
        const val SHORT = 110f
        const val ACROSS = 2f
        const val PAST = 95f
        const val STILL_PX = 16f
        /** Hvor fort prikken glir på plass: det meste er unnagjort på ~0,12 s. */
        const val GLIDE = 0.034f
        const val TURN = 28f
        const val SLOW = 0.15f
        /** Bilen sender hvert 42.–63. ms mens stikka beveger seg. Lenger mellom to meldinger = den sto stille imens. */
        const val PAUSE_MS = 70L
        const val STILL_MS = 90L
        const val LEASH = 60f
        const val FREE = 90f
        const val FAR = 700f
        const val DWELL_MS = 50L
        const val SEEN_MS = 110L
        const val REFUSE_MS = 1500L
        const val DRIFT_MS = 1500f
        const val DOUBT = 10f
        const val FAST = 1.2f
        const val MAX_GAIN = 6f
        const val RECOIL = 95f
        const val LONG = 420f
        const val LONG_COST = 60f
        /** Det samme for NEAREST, der sidelengs teller mindre: med 60 kunne en lang rad ikke velges fra hakket ved siden av de tre prikkene. */
        const val LONG_NEAR = 24f
        /** Som dagens lette magnet (JoyMouseService.choose). */
        const val NEAR = 36f
        const val NEAR_SIDE = 95f
    }
}

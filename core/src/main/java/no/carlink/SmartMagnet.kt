package no.carlink

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Den smarte magneten: bestemmer hele tiden hvilken knapp hånden er på vei mot, og lar prikken gli dit av seg selv. Uten Android –
 * prøvd i SmartMagnetTest og SmartMagnetBenchTest på ekte joystickbevegelser fra bilen. (Eier, 23. desember 2026: «den må bestemme seg
 * for hvilken knapp jeg vil treffe til enhver tid og suge seg til den uten at jeg må bevege hele veien».)
 *
 * Tre punkter, alle i skjermpunkter:
 *  - **stikka** (raw): der bilen sier at stikka står.
 *  - **siktet** (a): der hånden sikter. Følger stikka, men regnes fra knappen prikken sist la seg på – ikke fra stikkas egen stilling.
 *  - **prikken** ([x], [y]): det du ser. Glir til den valgte knappen, ellers følger den siktet slik som musa i dag.
 *
 * Kjente metoder som er brukt: valg etter retning og avstand (som Android flytter fokus med piltaster), forutsagt endepunkt fra farten
 * (men bare 70 ms fram), knapper som «holder» til du dytter tydelig videre (sticky targets), og nærmeste knapp når du er i ro (bubble cursor,
 * det samme som dagens magnet). Forskjellen mellom stikka og siktet gis tilbake litt etter litt mens hånden beveger seg ([gain]), slik
 * at hele skjermen alltid kan nås og prikken aldri flytter seg uten at hånden gjør det.
 *
 * Alt skjer på én tråd (skjermtråden). Ingenting lages nytt per bilde.
 */
class SmartMagnet(private val w: Float, private val h: Float, private val k: Tune = Tune()) {
    class Tune(val push: Float = 32f, val lead: Float = 70f, val keepSlow: Float = 60f, val keepFast: Float = 18f, val glide: Float = 0.030f, val reach: Float = 5f,
        val reachFree: Float = 3f, val capFree: Float = 300f, val cap: Float = 700f, val dwell: Long = 60L, val still: Long = 90L, val cone: Float = 0.6f, val across: Float = 2f, val turn: Float = 28f)

    private var boxes: List<SnapLogic.Box> = emptyList()
    /** Stikkas faste hakk sidelengs i skjermpunkter (SnapLogic.DETENTS gjennom læringen). Tom = ukjent. */
    var stops: FloatArray = FloatArray(0)

    /** Knappen som er valgt (lyser, og som et trykk treffer), eller -1. Nummer i lista fra [setTargets]. */
    var target = -1; private set
    var x = -1f; private set
    var y = -1f; private set

    // Stikka
    private var rawX = 0f; private var rawY = 0f
    private var sampleAt = -1L
    private var vx = 0f; private var vy = 0f
    private var speed = 0f
    // Siktet, og hvor langt prikkens mål ligger fra det (gis tilbake mens hånden beveger seg)
    private var ax = 0f; private var ay = 0f
    private var gx = 0f; private var gy = 0f
    // Hånden siden sist den var i ro. [ox],[oy] = et punkt som slepes etter hånden: gir retning og hvor tydelig dyttet er
    private var hx = 0f; private var hy = 0f
    private var ox = 0f; private var oy = 0f
    private var restX = 0f; private var restY = 0f
    private var farX = 0f; private var farY = 0f
    private var ux = 0f; private var uy = 0f
    private var side = 0f                       // hvilken vei sidelengs du sist dyttet
    private var settled = true
    private var stillX = 0f; private var stillY = 0f; private var stillAt = 0L
    private var from = -1                       // knappen du dyttet deg vekk fra
    private var left = -1                       // knappen som ikke kan velges igjen før du snur
    private var refused = -1; private var refusedAt = 0L
    private var pulled = false                  // valgt fra åpen flate (ikke fra en annen knapp)
    // Prikken
    private var goalX = 0f; private var goalY = 0f
    private var sx = 0f; private var sy = 0f    // prikkens fart, punkter per ms
    private var frameAt = -1L
    private var held = false
    private var previous = -1; private var changedAt = Long.MIN_VALUE / 2

    /** Er det noe igjen å tegne? (Ellers kan bildene stoppe, som i dag.) */
    fun moving(now: Long): Boolean = !settled || now - sampleAt <= k.still || hypot(goalNowX() - x, goalNowY() - y) > 0.5f

    fun reset() { sampleAt = -1L; frameAt = -1L; target = -1; settled = true; from = -1; left = -1; refused = -1; previous = -1 }

    // ------------------------------------------------------------------ knappene

    /** Ny knappeliste (ca. tre ganger i sekundet). En liste kan være tom, gammel eller ha flyttet på seg: prikken hopper aldri av det. */
    fun setTargets(list: List<SnapLogic.Box>, now: Long) {
        val old = boxes
        if (list === old) return
        val t = same(old, target, list); val f = same(old, from, list); val l = same(old, left, list)
        val r = same(old, refused, list); val p = same(old, previous, list)
        val lost = target >= 0 && t < 0
        boxes = list; target = t; from = f; left = l; refused = r; previous = p
        if (sampleAt < 0) return
        if (lost) {
            // Knappen er borte: prikken blir stående, og hånden sikter derfra
            letGo(); previous = -1
            if (settled) { rebase(x, y); goalX = x; goalY = y }
        }
        if (settled) {
            if (target < 0) { target = near(ax + gx, ay + gy); if (target >= 0) { land(target, x, y); from = target; rebase(goalX, goalY); changedAt = now } }
            else if (inside(target, goalX, goalY)) Unit
            else land(target, x, y)
        }
    }

    /** Den samme knappen i den nye lista: helt likt sted, eller nesten (en liten forskyvning). */
    private fun same(old: List<SnapLogic.Box>, i: Int, list: List<SnapLogic.Box>): Int {
        if (i !in old.indices) return -1
        val o = old[i]; var best = -1; var bestShare = 0.6f
        for (k in list.indices) {
            val b = list[k]
            if (b.l == o.l && b.t == o.t && b.r == o.r && b.b == o.b) return k
            val iw = min(b.r, o.r) - max(b.l, o.l); val ih = min(b.b, o.b) - max(b.t, o.t)
            if (iw <= 0 || ih <= 0) continue
            val share = iw * ih / (b.area + o.area - iw * ih)
            if (share > bestShare) { bestShare = share; best = k }
        }
        return best
    }

    private fun inside(i: Int, px: Float, py: Float) = boxes[i].let { px >= it.l && px <= it.r && py >= it.t && py <= it.b }

    /** Som dagens magnet: knappen du står på, eller den nærmeste rett ved. */
    private fun near(px: Float, py: Float): Int {
        val i = SnapLogic.pick(boxes, px, py, NEAR, NEAR / NEAR_SIDE, target)
        return if (i == refused && i >= 0 && !inside(i, px, py)) -1 else i
    }

    // ------------------------------------------------------------------ hånden

    /** En ny stilling fra bilen (skjermpunkter), [t] i ms. */
    fun sample(t: Long, px: Float, py: Float) {
        if (sampleAt < 0) {
            rawX = px; rawY = py; ax = px; ay = py; gx = 0f; gy = 0f; x = px; y = py; goalX = px; goalY = py; sx = 0f; sy = 0f
            vx = 0f; vy = 0f; speed = 0f
            rest(); sampleAt = t; settled = false; stillX = hx; stillY = hy; stillAt = t
            return
        }
        val dt = (t - sampleAt).coerceIn(20L, 200L).toFloat()
        val dx = px - rawX; val dy = py - rawY
        vx = vx * 0.4f + dx / dt * 0.6f; vy = vy * 0.4f + dy / dt * 0.6f
        speed = speed * 0.4f + hypot(dx, dy) / dt * 0.6f
        // Slipper du taket litt, fjærer stikka tilbake i hakket sitt. Det er ikke et dytt tilbake.
        val ex = dx - recoil(dx)
        val mx = ex * gain(ex, ax, rawX, w); val my = dy * gain(dy, ay, rawY, h)
        ax = (ax + mx).coerceIn(0f, w); ay = (ay + my).coerceIn(0f, h)
        rawX = px; rawY = py
        // I kanten av stikka er siktet også i kanten; prikken henter det inn mens hånden beveger seg
        val fx = if (rawX <= 1f) 0f else if (rawX >= w - 1f) w else ax; val fy = if (rawY <= 1f) 0f else if (rawY >= h - 1f) h else ay
        gx += ax - fx; gy += ay - fy; ax = fx; ay = fy
        if (!held) giveBack(hypot(ex, dy))
        hx += ex; hy += dy
        if (hypot(hx - stillX, hy - stillY) > STILL_PX) { stillX = hx; stillY = hy; stillAt = t }
        direction()
        sampleAt = t
        choose(t)
    }

    /** Hvor mye av en bevegelse sidelengs som bare er stikka som faller tilbake i hakket (motsatt vei av dyttet). */
    private fun recoil(dx: Float): Float {
        if (target < 0 || dx * side >= 0f || stops.isEmpty()) return 0f
        var n = 0f; var best = Float.MAX_VALUE
        for (s in stops) { val d = abs(s - rawX); if (d < best) { best = d; n = s } }
        val back = n - rawX
        return if (back * dx <= 0f || best > RECOIL) 0f else if (dx > 0) min(dx, back) else max(dx, back)
    }

    /**
     * Et dytt på 100 punkter flytter siktet 100 punkter, uansett hvor stikka står – det er slik hånden er vant til. Ligger siktet foran stikka,
     * stopper det i kanten av skjermen mens stikka tar igjen resten (som en vanlig mus). Ligger det bak, går det litt fortere det siste stykket,
     * så siktet og stikka kommer til kanten samtidig. Slik gis forskjellen tilbake uten hopp, og hele skjermen kan alltid nås.
     */
    private fun gain(d: Float, a: Float, raw: Float, size: Float): Float {
        val room = if (d > 0) size - raw else raw
        val way = if (d > 0) size - a else a
        if (way <= room || room < 1f || room > (way - room) * 2.5f) return 1f
        return min(way / room, MAX_GAIN)
    }

    /** Prikkens forsprang gis tilbake mens hånden beveger seg – aldri mer enn 60 % av bevegelsen, så prikken alltid går samme vei som hånden. */
    private fun giveBack(moved: Float) {
        val g = hypot(gx, gy)
        if (g < 0.01f) return
        val q = 1f - min(g, moved * 0.6f) / g
        gx *= q; gy *= q
    }

    /** Hvilken vei hånden dytter, og hvor tydelig. Snur du, regnes det nye dyttet fra der du snudde. */
    private fun direction() {
        var lx = hx - ox; var ly = hy - oy
        val back = (hx - farX) * ux + (hy - farY) * uy
        if (back >= 0f) { farX = hx; farY = hy }
        else if (hypot(hx - farX, hy - farY) > k.turn) {
            ox = farX; oy = farY; restX = farX; restY = farY
            lx = hx - ox; ly = hy - oy
            farX = hx; farY = hy
            if (target >= 0) { if (pulled) { refused = target; refusedAt = sampleAt }; left = target; from = target }
            settled = false; turned = true
        }
        val m = hypot(lx, ly)
        if (m > LEASH) { ox = hx - lx / m * LEASH; oy = hy - ly / m * LEASH }
        if (m > 12f) { ux = lx / m; uy = ly / m }
        if (abs(hx - ox) > 12f) side = hx - ox
    }
    private var turned = false

    private fun rest() {
        ox = hx; oy = hy; restX = hx; restY = hy; farX = hx; farY = hy; ux = 0f; uy = 0f
        settled = true; left = -1; from = target; turned = false
    }

    /** Hånden er i ro: prikken ligger på knappen, og neste dytt regnes derfra. */
    private fun settle(now: Long) {
        if (target < 0) { val t = near(ax + gx, ay + gy); if (t >= 0) { take(t, now); land(t, ax + gx, ay + gy) } }
        if (target >= 0) rebase(goalX, goalY) else rebase(ax + gx, ay + gy)
        rest()
    }

    /** Flytt siktet til ([px], [py]) – men ikke lenger enn at alt på skjermen fortsatt kan nås med det stikka har igjen å gå på. */
    private fun rebase(px: Float, py: Float) {
        ax = px.coerceIn(max(0f, w - MAX_GAIN * (w - rawX)), min(w, MAX_GAIN * rawX))
        ay = py.coerceIn(max(0f, h - MAX_GAIN * (h - rawY)), min(h, MAX_GAIN * rawY))
        gx = px - ax; gy = py - ay
    }

    // ------------------------------------------------------------------ valget

    private fun choose(now: Long) {
        if (refused >= 0 && now - refusedAt > REFUSE_MS) refused = -1
        val push = hypot(hx - ox, hy - oy)
        if (push < k.push) {
            if (target < 0 && !fast(now)) near(ax + gx, ay + gy).let { if (it >= 0) { take(it, now); land(it, ax + gx, ay + gy); pulled = true } }
            else if (target >= 0) slide()
            return
        }
        // Dyttet du deg vekk fra knappen du lå på, kan den ikke velges igjen før du snur (en lang rad: bare når du går ut av den)
        if (settled && target >= 0) { val b = boxes[target]; if ((if (abs(ux) > abs(uy)) b.r - b.l else b.b - b.t) <= LONG) left = target; from = target; settled = false }
        val travel = hypot(hx - restX, hy - restY)
        val ex = (ax + vx * k.lead).coerceIn(0f, w); val ey = (ay + vy * k.lead).coerceIn(0f, h)
        val px = ax - (hx - ox); val py = ay - (hy - oy)
        val reach = if (from >= 0) min(k.reach * travel, k.cap) else min(k.reachFree * travel, k.capFree)
        var best = -1; var bc = Float.MAX_VALUE; var second = Float.MAX_VALUE; var now1 = Float.MAX_VALUE
        for (i in boxes.indices) {
            if (i == left) continue
            val c = cost(i, ex, ey, px, py, reach)
            if (c == Float.MAX_VALUE) continue
            if (i == target) now1 = c
            if (c < bc || c == bc && best >= 0 && boxes[i].area < boxes[best].area) { second = bc; bc = c; best = i } else if (c < second) second = c
        }
        when {
            best < 0 -> {
                // Ingenting den veien: hold litt, og slipp så hånden fri
                if (target >= 0 && (target == left && (turned && pulled || travel > FREE && near(ax, ay) != target) || target != left && near(ax, ay) != target)) drop()
                else slide()
            }
            best == target -> slide()
            target >= 0 && target != left && best != target && now1 != Float.MAX_VALUE && bc + (if (speed < 0.5f) k.keepSlow else k.keepFast) > now1 -> slide()
            second - bc < DOUBT && !inside(best, ex, ey) && push < k.push * 1.6f -> slide()       // i tvil: vent litt til
            now - changedAt < k.dwell && !inside(best, ex, ey) -> slide()
            else -> { pulled = from < 0; take(best, now); land(best, ax, ay) }
        }
        turned = false
    }

    /** Hvor godt knapp [i] passer med det hånden gjør (lavest er best). [ex],[ey] = dit hånden er på vei, [px],[py] = der dyttet begynte. */
    private fun cost(i: Int, ex: Float, ey: Float, px: Float, py: Float, reach: Float): Float {
        val b = boxes[i]
        val dx = if (ex < b.l) b.l - ex else if (ex > b.r) b.r - ex else 0f
        val dy = if (ey < b.t) b.t - ey else if (ey > b.b) b.b - ey else 0f
        if (dx == 0f && dy == 0f) return when {
            i == refused && !inside(i, ax, ay) -> Float.MAX_VALUE
            from >= 0 && from != i && contains(b, boxes[from]) -> 140f     // flata rundt knappen du kom fra: naboen går foran
            b.r - b.l > LONG || b.b - b.t > LONG -> 70f                     // stor flate: en knapp rett foran går foran
            else -> 0f
        }
        if (i == refused) return Float.MAX_VALUE
        // Retningen fra der dyttet begynte til knappens midtre del
        val kx = min((b.r - b.l) * 0.3f, 48f); val ky = min((b.b - b.t) * 0.3f, 48f)
        val qx = px.coerceIn(b.l + kx, b.r - kx) - px; val qy = py.coerceIn(b.t + ky, b.b - ky) - py
        val q = hypot(qx, qy)
        if (q < 1f) return Float.MAX_VALUE
        val c = (qx * ux + qy * uy) / q
        if (c < k.cone) return Float.MAX_VALUE
        // Hvor langt det er å gli: fra kanten av knappen du kom fra, ellers fra siktet
        val gap = if (from >= 0) boxes[from].let { f -> hypot(max(0f, max(b.l - f.r, f.l - b.r)), max(0f, max(b.t - f.b, f.t - b.b))) } else Float.MAX_VALUE
        if (min(gap, b.distance(ax, ay)) > reach) return Float.MAX_VALUE
        val along = dx * ux + dy * uy; val across = abs(dx * uy - dy * ux)
        return (if (along < 0) -along * 1.3f else along) + k.across * across + (1f - c) * 150f
    }

    private fun contains(o: SnapLogic.Box, i: SnapLogic.Box) = o.l <= i.l && o.t <= i.t && o.r >= i.r && o.b >= i.b && o.area > i.area

    private fun take(i: Int, now: Long) { if (i == target) return; previous = target; changedAt = now; target = i; settled = false }
    private fun drop() { previous = -1; target = -1; from = -1; letGo() }
    /** Prikken følger hånden igjen, fra der den er nå. */
    private fun letGo() { if (held) { held = false; gx = x - ax; gy = y - ay } }

    /** Stedet prikken legger seg: midt på små knapper; på store og lange så nær hånden som mulig, litt innenfor kanten. */
    private fun land(i: Int, px: Float, py: Float) {
        val b = boxes[i]
        goalX = spot(b.l, b.r, px); goalY = spot(b.t, b.b, py)
        if (!covered(i, goalX, goalY)) return
        // En mindre knapp ligger der: legg prikken rett ved siden av den, på den siden som er nærmest
        val cx = goalX; val cy = goalY; var bd = Float.MAX_VALUE
        for (n in boxes.indices) {
            if (n == i || boxes[n].area >= boxes[i].area || !inside(n, cx, cy)) continue
            val c = boxes[n]
            for (side in 0..3) {
                val qx = when (side) { 0 -> c.l - 24f; 1 -> c.r + 24f; else -> cx }; val qy = when (side) { 2 -> c.t - 16f; 3 -> c.b + 16f; else -> cy }
                val d = abs(qx - cx) + abs(qy - cy)
                if (d < bd && inside(i, qx, qy) && !covered(i, qx, qy)) { bd = d; goalX = qx; goalY = qy }
            }
        }
    }

    private fun spot(lo: Float, hi: Float, p: Float): Float {
        val size = hi - lo; val mid = (lo + hi) / 2
        return when {
            size <= 160f -> mid
            size <= LONG -> p.coerceIn(mid - size / 6, mid + size / 6)
            else -> p.coerceIn(lo + 48f, hi - 48f)
        }
    }

    private fun covered(i: Int, px: Float, py: Float): Boolean {
        for (k in boxes.indices) if (k != i && boxes[k].area < boxes[i].area && inside(k, px, py)) return true
        return false
    }

    /** På en lang rad følger prikken hånden bortover, som i dag. */
    private fun slide() {
        if (target < 0) return
        val b = boxes[target]
        val wide = b.r - b.l > LONG; val high = b.b - b.t > LONG
        if (!wide && !high) return
        val ox = goalX; val oy = goalY
        land(target, if (wide) ax + gx else ox, if (high) ay + gy else oy)
    }

    // ------------------------------------------------------------------ prikken

    private fun fast(now: Long) = speed > FAST && now - sampleAt < 120
    private fun goalNowX() = if (held) goalX else ax + gx
    private fun goalNowY() = if (held) goalY else ay + gy

    /** Ett bilde. [follow] = dagens utglatting (JoyLearn.follow). Resultatet står i [x], [y] og [target]. */
    fun frame(now: Long, follow: Float) {
        if (sampleAt < 0) return
        val dt = if (frameAt < 0) 16f else (now - frameAt).coerceIn(1L, 50L).toFloat()
        frameAt = now
        if (now - sampleAt > k.still) { speed = 0f; vx = 0f; vy = 0f }
        if (!settled && now - stillAt > k.still) settle(now)
        else if (settled) { val q = min(1f, dt / DRIFT_MS); ox += (hx - ox) * q; oy += (hy - oy) * q; restX = ox; restY = oy }
        // Flytter du fort, følger prikken hånden som i dag (knappen den er på vei mot, lyser alt); når du bremser, glir den på plass
        if (target >= 0 && !fast(now)) held = true else letGo()
        val px = x; val py = y
        val f = 1f - (1f - follow).pow(dt / 16.7f)
        if (held) {
            val b = boxes[target]
            if (b.r - b.l > LONG && abs(goalX - x) < 60f) { x += (goalX - x) * f; sx = (x - px) / dt } else glideX(dt)
            if (b.b - b.t > LONG && abs(goalY - y) < 60f) { y += (goalY - y) * f; sy = (y - py) / dt } else glideY(dt)
        } else {
            x += (ax + gx - x) * f; y += (ay + gy - y) * f
            sx = (x - px) / dt; sy = (y - py) / dt
        }
        x = x.coerceIn(0f, w); y = y.coerceIn(0f, h)
    }

    // Myk start og myk stopp uten å gå forbi (kritisk dempet fjær, regnet nøyaktig, så den er lik ved 30 og 60 bilder i sekundet)
    private fun glideX(dt: Float) { val e = exp(-k.glide * dt); val d = x - goalX; sx = cap(sx, d); val c = sx + k.glide * d; x = goalX + (d + c * dt) * e; sx = (sx - k.glide * c * dt) * e }
    private fun glideY(dt: Float) { val e = exp(-k.glide * dt); val d = y - goalY; sy = cap(sy, d); val c = sy + k.glide * d; y = goalY + (d + c * dt) * e; sy = (sy - k.glide * c * dt) * e }
    /** Farten inn mot knappen holdes så lav at prikken ikke går forbi den. */
    private fun cap(v: Float, d: Float) = if (d > 0) max(v, -k.glide * d) else min(v, -k.glide * d)

    // ------------------------------------------------------------------ trykket

    /**
     * Knappen et trykk nå skal treffe. Byttet valget like før trykket (raskere enn noen rekker å se det), var det trykket som flyttet stikka:
     * da gjelder knappen som lyste før. -1 = ingen; da brukes dagens regler.
     */
    fun press(now: Long): Int {
        if (now - changedAt < SEEN_MS && previous in boxes.indices) { take(previous, now); left = -1 }
        if (target >= 0) { land(target, ax + gx, ay + gy); held = true; rebase(goalX, goalY); rest(); changedAt = now - SEEN_MS }
        return target
    }
    val landX get() = goalX
    val landY get() = goalY

    /** Trykket ble til å dra: magneten slipper, og prikken følger hånden derfra. */
    fun drag() { target = -1; previous = -1; held = false; rebase(x, y); goalX = x; goalY = y; rest() }

    /** Stikka fjærer når den slippes etter et trykk: alt som skjedde imens, teller ikke. */
    fun released(px: Float, py: Float) { rawX = px; rawY = py; vx = 0f; vy = 0f; speed = 0f; rebase(if (target >= 0) goalX else x, if (target >= 0) goalY else y); rest() }

    companion object {
        /** Så langt må hånden dytte før valget kan gå videre. Et trykk flytter stikka 8–24 punkter (opptakene fra bilen). */
        const val STILL_PX = 14f
        const val LEASH = 60f
        const val FREE = 90f
        const val SEEN_MS = 110L
        const val REFUSE_MS = 1500L
        const val DRIFT_MS = 1500f
        const val DOUBT = 10f
        const val FAST = 1.2f
        const val MAX_GAIN = 6f
        const val RECOIL = 95f
        const val LONG = 420f
        /** Som dagens lette magnet (JoyMouseService.choose). */
        const val NEAR = 36f
        const val NEAR_SIDE = 95f
    }
}

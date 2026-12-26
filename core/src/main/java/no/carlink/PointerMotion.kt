package no.carlink

import kotlin.math.abs

/**
 * «Faster pointer» i menyen (Settings → Joystick → Pointer, 3.1.5), «fast response» i koden og loggen: raskere svar fra musepekeren. Uten Android – testet i PointerMotionTest på ekte
 * joystickbevegelser fra bilen (bil-økten 20. desember 2026).
 *
 * Bilen sender stikkas posisjon bare ~16 ganger i sekundet (hvert 30–60 ms, i snitt 63 ms), og pekeren glatter ut for å ikke
 * skjelve. Det gjorde at prikken i snitt lå ~37 punkter bak stikka. To grep, begge mest når du beveger fort:
 *  1) [predict]: mellom to meldinger fortsetter pekeren i samme retning og fart (høyst [LEAD_MS] fram, og bare like etter en melding).
 *  2) [follow]: utglattingen tilpasses farten – som før når du sikter sakte (rolig og presis), litt mindre når du flytter fort.
 * Av-valget gir nøyaktig det gamle: ingen forutsigelse, samme utglatting.
 */
class PointerMotion(
    private val leadMs: Long = LEAD_MS,
    private val damp: Float = DAMP,
    private val maxPx: Float = MAX_PX,
    /** Hvor mye av den forrige farten som beholdes per melding (resten er den nye) – høyere = jevnere fart. */
    private val keep: Float = KEEP,
) {
    private var lastT = -1L
    private var lastX = 0f
    private var lastY = 0f
    private var vx = 0f
    private var vy = 0f

    /** En ny posisjon fra bilen (skjermpunkter), [t] i ms. */
    fun sample(t: Long, x: Float, y: Float) {
        if (lastT >= 0) {
            val dt = (t - lastT).coerceIn(20L, 200L).toFloat()
            val nx = (x - lastX) / dt; val ny = (y - lastY) / dt
            // Lang pause, eller et hopp (stikka sluppet og fjæret tilbake til midten): ingen fart å bygge på
            if (t - lastT > 200 || abs(x - lastX) + abs(y - lastY) > JUMP_PX) { vx = 0f; vy = 0f }
            else { vx = vx * keep + nx * (1 - keep); vy = vy * keep + ny * (1 - keep) }
        }
        lastT = t; lastX = x; lastY = y
    }

    /** Hvor stikka trolig er nå: siste posisjon pluss bevegelsen siden, høyst [LEAD_MS], og bare like etter en melding. */
    fun predict(now: Long): Pair<Float, Float> {
        val age = now - lastT
        if (lastT < 0 || age <= 0 || age > STALE_MS) return lastX to lastY
        val lead = minOf(age, leadMs).toFloat() * damp
        var dx = vx * lead; var dy = vy * lead
        // Aldri mer enn [maxPx] foran siste kjente posisjon
        val d = kotlin.math.hypot(dx, dy)
        if (d > maxPx) { dx *= maxPx / d; dy *= maxPx / d }
        return lastX + dx to lastY + dy
    }

    /** Beveger forutsigelsen seg ennå? (Da må pekeren tegnes videre selv uten ny melding.) */
    fun moving(now: Long) = lastT >= 0 && now - lastT in 1..STALE_MS && abs(vx) + abs(vy) > 0.02f

    fun reset() { lastT = -1L; vx = 0f; vy = 0f }

    companion object {
        const val LEAD_MS = 60L
        const val STALE_MS = 110L
        const val DAMP = 0.55f   // 3.3.1: 0,7 → 0,55 (eier: «dempes en liten smule til»)
        const val MAX_PX = 45f
        const val KEEP = 0.3f
        /** Hvor mye mindre utglatting når du flytter fort: 3.2.0 ingen (eier: «kan dempes litt til»); 3.1.6 hadde 0,05. */
        const val FOLLOW_GAIN = 0f
        private const val JUMP_PX = 400f

        /**
         * Utglattingen per bilde: [base] (den lærte) når du sikter sakte, opp mot [base] + [gain] når du flytter fort. [speed] i punkter per ms.
         * 3.1.6: høyst den lærte + 0,05 (var opp til 0,9 i 3.1.5 – da slo bilens hakkete 16 meldinger i sekundet rett gjennom, og pekeren «danset som en
         * sprettball» mens den ble beveget, eier 20. desember). 3.2.0 (eier: «kan dempes litt til»): ingen ekstra, forutsigelsen 70 % og høyst 45 punkter; 3.3.1 forutsigelsen 55 %. Opptaket: etterslep 53 → 42 punkter, dansing 21,8 → 18,6 (gammel → ny).
         */
        fun follow(base: Float, speed: Float, gain: Float = FOLLOW_GAIN): Float = base + gain * ((speed - 0.25f) / 1.0f).coerceIn(0f, 1f)

        /**
         * Grensen for når et trykk blir til rulling: 60 % av den lærte (som bygger på hvor mye stikka glipper når du trykker), aldri under
         * 36 punkter. Vanlig glipp i bilen er 4–10 punkter (joystick-læringen desember 2026), så et trykk blir fortsatt ikke rulling.
         */
        fun dragThreshold(learned: Float): Float = maxOf(learned * 0.6f, 36f)
    }
}

package no.carlink

import kotlin.math.min

/**
 * De runde hjørnene på kartsiden og musikksiden, og på hjemmeskjermen i Showroom og «Classic, new menu» (eier, 27. desember 2026, PLAN 2.61). Ett mål for alle,
 * så de ikke kan bli ulike. Målet er på 1920 × 720 og følger skjermens størrelse, ikke tekststørrelsen. Testet i RoundCornersTest.
 */
object RoundCorners {
    const val COLOR = 0xFF0B0B0A.toInt()
    const val RADIUS = 32

    fun scale(w: Int, h: Int) = min(w / 1920f, h / 720f)
    fun radius(w: Int, h: Int) = RADIUS * scale(w, h)
}

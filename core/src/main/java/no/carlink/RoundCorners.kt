package no.carlink

import kotlin.math.min

/**
 * De runde hjørnene på kartsiden og musikksiden. Hjemmeskjermen er firkantet igjen fra 3.15.0 (eier, 28. desember 2026, PLAN 2.61). Målet er på 1920 × 720 og følger skjermens størrelse, ikke tekststørrelsen. Testet i RoundCornersTest.
 */
object RoundCorners {
    const val COLOR = 0xFF0B0B0A.toInt()
    const val RADIUS = 32

    fun scale(w: Int, h: Int) = min(w / 1920f, h / 720f)
}

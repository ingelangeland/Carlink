package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Test

class RoundCornersTest {
    /** Som kartsiden er tegnet og godkjent i bilen. */
    @Test fun theCarScreen() { assertEquals(32, RoundCorners.RADIUS); assertEquals(1f, RoundCorners.scale(1920, 720)); assertEquals(0xFF0B0B0A.toInt(), RoundCorners.COLOR) }
    @Test fun followsTheSmallestSide() { assertEquals(0.5f, RoundCorners.scale(960, 720)); assertEquals(0.5f, RoundCorners.scale(1920, 360)); assertEquals(1.5f, RoundCorners.scale(2880, 1080)) }
}

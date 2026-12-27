package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Test

class RoundCornersTest {
    /** Som kartsiden er tegnet og godkjent i bilen. */
    @Test fun theCarScreen() { assertEquals(32f, RoundCorners.radius(1920, 720)); assertEquals(0xFF0B0B0A.toInt(), RoundCorners.COLOR) }
    @Test fun followsTheSmallestSide() { assertEquals(16f, RoundCorners.radius(960, 720)); assertEquals(16f, RoundCorners.radius(1920, 360)); assertEquals(48f, RoundCorners.radius(2880, 1080)) }
}

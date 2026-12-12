package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Test

class CarViewsTest {
    @Test fun openPictures() {
        assertEquals("open-winter-FB", CarViews.which("carlink-vinter-fordor-bagasje.jpg"))
        assertEquals("open-summer-R", CarViews.which("carlink-sommer-bakdor.jpg"))
        assertEquals("open-winter-FRB", CarViews.which("carlink-vinter-alt.jpg"))
        assertEquals("open-summer-FR", CarViews.which("carlink-sommer-fordor-bakdor.jpg"))
        assertEquals("open-winter-B", CarViews.which("carlink-vinter-bagasje.jpg"))
    }
    @Test fun closedPictures() {
        assertEquals(CarViews.WINTER_FRONT, CarViews.which("carlink-vinter-front.webp"))
        assertEquals(CarViews.SUMMER_REAR, CarViews.which("carlink-sommer-bak.webp"))
        assertEquals(CarViews.REAR, CarViews.which("carlink-bil-bak.png"))
        assertEquals(CarViews.SIDE, CarViews.which("carlink-bil-side.png"))
    }
}

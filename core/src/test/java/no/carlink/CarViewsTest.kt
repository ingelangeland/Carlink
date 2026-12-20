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
    @Test fun rightSidePictures() {
        assertEquals("open-winter-F-right", CarViews.which("carlink-vinter-fordor-hoyre.jpg"))
        assertEquals("open-summer-FB-right", CarViews.which("carlink-sommer-fordor-bagasje-hoyre.jpg"))
        assertEquals("open-summer-FR-right", CarViews.which("carlink-sommer-fordor-bakdor-høyre.jpg"))
        assertEquals("open-winter-FR-right", CarViews.which("carlink-vinter-fordor-bakdor-right.png"))
        assertEquals("open-winter-F", CarViews.which("carlink-vinter-fordor.jpg"))   // uten «hoyre»: som før
        assertEquals("winter, open: front door (right side)", CarViews.label("open-winter-F-right"))
        assertEquals("summer, open: front door + boot", CarViews.label("open-summer-FB"))
    }
    @Test fun topPictures() {
        assertEquals("top-LF-LR-RF-RR-B", CarViews.which("carlink-topp-LF-LR-RF-RR-B.jpg"))
        assertEquals("top-LR-RF", CarViews.which("carlink-topp-LR-RF.jpg"))
        assertEquals("top-LF-RR-B", CarViews.which("carlink-topp-LF-RR-B.jpg"))
        assertEquals(18, CarViews.TOP_CODES.size)
        assertEquals(CarViews.STARTUP, CarViews.which("carlink-oppstart.jpg"))
        assertEquals("from above, open: left rear door + right front door + boot", CarViews.label("top-LR-RF-B"))
    }
    @Test fun closedPictures() {
        assertEquals(CarViews.WINTER_FRONT, CarViews.which("carlink-vinter-front.webp"))
        assertEquals(CarViews.SUMMER_REAR, CarViews.which("carlink-sommer-bak.webp"))
        assertEquals(CarViews.REAR, CarViews.which("carlink-bil-bak.png"))
        assertEquals(CarViews.SIDE, CarViews.which("carlink-bil-side.png"))
    }
}

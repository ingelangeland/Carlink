package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    @Test fun showroomPictures() {
        assertEquals(CarViews.MENU, CarViews.which("carlink-meny.jpg"))
        assertEquals(CarViews.MENU, CarViews.which("carlink-bil-menu.png"))
        assertEquals(CarViews.LOGO, CarViews.which("carlink-logo.png"))
        assertEquals("the car in the menu", CarViews.label(CarViews.MENU))
        assertEquals("the logo", CarViews.label(CarViews.LOGO))
        // Et nytt navn må aldri bli til et av dørbildene – og dørbildene aldri til et av de nye
        val door = listOf("carlink-vinter-front.webp", "carlink-bil-side.png", "carlink-bil-bak.png", "carlink-topp-LF-RR.jpg", "carlink-sommer-alt.jpg", "document.png")
        door.forEach { assertTrue(it, CarViews.which(it) !in listOf(CarViews.MENU, CarViews.LOGO)) }
        assertEquals("menu-car", CarViews.MENU); assertEquals("logo", CarViews.LOGO)   // filnavnene på skjermen: skal aldri skifte
    }
    @Test fun closedPictures() {
        assertEquals(CarViews.WINTER_FRONT, CarViews.which("carlink-vinter-front.webp"))
        assertEquals(CarViews.SUMMER_REAR, CarViews.which("carlink-sommer-bak.webp"))
        assertEquals(CarViews.REAR, CarViews.which("carlink-bil-bak.png"))
        assertEquals(CarViews.SIDE, CarViews.which("carlink-bil-side.png"))
    }
}

package no.carlink

import no.carlink.NavRule.Do
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavRuleTest {
    private fun posted(shown: String?, marks: Boolean = true, key: String = "a", navigation: Boolean = false, ongoing: Boolean = false, content: Boolean = true) =
        NavRule.posted(shown, marks, key, navigation, ongoing, content)

    @Test fun aRouteIsShownAndUpdated() {
        assertEquals(Do.SHOW, posted(null, navigation = true, ongoing = true))
        assertEquals(Do.SHOW, posted("a", navigation = true, ongoing = true))
        assertEquals(Do.SHOW, posted("a", navigation = true))
        assertEquals(Do.SHOW, posted(null, marks = false, ongoing = true))    // som før: Maps uten merket
        assertEquals(Do.SHOW, posted("a", marks = false, ongoing = true))
    }
    @Test fun theSameNotificationBecomesAnOrdinaryOne() {
        assertEquals(Do.END, posted("a"))
        assertEquals(Do.END, posted("a", marks = false))
        assertEquals(Do.END, posted("a", content = false))
    }
    /** Ny rute regnes ut, GPS borte i en tunnel: pågår varselet fortsatt, skal ikke pila blinke bort med en gang. */
    @Test fun inDoubtItWaits() {
        assertEquals(Do.WAIT_NOT_NAVIGATION, posted("a", ongoing = true))
        assertEquals(Do.WAIT_EMPTY, posted("a", navigation = true, ongoing = true, content = false))
        assertEquals(Do.WAIT_EMPTY, posted("a", marks = false, ongoing = true, content = false))
    }
    @Test fun otherNotificationsFromMapsDoNotTouchTheArrow() {
        assertEquals(Do.IGNORE, posted("a", key = "b"))
        assertEquals(Do.IGNORE, posted("a", key = "b", ongoing = true))       // kart lastes ned under kjøring
        assertEquals(Do.IGNORE, posted("a", key = "b", navigation = true, content = false))
        assertEquals(Do.IGNORE, posted(null))
        assertEquals(Do.IGNORE, posted(null, navigation = true, content = false))
    }
    /** Ruten er slutt og pila borte, men Maps oppdaterer det vanlige varselet videre: pila skal ikke komme tilbake. */
    @Test fun theOrdinaryNotificationDoesNotBringTheArrowBack() = assertEquals(Do.IGNORE, posted(null, ongoing = true))

    @Test fun aNewRouteWithAnotherNotificationTakesOver() = assertEquals(Do.SHOW, posted("a", key = "b", navigation = true))

    @Test fun onlyMapsIsStoppedAndOnlyWhileNavigating() {
        assertTrue(NavRule.stopWhenClosed("maps", "maps", true))
        assertFalse(NavRule.stopWhenClosed("maps", "maps", false))
        assertFalse(NavRule.stopWhenClosed("music", "maps", true))
    }
}

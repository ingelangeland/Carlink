package no.carlink

import no.carlink.NavRule.Do
import no.carlink.NavRule.Shown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavRuleTest {
    private val marked = Shown("a", true)
    private val ongoingOnly = Shown("a", false)
    private fun posted(shown: Shown?, key: String = "a", navigation: Boolean = false, ongoing: Boolean = false, content: Boolean = true) =
        NavRule.posted(shown, key, navigation, ongoing, content)

    @Test fun aRouteIsShownAndUpdated() {
        assertEquals(Do.SHOW, posted(null, navigation = true, ongoing = true))
        assertEquals(Do.SHOW, posted(marked, navigation = true, ongoing = true))
        assertEquals(Do.SHOW, posted(null, ongoing = true))              // som før: eldre Maps uten merket
        assertEquals(Do.SHOW, posted(ongoingOnly, ongoing = true))
    }
    @Test fun theSameNotificationBecomesAnOrdinaryOne() {
        assertEquals(Do.END_NOT_NAVIGATION, posted(marked))
        assertEquals(Do.END_NOT_NAVIGATION, posted(ongoingOnly))
        assertEquals(Do.END_NOT_NAVIGATION, posted(marked, ongoing = true))   // går videre i bakgrunnen, men navigerer ikke
        assertEquals(Do.END_NOT_NAVIGATION, posted(marked, content = false))
    }
    @Test fun theSameNotificationWithoutContent() {
        assertEquals(Do.END_EMPTY, posted(marked, navigation = true, content = false))
        assertEquals(Do.END_EMPTY, posted(ongoingOnly, ongoing = true, content = false))
    }
    @Test fun otherNotificationsFromMapsDoNotTouchTheArrow() {
        assertEquals(Do.IGNORE, posted(marked, key = "b"))
        assertEquals(Do.IGNORE, posted(marked, key = "b", ongoing = true))    // kart lastes ned under kjøring
        assertEquals(Do.IGNORE, posted(marked, key = "b", navigation = true, content = false))
        assertEquals(Do.IGNORE, posted(null))
        assertEquals(Do.IGNORE, posted(null, navigation = true, content = false))
    }
    @Test fun aNewRouteWithAnotherNotificationTakesOver() = assertEquals(Do.SHOW, posted(marked, key = "b", navigation = true))

    @Test fun onlyMapsIsStoppedAndOnlyWhileNavigating() {
        assertTrue(NavRule.stopWhenClosed("maps", "maps", true))
        assertFalse(NavRule.stopWhenClosed("maps", "maps", false))
        assertFalse(NavRule.stopWhenClosed("music", "maps", true))
    }
}

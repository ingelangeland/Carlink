package no.carlink

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ButtonRulesTest {
    private val me = "no.carlink.launcher"
    private fun back(front: String?, popup: Boolean = false, atHome: Boolean? = true, on: Boolean = true) =
        ButtonRules.menuIsBack(on, front, me, popup, atHome)

    @Test fun backInOtherApps() { assertTrue(back("com.google.android.apps.maps")); assertTrue(back("com.android.systemui")) }
    @Test fun normalOnTheHomeScreen() = assertFalse(back(me, atHome = true))
    @Test fun backWhenSomethingLiesOverTheHomeScreen() = assertTrue(back(me, atHome = false))
    @Test fun normalWhenTheHomeScreenIsUnknown() = assertFalse(back(me, atHome = null))
    @Test fun normalInTheCarsOwnSystem() {
        assertFalse(back("com.spd.xhsntg")); assertFalse(back("com.spd.screen.saver")); assertFalse(back("com.spd.xhsntg", popup = true))
    }
    @Test fun backClosesCarLinkPopUpsOverTheHomeScreen() = assertTrue(back(me, popup = true, atHome = true))
    @Test fun normalWhenSwitchedOffOrUnknown() { assertFalse(back("com.google.android.apps.maps", on = false)); assertFalse(back(null)) }
}

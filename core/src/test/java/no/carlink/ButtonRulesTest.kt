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

    @Test fun quickSecondPressIsBackToo() {
        assertTrue(ButtonRules.backAgain(10_000, 10_080)); assertTrue(ButtonRules.backAgain(10_000, 10_449))
        assertFalse(ButtonRules.backAgain(10_000, 10_450)); assertFalse(ButtonRules.backAgain(10_000, 60_000))
    }
    @Test fun noBackYetIsNeverBackAgain() { assertFalse(ButtonRules.backAgain(0, 100)); assertFalse(ButtonRules.backAgain(0, 0)) }

    private val long = 1_000_000L
    @Test fun aRealJumpAfterAnArrowIsUndone() = assertTrue(ButtonRules.undoJump(1933, long, long))
    @Test fun leavingWithBackIsNotUndone() = assertFalse(ButtonRules.undoJump(1933, long, 540))     // 20. desember 20:12:13
    @Test fun leavingWithHomeIsNotUndone() = assertFalse(ButtonRules.undoJump(1353, 337, long))      // 22. desember 21:45:10
    @Test fun longAfterTheArrowNothingIsUndone() = assertFalse(ButtonRules.undoJump(3001, long, long))

    @Test fun menuOpensNothingOverTheCamera() {
        val m = MenuInReverse()
        m.press(first = true, reversing = false); assertFalse(m.blocks(false))      // vanlig kjøring
        m.press(true, true); assertTrue(m.blocks(true))                              // ett trykk eller hold i R
        m.press(true, true); assertTrue(m.blocks(false))                             // ute av R før de 450 ms er gått
        m.press(true, false); assertTrue(m.blocks(true))                             // R rett etter trykket
        m.press(true, true); m.press(false, false); assertTrue(m.blocks(false))      // to trykk, det første i R
        m.press(true, false); m.press(false, true); assertTrue(m.blocks(false))      // to trykk, det andre i R
        m.press(true, false); assertFalse(m.blocks(false))                           // neste trykk etterpå virker igjen
    }
}

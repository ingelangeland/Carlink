package no.carlink

import org.junit.Assert.assertEquals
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

    /** Hendelser «ms til bilens tall» (1 trykk, 2 holdes, 0 slipp). Gir hva hvert trykk ble. */
    private fun presses(vararg ev: Pair<Long, Int>): List<String> {
        val p = ButtonPress(); val out = ArrayList<String>()
        for ((t, s) in ev) when (s) {
            1 -> p.press(t); 2 -> if (p.hold(t)) out += "hold"
            else -> when (p.release(t)) { ButtonPress.Up.SHORT -> out += "short"; ButtonPress.Up.HOLD -> out += "hold"; ButtonPress.Up.DONE -> Unit }
        }
        return out
    }

    @Test fun aReleaseWithoutAPressIsNeverAHold() {
        assertEquals(listOf("short", "short"), presses(55_673L to 1, 55_816L to 0, 60_466L to 0))                 // 27. desember 13:01:00
        assertEquals(listOf("short", "short"), presses(100L to 1, 200L to 0, 297_849L to 0))                      // 26. desember 16:58:32
        assertEquals(listOf("short"), presses(500L to 0))                                                          // første melding etter start
        assertEquals("etter et hold", listOf("hold", "short"), presses(100L to 1, 1040L to 2, 1500L to 0, 9000L to 0))
        assertEquals("holdet vekket ikke noe", listOf("hold", "short"), ButtonPress().run {
            press(100); val a = if (hold(1040)) "hold" else ""; forget(); listOf(a, if (release(9000) == ButtonPress.Up.SHORT) "short" else "") })
    }

    @Test fun pressesAndHoldsAreAsBefore() {
        assertEquals(listOf("short", "short"), presses(0L to 1, 84L to 0, 300L to 1, 380L to 0))
        assertEquals("bilens signal gjentas", listOf("hold"), presses(0L to 1, 917L to 2, 1329L to 2, 1466L to 0))
        assertEquals("uten signal", listOf("hold"), presses(0L to 1, 692L to 0)); assertEquals(listOf("short"), presses(0L to 1, 650L to 0))
        assertEquals("trykket mangler, holdet er meldt", listOf("hold"), presses(900L to 2, 1300L to 2, 1500L to 0))
        assertEquals("slippet mangler", listOf("short"), presses(0L to 1, 60_000L to 1, 60_080L to 0))
        val p = ButtonPress(); p.press(1000); p.release(1692); assertEquals(692L, p.heldMs); p.release(9000); assertEquals(0L, p.heldMs)
    }

    @Test fun menuIsTheCarsInTheLexusSystem() {
        fun cars(front: String?, over: Boolean = false) = ButtonRules.menuIsCars(front, "com.spd.xhsntg", over)
        assertTrue(cars("com.spd.xhsntg")); assertFalse("samtale eller varsel over", cars("com.spd.xhsntg", over = true))
        for (other in listOf(me, "com.google.android.apps.maps", "com.spd.screen.saver", "com.spd.home", null)) assertFalse("$other", cars(other))
    }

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

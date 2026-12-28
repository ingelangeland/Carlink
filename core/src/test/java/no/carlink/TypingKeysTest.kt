package no.carlink

import android.view.KeyEvent
import org.junit.Assert.*
import org.junit.Test

class TypingKeysTest {
    private val car = listOf(KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)

    /** 0xb1 er feltet i YouTube Music i opptaket 28. desember. */
    @Test fun theCarsKeysAreStoppedInATextField() {
        for (k in car) { assertTrue(TypingKeys.stop(k, true, 0xb1)); assertTrue("before the keyboard is up", TypingKeys.stop(k, false, 0xb1)); assertTrue(TypingKeys.stop(k, true, 0)) }
    }
    @Test fun nothingIsStoppedOutsideATextField() { for (k in 0..285) assertFalse(TypingKeys.stop(k, false, 0)) }
    @Test fun allOtherKeysGoOn() { for (k in (0..285) - car.toSet()) assertFalse("$k", TypingKeys.stop(k, true, 1)) }

    /** Tastaturet spør regelen både ved ned og opp, og lar resten gå til Android (Tilbake lukker tastaturet der). */
    @Test fun theKeyboardAsks() {
        val root = generateSequence(java.io.File("").absoluteFile) { it.parentFile }.first { java.io.File(it, "launcher/src/main").isDirectory }
        val s = java.io.File(root, "launcher/src/main/java/no/carlink/CarLinkKeyboard.kt").readText()
        assertTrue("carKey(keyCode, event) || super.onKeyDown(keyCode, event)" in s); assertTrue("carKey(keyCode, event) || super.onKeyUp(keyCode, event)" in s)
    }
}

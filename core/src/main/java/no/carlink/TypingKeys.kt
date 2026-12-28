package no.carlink

import android.view.KeyEvent

/**
 * Bilen sender Tab og Enter hele tiden mens stikka brukes. De nådde appen mens du skrev: markeringen hoppet ut av søkefeltet og tastaturet
 * lukkes, eller Enter kom på mikrofonen (opptak 28. desember 16:27). Tastaturet får tastene før appen og kaster dem.
 */
object TypingKeys {
    private val car = setOf(KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)

    /** Fra feltet er valgt, også før tastaturet er kommet opp. Tilbake, Hjem og medietaster kastes aldri, og utenfor tekstfelt er alt som før. */
    fun stop(code: Int, keyboardUp: Boolean, inputType: Int) = code in car && (keyboardUp || inputType != 0)
}

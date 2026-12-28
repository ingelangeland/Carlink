package no.carlink

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout

/** Sharing: hva bilen får fra telefonen, og lyden på bilskjermen. */
class SharingPage(act: PhoneActivity) : Page(act) {
    override val sky = Accent.TURQUOISE
    private val calls: SwitchRow
    private val sound: LitButton
    private val switches = ArrayList<SwitchRow>()
    private var accent = Accent.TURQUOISE

    init {
        heading("Sharing", "What the car gets from the phone")
        view.addView(switch("Music", "What’s playing, cover, buttons and sound", "shareMusic", true) { on ->
            Hub.shareMusic.value = on
            AppLog.i("music", if (on) "sharing the phone's music with the car" else "not sharing the phone's music with the car")
        })
        calls = SwitchRow(act, "Calls and messages", SHORT, PhoneShare.on(act)) { act.shareCalls(it) }.also { switches += it }
        moreButton(calls)
        view.addView(calls)
        view.addView(act.sub("Calls and messages can only be turned on while connected."), lp(top = 8))
        view.title("Sound on the car screen", top = 22)
        sound = LitButton(act, PLAY, accent) { act.toggleSound() }
        view.addView(sound, lp(top = 12))
        view.addView(act.sub("Over Wi-Fi. Android asks for permission each time."), lp(top = 9, bottom = 2))
        view.addView(switch("Mute the phone", "While the sound plays in the car", "mute", true))
        view.addView(switch("Remind me at start-up", "A notification you tap to start the sound", "audioReminder", false))
        refresh()
    }

    private fun switch(name: String, sub: String, key: String, start: Boolean, more: (Boolean) -> Unit = {}) =
        SwitchRow(act, name, sub, act.prefs().getBoolean(key, start)) { on -> act.prefs().edit().putBoolean(key, on).apply(); more(on) }.also { switches += it }

    /** «i» ved navnet: viser hele forklaringen under. Egen trykkflate, så bryteren ikke slås av når du bare vil lese. */
    private fun moreButton(row: SwitchRow) {
        val i = InfoDot(act)
        i.setOnClickListener { i.open = !i.open; row.say(if (i.open) LONG else SHORT) }
        row.words.removeView(row.title)
        row.words.addView(LinearLayout(act).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(row.title, LinearLayout.LayoutParams(WRAP, WRAP)); addView(i, LinearLayout.LayoutParams(24.dp, 24.dp).apply { marginStart = 12.dp })
        }, 0)
        // Navnet kan ta all plass utenom «i». Selve merket er 24 dp, men trykkes på 48 dp
        row.words.addOnLayoutChangeListener { _, l, _, r, _, ol, _, or, _ -> if (r - l != or - ol) row.title.maxWidth = r - l - 36.dp }
        row.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val b = android.graphics.Rect(0, 0, i.width, i.height); row.offsetDescendantRectToMyCoords(i, b); b.inset(-12.dp, -12.dp)
            row.touchDelegate = android.view.TouchDelegate(b, i)
        }
    }

    override fun refresh() {
        calls.set(PhoneShare.on(act))
        val on = Hub.audioStreaming.value
        sound.put(if (on) STOP else PLAY); sound.tint(if (on) Ink.ORANGE else accent)
    }
    override fun tint(accent: Int) { this.accent = accent; switches.forEach { it.tint(accent) }; refresh() }

    private companion object {
        const val PLAY = "Play sound on the car screen"; const val STOP = "Stop sound on the car screen"
        const val SHORT = "Calls, contacts, messages and calendar"
        const val LONG = "Who is calling, answer and hang up, contacts, favourites, recent calls, messages (also from chat apps), appointments and your shift. Kept encrypted, and only on this car screen."
    }
}

/** Den lille «i»-en. */
class InfoDot(ctx: Context) : androidx.appcompat.widget.AppCompatTextView(ctx) {
    var open = false
        set(v) { field = v; contentDescription = if (v) "Less about calls and messages" else "More about calls and messages" }
    private val dot = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0x1CFFFFFF }
    init {
        open = false; text = "i"; typeface = Ink.narrow; setTextColor(0xFFD5DAE1.toInt()); gravity = Gravity.CENTER; includeFontPadding = false
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 14f); press(12.dp.toFloat())
    }
    override fun onDraw(c: android.graphics.Canvas) { c.drawCircle(width / 2f, height / 2f, 12 * Ui.density, dot); super.onDraw(c) }
    override fun getAccessibilityClassName(): CharSequence = android.widget.Button::class.java.name
}

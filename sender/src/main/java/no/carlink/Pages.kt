package no.carlink

import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/** Det sidene trenger fra appen. Selve handlingene (spørsmål til Android, tjenesten) ligger i [SenderActivity]. */
abstract class PhoneActivity : AppCompatActivity() {
    /** Det som mangler i oppsettet, det viktigste først. Tom = alt er klart. */
    abstract val missing: List<Missing>
    /** De parede enhetene. Tom når Bluetooth er av eller ikke tillatt. */
    abstract val devices: List<PhoneAppRules.Device>
    /** Skjermens Bluetooth slik valget står nå (null = ingen). */
    abstract val car: PhoneAppRules.Device?
    abstract fun pickCar(d: PhoneAppRules.Device?)
    /** «Direct Wi-Fi from the phone» slik bryteren står. Lagres først når du trykker Connect. */
    abstract var direct: Boolean
    abstract fun connect()
    abstract fun disconnect()
    abstract fun update()
    abstract fun checkForUpdates()
    abstract fun toggleSound()
    abstract fun shareCalls(on: Boolean)
    abstract fun automatic(on: Boolean)
    abstract fun open(sub: Sub?)
    abstract fun changed()

    fun chosen(): Set<String> = BtTrigger.triggers(this)
    fun startsItself() = prefs().getBoolean("auto", false) && chosen().isNotEmpty()
    fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}

/** En side i telefonappen. Den lages første gang den vises, og [refresh] viser det som gjelder nå. */
abstract class Page(protected val act: PhoneActivity) {
    val view = Lane(act).apply { setPadding(20.dp, 10.dp, 20.dp, 18.dp) }
    /** Fargen på himmelen bak siden. */
    abstract val sky: Int
    open fun refresh() {}
    /** Ny farge fra coveret. */
    open fun tint(accent: Int) {}
    open fun typing(on: Boolean) {}

    protected fun heading(name: String, sub: String) = view.run { addView(act.h1(name), lp(top = 6)); addView(act.sub(sub), lp(top = 4, bottom = 8)) }
    protected fun LinearLayout.title(text: String, sub: String? = null, top: Int = 0) { addView(act.h2(text), lp(top = top)); if (sub != null) addView(act.sub(sub), lp(top = 3)) }
}

/** Undersidene i Settings. */
enum class Sub(val label: String, val icon: Glyph, val color: Int) {
    PERMISSIONS("Permissions", Glyph.SHIELD, Ink.GREEN), START("Automatic start", Glyph.BOLT, Ink.YELLOW),
    HOTSPOT("Faster hotspot", Glyph.WIFI, Ink.ORANGE), CONNECTION("Connection", Glyph.BLUETOOTH, Ink.BLUE), UPDATES("Updates", Glyph.DOWN, Ink.LILAC);
    /** Himmelen på siden: tegningen bruker blått på Updates, og lilla bare på kula. */
    val sky get() = if (this == UPDATES) Ink.BLUE else color
}

/** Noe som mangler i oppsettet: hva, hvorfor, og hva knappen gjør. */
class Missing(val sub: Need, val go: () -> Unit)
enum class Need(val row: String, val title: String, val why: String) {
    BASIC("Location, Bluetooth and notifications", "CarLink needs a few permissions", "The car can't connect without them."),
    NOTIF("Music and navigation", "Allow access to music and navigation", "The car can't show music or the next turn yet."),
    BATTERY("Running in the background", "Allow CarLink to run in the background", "The phone may stop CarLink while you drive."),
    PLACE("Location all the time", "Allow location all the time", "For the map when CarLink starts by itself.")
}

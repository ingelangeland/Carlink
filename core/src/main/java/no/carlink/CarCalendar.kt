package no.carlink

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Meldingene om kalenderen, telefon → skjerm (3.13.0). En eldre app overser dem, og sender dem ikke.
 *  cal    {access:false}                                      – telefonen har ikke lov til å lese kalenderen
 *         {access:true, a, z, e:[{ti, pl, b, f} | {ti, pl, d, u}]}  – avtaler for dagene a til og med z: fra–til i ms, eller første og siste dag
 *  shift  {set:true, on, off, start} | {set:false}            – turnusen, eller at den ikke er satt på telefonen
 */
object CalendarMessages {
    private const val TITLE = 200
    private const val PLACE = 100

    fun appointments(a: Appointments): JSONObject = JSONObject().put("t", "cal").put("access", a.access).apply {
        if (!a.access) return@apply
        put("a", a.first); put("z", a.last)
        put("e", JSONArray().apply { a.list.forEach { e ->
            put(JSONObject().put("ti", e.title.take(TITLE)).put("pl", e.place.take(PLACE)).apply { if (e.allDay) put("d", e.from).put("u", e.to) else put("b", e.from).put("f", e.to) })
        } })
    }

    fun appointments(o: JSONObject): Appointments? {
        if (!o.has("access")) return null
        if (!o.optBoolean("access")) return Appointments(0, -1, emptyList(), access = false)
        if (!o.has("a") || !o.has("z")) return null
        val e = o.optJSONArray("e") ?: return null
        val list = (0 until e.length()).mapNotNull { i ->
            val x = e.optJSONObject(i) ?: return@mapNotNull null
            val whole = x.has("d")
            val from = x.optLong(if (whole) "d" else "b", Long.MIN_VALUE)
            if (from == Long.MIN_VALUE) return@mapNotNull null
            Appointment(x.optString("ti"), x.optString("pl"), from, maxOf(from, x.optLong(if (whole) "u" else "f", from)), whole)
        }
        return Appointments(o.optInt("a"), o.optInt("z"), list)
    }

    fun shift(r: Rotation?): JSONObject = JSONObject().put("t", "shift").put("set", r != null).apply {
        if (r != null) put("on", r.on).put("off", r.off).put("start", r.text().substringAfterLast(','))
    }
    /** Leses til det som huskes: teksten til turnusen, "" når den ikke er satt, og null når meldingen ikke kan leses (da beholdes den gamle). */
    fun shift(o: JSONObject): String? = when {
        !o.has("set") -> null
        !o.optBoolean("set") -> ""
        else -> Rotation.of(o.optInt("on"), o.optInt("off"), o.optString("start"))?.text()
    }
}

/**
 * Bilskjermen: det kalenderen viser. Avtalene ligger bare i minnet, og er borte når telefonen er frakoblet. Turnusen huskes på skjermen, i en egen fil
 * så den aldri kommer med i en rapport. Loggen har bare antall.
 */
object CarCalendar {
    /** [known] = telefonen har sagt noe om turnusen. [rotation] = null: den er ikke satt der. */
    data class Shift(val known: Boolean, val rotation: Rotation?)

    val appointments = MutableStateFlow<Appointments?>(null)
    /** null til kalenderen åpnes, eller telefonen sender turnusen. */
    val shift = MutableStateFlow<Shift?>(null)

    private fun file(ctx: Context) = ctx.getSharedPreferences("calendar", Context.MODE_PRIVATE)
    private fun read(text: String?) = Shift(text != null, Rotation.read(text))

    /** Hent det som huskes (når kalenderen åpnes, ikke ved oppstart). */
    fun load(ctx: Context) { if (shift.value == null) shift.value = read(file(ctx).getString("shift", null)) }

    fun received(ctx: Context, o: JSONObject) {
        when (o.optString("t")) {
            "cal" -> {
                val a = CalendarMessages.appointments(o) ?: return
                appointments.value = a
                AppLog.i("calendar", if (a.access) "${a.list.size} appointments from the phone" else "the phone may not read its calendar")
            }
            "shift" -> {
                val text = CalendarMessages.shift(o)
                if (text == null) { AppLog.w("calendar", "rotation from the phone could not be read – keeping the last one"); return }
                if (text != file(ctx).getString("shift", null)) file(ctx).edit().putString("shift", text).apply()
                shift.value = read(text)
                AppLog.i("calendar", if (text.isEmpty()) "the rotation is not set on the phone" else "rotation received")
            }
        }
    }

    fun disconnected() { appointments.value = null }
}

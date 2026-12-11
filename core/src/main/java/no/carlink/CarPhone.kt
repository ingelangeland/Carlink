package no.carlink

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

/** Bilskjermen: samtaler og SMS fra telefonen. Ligger bare i minnet – borte når bilen slås av. */
object CarPhone {
    /** [startedAt] = da samtalen startet, på skjermens egen klokke (elapsedRealtime), 0 = vet ikke. */
    data class Call(val state: String, val name: String, val number: String = "", val kind: String = "", val photo: String = "",
                    val last: String = "", val startedAt: Long = 0L)
    data class Sms(val id: String, val from: String, val text: String, val at: Long)
    data class Person(val name: String, val number: String, val kind: String, val at: Long)
    data class Book(val fav: List<Person>, val recent: List<Person>, val permitted: Boolean)

    /** Har telefonen godkjent denne skjermen? */
    val allowed = MutableStateFlow(false)
    val call = MutableStateFlow<Call?>(null)
    val sms = MutableStateFlow<List<Sms>>(emptyList())
    val unread = MutableStateFlow(0)
    val book = MutableStateFlow<Book?>(null)

    fun smsOn(ctx: Context) = ctx.prefs().getBoolean("phoneUiSms", true)
    fun phoneOn(ctx: Context) = ctx.prefs().getBoolean("phoneUiCalls", true)
    fun windowOn(ctx: Context) = ctx.prefs().getBoolean("phoneUiWindow", true)
    fun stayOn(ctx: Context) = ctx.prefs().getBoolean("phoneUiStay", true)
    /** Telefonmenyen på hele skjermen i stedet for som popup. */
    fun fullOn(ctx: Context) = ctx.prefs().getBoolean("phoneUiFull", false)

    /** Skjermens hemmelige nøkkel, som telefonen kjenner den igjen på. */
    fun key(ctx: Context): String = ctx.prefs().getString("screenKey", null)
        ?: java.util.UUID.randomUUID().toString().also { ctx.prefs().edit().putString("screenKey", it).apply() }

    fun received(ctx: Context, o: JSONObject) {
        when (o.optString("t")) {
            "phone" -> { allowed.value = o.optBoolean("on"); AppLog.i("phone", if (allowed.value) "calls and messages from the phone: on" else "calls and messages from the phone: not allowed on the phone") }
            "callinfo" -> call.value = o.optString("state").takeIf { it == "ring" || it == "active" }?.let { st ->
                val secs = o.optLong("secs", -1)
                val start = if (secs >= 0) android.os.SystemClock.elapsedRealtime() - secs * 1000 else 0L
                // Samme samtale: hold på klokka, så den ikke hopper når mer info kommer
                val old = call.value?.startedAt ?: 0L
                Call(st, o.optString("name"), o.optString("num"), o.optString("kind"), o.optString("photo"), o.optString("last"),
                    if (old > 0 && start > 0 && Math.abs(old - start) < 3000) old else start)
            }
            "sms" -> {
                val m = Sms(o.optString("id"), o.optString("from"), o.optString("text"), o.optLong("at"))
                if (!smsOn(ctx) || sms.value.any { it.id == m.id }) return
                sms.value = (sms.value + m).sortedByDescending { it.at }.take(30)
                unread.value++
                AppLog.i("phone", "message received (${sms.value.size} in the list)")
            }
            "book" -> {
                fun list(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { p ->
                    Person(p.optString("n"), p.optString("p"), p.optString("k"), p.optLong("at")) } } }.orEmpty()
                book.value = Book(list("fav"), list("recent"), o.optBoolean("perm"))
            }
        }
    }

    fun send(what: String, number: String? = null) =
        Hub.send(JSONObject().put("t", "callcmd").put("do", what).apply { number?.let { put("number", it) } })

    /** Forbindelsen er brutt: samtalen og nummerlista gjelder ikke lenger. Meldingene beholdes til bilen slås av. */
    fun disconnected() { allowed.value = false; call.value = null; book.value = null }
    fun forget() { disconnected(); sms.value = emptyList(); unread.value = 0 }
}

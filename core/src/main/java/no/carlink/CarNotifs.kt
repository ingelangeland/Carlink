package no.carlink

import android.content.Context
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

/**
 * Bilskjermen: notifikasjoner fra telefonen som ikke er meldinger (stories, likes, e-post, kalender, apper …) – eier, 13. desember.
 * Meldingene (SMS og chat) ligger i [CarPhone]. Bare i minnet; innholdet skrives aldri i loggen.
 */
object CarNotifs {
    /** [conv] = samtalen når kortet gjelder en melding (tom = vanlig notifikasjon), [more] = andre meldinger som kom samtidig (se [MsgCard]). */
    data class Notif(val id: String, val pkg: String, val app: String, val title: String, val text: String, val at: Long,
                     val conv: String = "", val more: Int = 0)

    val list = MutableStateFlow<List<Notif>>(emptyList())
    /** Uleste (merket på klokkeknappen). */
    val unread = MutableStateFlow(0)
    /** Nye notifikasjoner som skal dukke opp som et kort. */
    val incoming = MutableSharedFlow<Notif>(extraBufferCapacity = 4)
    private const val KEEP = 60

    /** Klokkeknappen på hjemskjermen (Settings → Phone). */
    fun on(ctx: Context) = ctx.prefs().getBoolean("notifShow", true)
    /** Kortet som dukker opp når en ny kommer. */
    fun popupOn(ctx: Context) = ctx.prefs().getBoolean("notifPopup", true)
    /** Apper du har skjult (vises aldri). */
    fun hidden(ctx: Context): Set<String> = ctx.prefs().getStringSet("notifHidden", emptySet()).orEmpty()

    fun hide(ctx: Context, pkg: String) {
        ctx.prefs().edit().putStringSet("notifHidden", hidden(ctx) + pkg).apply()
        list.value = list.value.filter { it.pkg != pkg }
        AppLog.i("phone", "notifications from $pkg hidden")
    }

    fun showAll(ctx: Context) { ctx.prefs().edit().remove("notifHidden").apply() }

    fun received(ctx: Context, o: JSONObject) {
        when (o.optString("t")) {
            "notif" -> {
                val n = Notif(o.optString("id"), o.optString("p"), o.optString("a"), o.optString("ti"), o.optString("x"), o.optLong("at"))
                if (n.id.isBlank() || n.pkg in hidden(ctx)) return
                val old = list.value.firstOrNull { it.id == n.id }
                // Samme varsel oppdatert uten ny tekst: bare bytt, ikke vis det på nytt
                val fresh = old == null || old.title != n.title || old.text != n.text
                list.value = (listOf(n) + list.value.filter { it.id != n.id }).sortedByDescending { it.at }.take(KEEP)
                if (fresh) { unread.value = unread.value + 1; incoming.tryEmit(n) }
            }
            "notif_rm" -> list.value = list.value.filter { it.id != o.optString("id") }
        }
    }

    fun readAll() { unread.value = 0 }
    fun dismiss(id: String) { list.value = list.value.filter { it.id != id } }
    fun clear() { list.value = emptyList(); unread.value = 0 }
}

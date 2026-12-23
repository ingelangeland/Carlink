package no.carlink

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Bilskjermen: samtaler, kontakter og meldinger fra telefonen. Lagres kryptert på skjermen ([PhoneCache]) med en nøkkel som
 * bare telefonen har, så alt er klart med en gang telefonen kobler til; telefonen sender bare det som er nytt (eier, 12. desember).
 * Navn, numre og meldinger skrives aldri i loggen.
 */
object CarPhone {
    /** [startedAt] = da samtalen startet, på skjermens egen klokke (elapsedRealtime), 0 = vet ikke. */
    data class Call(val state: String, val name: String, val number: String = "", val kind: String = "", val photo: String = "",
                    val last: String = "", val startedAt: Long = 0L)
    /** [kind] = missed/out/in (siste samtaler). [type] = Mobile, Home, Work … (tom = ukjent). */
    data class Person(val name: String, val number: String, val kind: String, val at: Long, val type: String = "")
    data class Book(val fav: List<Person>, val recent: List<Person>, val contacts: List<Person>, val permitted: Boolean)
    /** En melding. [conv] samler en samtale («sms:<nummer>» eller «<app>:<navn>»). [app] = «SMS», «WhatsApp» … [me] = sendt av deg. */
    data class Msg(val id: String, val conv: String, val title: String, val from: String, val text: String, val at: Long,
                   val me: Boolean, val app: String, val number: String = "")
    /** En samtale i meldingslista: siste melding først. */
    data class Conv(val key: String, val title: String, val app: String, val number: String, val last: Msg, val unread: Boolean)

    /** Har telefonen godkjent denne skjermen? */
    val allowed = MutableStateFlow(false)
    val call = MutableStateFlow<Call?>(null)
    val msgs = MutableStateFlow<List<Msg>>(emptyList())
    /** Samtaler med nye meldinger (siden meldingene sist ble åpnet). */
    val unreadConvs = MutableStateFlow<Set<String>>(emptySet())
    /** Antall samtaler med nye meldinger (merket på meldingsknappen). */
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

    // ---- Lagring

    /** Nøkkelen til det som er lagret (fra telefonen, bare i minnet). */
    @Volatile private var cacheKey: String? = null
    @Volatile private var contactsHash = ""
    @Volatile private var smsMax = 0L
    private var app: Context? = null
    private val io by lazy { Handler(HandlerThread("phone-cache").apply { start() }.looper) }
    private const val KEEP = 2000
    private val saver = Runnable { save() }

    private fun saveSoon() { if (cacheKey != null) { io.removeCallbacks(saver); io.postDelayed(saver, 3000) } }

    private fun save() {
        val k = cacheKey ?: return; val ctx = app ?: return
        val o = synchronized(this) { snapshot() }
        PhoneCache.save(ctx, k, o.toString())
    }

    private fun snapshot(): JSONObject {
        val b = book.value
        val o = JSONObject().put("ch", contactsHash).put("smsMax", smsMax).put("msgs", JSONArray().apply { msgs.value.forEach { put(json(it)) } })
        if (b != null) o.put("fav", people(b.fav)).put("recent", people(b.recent)).put("contacts", people(b.contacts)).put("perm", b.permitted)
        return o
    }

    private fun restore(ctx: Context, k: String) {
        val text = PhoneCache.load(ctx, k) ?: run { if (PhoneCache.exists(ctx)) AppLog.i("phone", "saved contacts and messages are from another phone – starting over"); return }
        // Lest og pakket ut her i bakgrunnen, men lagt inn under samme lås som meldingene fra telefonen, så en melding som kommer
        // samtidig ikke blir overskrevet (kodegjennomgang 13. desember)
        runCatching {
            val o = JSONObject(text)
            val saved = msgList(o.optJSONArray("msgs"))
            synchronized(this) {
                smsMax = maxOf(smsMax, o.optLong("smsMax"))
                // Har telefonen alt sendt nyere lister, beholdes de
                if (book.value == null) {
                    contactsHash = o.optString("ch")
                    if (o.has("fav")) book.value = Book(list(o, "fav"), list(o, "recent"), list(o, "contacts"), o.optBoolean("perm"))
                }
                msgs.value = merge(msgs.value, saved)
            }
            AppLog.i("phone", "saved lists loaded: ${book.value?.contacts?.size ?: 0} contacts, ${msgs.value.size} messages")
        }.onFailure { AppLog.w("phone", "saved lists unreadable: ${it.javaClass.simpleName}") }
    }

    /** Be telefonen om listene – bare det som er nytt siden sist. */
    fun requestBook() = Hub.send(JSONObject().put("t", "callcmd").put("do", "book").put("ch", contactsHash).put("sms", smsMax))

    // ---- Fra telefonen

    private fun person(p: JSONObject) = Person(p.optString("n"), p.optString("p"), p.optString("k"), p.optLong("at"), p.optString("ty"))
    private fun list(o: JSONObject, k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { person(a.getJSONObject(it)) } }.orEmpty()
    private fun people(l: List<Person>) = JSONArray().apply { l.forEach { put(JSONObject().put("n", it.name).put("p", it.number).put("k", it.kind).put("at", it.at).put("ty", it.type)) } }
    private fun json(m: Msg) = JSONObject().put("id", m.id).put("c", m.conv).put("ti", m.title).put("f", m.from).put("x", m.text).put("at", m.at)
        .put("me", m.me).put("a", m.app).put("p", m.number)
    private fun msgList(a: JSONArray?) = a?.let { (0 until it.length()).map { i -> it.getJSONObject(i).let { m ->
        Msg(m.optString("id"), m.optString("c"), m.optString("ti"), m.optString("f"), m.optString("x"), m.optLong("at"), m.optBoolean("me"), m.optString("a", "SMS"), m.optString("p"))
    } } }.orEmpty()
    /** Messenger har egen fane i meldingene (eier, 19. desember). */
    const val MESSENGER = "com.facebook.orca"
    fun isMessenger(conv: String) = conv.startsWith("$MESSENGER:")
    /** Bare SMS og Messenger er meldinger; alt annet fra andre apper er notifikasjoner (eier, 19. desember). */
    private fun kept(m: Msg) = m.app == "SMS" || m.conv.startsWith("sms:") || isMessenger(m.conv)
    private fun merge(old: List<Msg>, new: List<Msg>): List<Msg> {
        if (new.isEmpty()) return old.filter(::kept)
        val ids = HashSet<String>(); val out = ArrayList<Msg>(old.size + new.size)
        for (m in new + old) if (kept(m) && ids.add(m.id)) out += m
        return out.sortedByDescending { it.at }.take(KEEP)
    }

    /** Da telefonen koblet til (skjermens teller, som ikke hopper når klokka stilles). -1 = ikke tilkoblet. */
    @Volatile private var linkedUp = -1L
    /** Samme tidspunkt på telefonens klokke, som meldingene er stemplet med. 0 = vet ikke. */
    private fun linkedAt(): Long {
        if (linkedUp < 0) return 0
        val now = ClockSync.phoneNow() ?: System.currentTimeMillis().takeIf { !ClockSync.clockWrong(it) } ?: return 0
        return now - (android.os.SystemClock.elapsedRealtime() - linkedUp)
    }

    private fun arrived(ctx: Context, new: List<Msg>) {
        val before = msgs.value.mapTo(HashSet()) { it.id }
        val fresh = new.filter { it.id !in before && !it.me && kept(it) }
        msgs.value = merge(msgs.value, new)
        if (fresh.isNotEmpty() && smsOn(ctx)) {
            unreadConvs.value = unreadConvs.value + fresh.map { it.conv }; unread.value = unreadConvs.value.size
            AppLog.i("phone", "message received (${fresh.size} new, ${fresh.map { it.app }.distinct().joinToString()})")
            val card = MsgCard.of(fresh, linkedAt())
            if (card != null) CarNotifs.incoming.tryEmit(card) else AppLog.i("phone", "no message card: older than this connection, or empty")
        }
    }

    fun received(ctx: Context, o: JSONObject) = synchronized(this) { receivedLocked(ctx, o) }

    private fun receivedLocked(ctx: Context, o: JSONObject) {
        app = ctx.applicationContext
        when (o.optString("t")) {
            "phone" -> {
                allowed.value = o.optBoolean("on")
                linkedUp = if (allowed.value) android.os.SystemClock.elapsedRealtime() else -1
                AppLog.i("phone", if (allowed.value) "calls and messages from the phone: on" else "calls and messages from the phone: not allowed on the phone")
                val k = o.optString("ck")
                if (allowed.value && k.isNotBlank() && k != cacheKey) io.post { cacheKey = k; restore(ctx.applicationContext, k); requestBook() }
                else if (allowed.value) requestBook()
            }
            "callinfo" -> call.value = o.optString("state").takeIf { it == "ring" || it == "active" }?.let { st ->
                val secs = o.optLong("secs", -1)
                val start = if (secs >= 0) android.os.SystemClock.elapsedRealtime() - secs * 1000 else 0L
                // Samme samtale: hold på klokka, så den ikke hopper når mer info kommer
                val old = call.value?.startedAt ?: 0L
                Call(st, o.optString("name"), o.optString("num"), o.optString("kind"), o.optString("photo"), o.optString("last"),
                    if (old > 0 && start > 0 && Math.abs(old - start) < 3000) old else start)
            }
            // Eldre telefonapp: én SMS om gangen, uten nummer
            "sms" -> { val from = o.optString("from"); arrived(ctx, listOf(Msg(o.optString("id"), "sms:$from", from, from, o.optString("text"), o.optLong("at"), false, "SMS"))) }
            "msgs" -> {
                val l = msgList(o.optJSONArray("m"))
                smsMax = maxOf(smsMax, o.optLong("smsMax"))
                if (o.optBoolean("live")) arrived(ctx, l) else msgs.value = merge(msgs.value, l)
                saveSoon()
            }
            "book" -> {
                val old = book.value
                val contacts = if (o.has("contacts")) { contactsHash = o.optString("ch"); list(o, "contacts") } else old?.contacts.orEmpty()
                book.value = Book(list(o, "fav"), list(o, "recent"), contacts, o.optBoolean("perm"))
                if (o.has("contacts")) AppLog.i("phone", "contacts from the phone: ${contacts.size}")
                saveSoon()
            }
        }
    }

    /** Meldingene er åpnet: ingen er nye lenger. */
    fun readAll() { unreadConvs.value = emptySet(); unread.value = 0 }

    /** Samtalene i meldingslista, nyeste først. */
    fun convs(): List<Conv> = msgs.value.groupBy { it.conv }.map { (k, l) ->
        val last = l.maxByOrNull { it.at }!!
        Conv(k, l.firstOrNull { !it.me }?.title?.ifBlank { null } ?: last.title, last.app, l.firstOrNull { it.number.isNotBlank() }?.number.orEmpty(), last, k in unreadConvs.value)
    }.sortedByDescending { it.last.at }

    /** [typed] = nummer tastet inn på tastaturet (ikke fra telefonens lister). */
    fun send(what: String, number: String? = null, typed: Boolean = false) =
        Hub.send(JSONObject().put("t", "callcmd").put("do", what).apply { number?.let { put("number", it) }; if (typed) put("typed", true) })

    /** Forbindelsen er brutt: samtalen gjelder ikke lenger. Listene beholdes til bilen slås av. */
    fun disconnected() { allowed.value = false; linkedUp = -1; call.value = null }

    /** Bilen slås av: alt bort fra minnet (det lagrede kan bare leses når telefonen kobler til igjen). */
    fun forget() {
        disconnected(); msgs.value = emptyList(); readAll(); book.value = null
        cacheKey = null; contactsHash = ""; smsMax = 0L
    }

    /** Slett alt som er lagret på skjermen (Settings → Phone). */
    fun clearSaved(ctx: Context) {
        io.removeCallbacks(saver); PhoneCache.clear(ctx)
        msgs.value = emptyList(); readAll(); book.value = null; contactsHash = ""; smsMax = 0L
        if (allowed.value) requestBook()
    }
}

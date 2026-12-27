package no.carlink

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Telephony
import android.service.notification.StatusBarNotification
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject

/**
 * Telefonen: samtaler og SMS til bilskjermen. Av til du slår det på i CarLink Sender, og da virker det bare med den
 * skjermen som var tilkoblet da (skjermen har en hemmelig nøkkel) – andre på samme nett får ingenting.
 * Navn, numre og meldinger skrives aldri i loggen.
 */
@SuppressLint("MissingPermission")
object PhoneShare {
    private val STORY = Regex("stor|histor", RegexOption.IGNORE_CASE)
    val perms = arrayOf(Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_SMS, Manifest.permission.READ_CALENDAR)

    fun on(ctx: Context) = ctx.prefs().getBoolean("phoneShare", false)

    /** Nøkkelen til skjermen som er tilkoblet nå (tom = ingen). */
    @Volatile var peerKey = ""; private set
    /** Er skjermen som er tilkoblet nå, den du har godkjent? */
    @Volatile private var trusted = false

    /** Slå på for skjermen som er tilkoblet nå. Gir false hvis ingen (ny nok) skjerm er tilkoblet. */
    fun allow(ctx: Context): Boolean {
        if (peerKey.isBlank()) return false
        // En ny skjerm får en ny nøkkel til det den lagrer
        if (peerKey != ctx.prefs().getString("phoneShareKey", null)) ctx.prefs().edit().remove("phoneCacheKey").apply()
        ctx.prefs().edit().putBoolean("phoneShare", true).putString("phoneShareKey", peerKey).apply()
        AppLog.i("phone", "calls and messages allowed on the connected screen")
        check(ctx)
        return true
    }

    fun disallow(ctx: Context) {
        // Turnusen huskes på skjermen: be den glemme den
        if (trusted) Hub.send(CalendarMessages.shift(null as Rotation?))
        ctx.prefs().edit().putBoolean("phoneShare", false).remove("phoneShareKey").apply()
        AppLog.i("phone", "calls and messages turned off")
        check(ctx)
    }

    /** Skjermen har presentert seg. */
    fun hello(ctx: Context, key: String) { peerKey = key; check(ctx) }

    fun ended() { peerKey = ""; trusted = false; PhoneCalendar.stop(); book.clear(); smsSent = 0L; ui.post { smsNotifs.clear() }; AppIcons.ended() }

    /** Nøkkelen skjermen krypterer det den lagrer med (bare telefonen har den fast). */
    private fun cacheKey(ctx: Context): String = ctx.prefs().getString("phoneCacheKey", null)
        ?: PhoneCache.newKey().also { ctx.prefs().edit().putString("phoneCacheKey", it).apply() }

    private fun check(ctx: Context) {
        trusted = on(ctx) && peerKey.isNotBlank() && peerKey == ctx.prefs().getString("phoneShareKey", null)
        Hub.send(JSONObject().put("t", "phone").put("on", trusted).apply { if (trusted) put("ck", cacheKey(ctx)) })
        if (!trusted) { PhoneCalendar.stop(); return }
        PhoneCalendar.start(ctx)
        AppLog.i("phone", "sharing calls and messages with the screen")
        lastCall = ""
        callState(ctx)
        MediaListener.active().forEach { runCatching { posted(ctx, it) } }
    }

    // ---------------------------------------------------------------- varsler

    private val sentSms = LinkedHashSet<String>()
    private var callKey: String? = null
    private var callNotif: Notification? = null

    fun posted(ctx: Context, sbn: StatusBarNotification) {
        val n = sbn.notification
        if (n.category == Notification.CATEGORY_CALL && isDialer(ctx, sbn.packageName)) {
            callKey = sbn.key; callNotif = n; callState(ctx); return
        }
        if (!trusted) return
        // CarLinks eget signal til telefonens hotspot-rutine skal ikke vises i bilen
        if (sbn.packageName == ctx.packageName && android.os.Build.VERSION.SDK_INT >= 26 && n.channelId == HotspotSignal.CHANNEL) return
        val smsApp = sbn.packageName == runCatching { Telephony.Sms.getDefaultSmsPackage(ctx) }.getOrNull()
        val skip = n.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) != 0
        if (smsApp) kindOnce(sbn.packageName, n.category, if (skip) "skipped (group or ongoing)" else "SMS app")   // uten kanalen: den kan ha et nummer i seg
        if (skip) return
        if (!smsApp) { chat(ctx, sbn); return }
        // Kan telefonen lese SMS-ene, hentes de nye derfra (med nummer og dine egne svar)
        if (Perms.has(ctx, Manifest.permission.READ_SMS)) { smsSoon(ctx, sbn); return }
        val style = runCatching { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n) }.getOrNull()
        val msg = style?.messages?.lastOrNull()
        val from: String; val text: String; val at: Long
        if (msg != null) {
            if (msg.person == null) return                // ditt eget svar
            from = msg.person?.name?.toString() ?: n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            text = msg.text?.toString().orEmpty(); at = msg.timestamp
        } else {
            from = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            text = (n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: n.extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
            at = if (n.`when` > 0) n.`when` else sbn.postTime
        }
        if (text.isBlank() || SmsMatch.isReport(from, text, msg != null)) return
        val id = "$from|$at|${text.hashCode()}"
        // Skjermen har selv kontroll på hva den har fått (samme id to ganger teller ikke)
        if (sentSms.add(id) && sentSms.size > 200) sentSms.remove(sentSms.first())
        Hub.send(JSONObject().put("t", "sms").put("id", id).put("from", from.take(80)).put("text", text.take(2000)).put("at", at))
    }

    /** Melding fra en annen app (WhatsApp, Messenger …): bare det som står i varselet, mens CarLink kjører. */
    private val chatApps = HashMap<String, String>()
    private fun chat(ctx: Context, sbn: StatusBarNotification) {
        val n = sbn.notification
        if (sbn.packageName == ctx.packageName || n.category == Notification.CATEGORY_CALL) return
        // Bare SMS og Messenger hører hjemme i meldingene; WhatsApp, Snapchat og resten blir notifikasjoner (eier, 19. desember)
        if (sbn.packageName != CarPhone.MESSENGER) { other(ctx, sbn); return }
        val style = runCatching { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n) }.getOrNull()
        // Bare ekte samtaler er meldinger (eier, 13. desember: en Snapchat-story havnet blant SMS-ene). Resten er notifikasjoner.
        // Snapchat merker også stories som «melding» (loggen 13. desember 20:20): kanalen eller teksten avslører dem
        val channel = if (android.os.Build.VERSION.SDK_INT >= 26) n.channelId.orEmpty() else ""
        // (Snapchat-regelen for teksten er fjernet i 3.0: hit kommer bare Messenger – alle andre apper går til notifikasjonene over)
        val story = STORY.containsMatchIn(channel)
        val isMsg = !story && n.category != Notification.CATEGORY_SOCIAL &&
            (if (style != null) style.messages.isNotEmpty() else n.category == Notification.CATEGORY_MESSAGE)
        if (!isMsg) { other(ctx, sbn); return }
        kindOnce(sbn.packageName, n.category, "message", channel)
        val msg = style?.messages?.lastOrNull()
        val me = msg != null && msg.person == null
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val from = if (me) "" else msg?.person?.name?.toString() ?: title
        val text = (msg?.text ?: n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: n.extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (text.isBlank()) return
        val at = msg?.timestamp?.takeIf { it > 0 } ?: if (n.`when` > 0) n.`when` else sbn.postTime
        val conv = style?.conversationTitle?.toString()?.ifBlank { null } ?: from.ifBlank { title }
        val app = chatApps.getOrPut(sbn.packageName) {
            runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(sbn.packageName, 0)).toString() }.getOrDefault(sbn.packageName)
        }
        val id = "${sbn.packageName}|$at|${text.hashCode()}"
        if (!sentSms.add(id)) return
        if (sentSms.size > 300) sentSms.remove(sentSms.first())
        val m = JSONObject().put("id", id).put("c", "${sbn.packageName}:$conv").put("ti", conv.take(80)).put("f", from.take(80)).put("x", text.take(2000))
            .put("at", at).put("me", me).put("a", app.take(30))
        Hub.send(JSONObject().put("t", "msgs").put("live", true).put("m", JSONArray().put(m)))
    }

    // ---------------------------------------------------------------- Notifikasjoner som ikke er meldinger

    private val skipCategories = setOf(Notification.CATEGORY_CALL, Notification.CATEGORY_TRANSPORT, Notification.CATEGORY_SERVICE,
        Notification.CATEGORY_PROGRESS, Notification.CATEGORY_SYSTEM, Notification.CATEGORY_STATUS, Notification.CATEGORY_NAVIGATION,
        "stopwatch", "location_sharing", "workout")
    private val sentNotifs = LinkedHashSet<String>()
    private val kinds = HashSet<String>()

    /** Til loggen én gang per app og type (uten innhold): hva telefonen regnet varselet som. */
    private fun kindOnce(pkg: String, category: String?, kind: String, channel: String = "") {
        if (kinds.add("$pkg|$category|$kind|$channel")) AppLog.i("phone", "notification from $pkg (category ${category ?: "none"}, channel ${channel.ifBlank { "-" }}) → $kind")
    }

    private fun other(ctx: Context, sbn: StatusBarNotification) {
        val n = sbn.notification
        if (!sbn.isClearable || n.category in skipCategories) return
        if (n.extras.getString(Notification.EXTRA_TEMPLATE).orEmpty().contains("MediaStyle")) return
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: n.extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        kindOnce(sbn.packageName, n.category, "notification", if (android.os.Build.VERSION.SDK_INT >= 26) n.channelId.orEmpty() else "")
        val app = chatApps.getOrPut(sbn.packageName) {
            runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(sbn.packageName, 0)).toString() }.getOrDefault(sbn.packageName)
        }
        val at = if (n.`when` > 0) n.`when` else sbn.postTime
        if (sentNotifs.add(sbn.key) && sentNotifs.size > 200) sentNotifs.remove(sentNotifs.first())
        AppIcons.sendOnce(ctx, sbn.packageName)          // første gang fra denne appen: ikonet før varselet (3.2.0)
        Hub.send(JSONObject().put("t", "notif").put("id", sbn.key).put("p", sbn.packageName).put("a", app.take(30))
            .put("ti", title.take(120)).put("x", text.take(1000)).put("at", at))
    }

    // ---------------------------------------------------------------- SMS fra telefonen

    /** Den nyeste SMS-en skjermen har fått (telefonens egen rekkefølge). */
    @Volatile private var smsSent = 0L
    private val names = HashMap<String, String>()
    private var smsPending: Runnable? = null

    /** Varslene fra SMS-appen som venter på å bli sjekket mot de lagrede SMS-ene. Bare på hovedtråden. */
    private val smsNotifs = LinkedHashMap<String, StatusBarNotification>()

    /** En ny SMS: hent den fra telefonen litt etter varselet (da er den lagret). Er den ikke der (RCS, MMS), brukes varselet. */
    private fun smsSoon(ctx: Context, sbn: StatusBarNotification) = ui.post {
        smsNotifs[sbn.key] = sbn
        smsPending?.let { ui.removeCallbacks(it) }
        val r = Runnable {
            val waiting = smsNotifs.values.toList(); smsNotifs.clear(); smsPending = null
            Thread {
                runCatching { sendSms(ctx, smsSent, live = true) }.onFailure { AppLog.w("phone", "messages: ${it.javaClass.simpleName}") }
                waiting.forEach { w -> runCatching { fromNotif(ctx, w) }.onFailure { AppLog.w("phone", "message from the notification: ${it.javaClass.simpleName}") } }
            }.start()
        }
        smsPending = r; ui.postDelayed(r, 1500)
    }

    private fun norm(addr: String): String = SmsMatch.norm(addr)

    /** Det som er sendt fra varsler, så en SMS som lagres senere enn varselet, ikke kommer to ganger. */
    private val fromNotifs = ArrayDeque<SmsMatch.M>()

    /** Meldingene i et varsel fra SMS-appen som ikke finnes blant de lagrede SMS-ene. */
    private fun fromNotif(ctx: Context, sbn: StatusBarNotification) {
        if (!trusted) return
        val n = sbn.notification
        val style = runCatching { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n) }.getOrNull()
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val posted = if (n.`when` > 0) n.`when` else sbn.postTime
        class In(val from: String, val text: String, val at: Long, val tel: String)
        val all = if (style != null) style.messages.takeLast(10).filter { it.person != null }.map { m ->     // uten avsender = ditt eget svar
            In(m.person?.name?.toString().orEmpty().ifBlank { title }, m.text?.toString().orEmpty(), m.timestamp.takeIf { it > 0 } ?: posted,
                m.person?.uri?.takeIf { it.startsWith("tel:") }?.let { Uri.decode(it.removePrefix("tel:")) }.orEmpty())
        } else listOf(In(title, (n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: n.extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty(), posted, ""))
        val msgs = all.filter { it.from.isNotBlank() && it.text.isNotBlank() }
        if (msgs.isEmpty()) { AppLog.i("phone", "notification from the SMS app without a message in it"); return }
        val mine = sentTexts(ctx, posted - 600_000)
        if (msgs.all { SmsMatch.isReport(title, it.text, style != null, mine) }) { AppLog.i("phone", "delivery report from the SMS app – not shown on the screen"); return }
        val stored = storedSince(ctx, msgs.minOf { it.at } - 600_000)
        val group = style?.conversationTitle?.toString()?.takeIf { style.isGroupConversation && it.isNotBlank() }
        val out = ArrayList<JSONObject>()
        for (m in msgs) {
            val addr = m.tel.ifBlank { if (SmsMatch.isNumber(m.from)) m.from else numberFor(ctx, m.from) }
            val me = SmsMatch.M(if (addr.isBlank()) "" else norm(addr), m.text, m.at)
            if (stored.any { SmsMatch.same(me, it) }) continue
            val id = "n${norm(m.from)}|${m.at}|${m.text.hashCode()}"
            if (!sentSms.add(id)) continue
            if (sentSms.size > 300) sentSms.remove(sentSms.first())
            synchronized(fromNotifs) { fromNotifs.addLast(me); if (fromNotifs.size > 50) fromNotifs.removeFirst() }
            val conv = "sms:" + (group ?: if (addr.isBlank()) m.from else norm(addr))
            out += JSONObject().put("id", id).put("c", conv).put("ti", (group ?: m.from).take(80)).put("f", m.from.take(80)).put("x", m.text.take(2000))
                .put("at", m.at).put("me", false).put("a", "SMS").put("p", if (group == null) addr else "")
        }
        if (out.isEmpty()) return
        Hub.send(JSONObject().put("t", "msgs").put("live", true).put("m", JSONArray(out)))
        AppLog.i("phone", "messages sent to the screen from the notification: ${out.size} (not among the phone's SMS – RCS or MMS; ${if (style != null) "conversation" else "plain notification"})")
    }

    /** Tekstene i SMS-ene du selv har sendt etter [at]. */
    private fun sentTexts(ctx: Context, at: Long): List<String> = runCatching {
        ctx.contentResolver.query(Uri.parse("content://sms"), arrayOf("body"), "type = 2 AND date > ?", arrayOf(at.toString()), "date DESC")?.use { c ->
            val l = ArrayList<String>(); while (c.moveToNext() && l.size < 50) l += c.getString(0).orEmpty(); l
        }
    }.getOrNull().orEmpty()

    /** Mottatte SMS lagret på telefonen etter [at]. */
    private fun storedSince(ctx: Context, at: Long): List<SmsMatch.M> {
        val out = ArrayList<SmsMatch.M>()
        ctx.contentResolver.query(Uri.parse("content://sms"), arrayOf("address", "body", "date"), "type = 1 AND date > ?", arrayOf(at.toString()), "date DESC")?.use { c ->
            while (c.moveToNext() && out.size < 200) out += SmsMatch.M(norm(c.getString(0).orEmpty()), c.getString(1).orEmpty(), c.getLong(2))
        }
        return out
    }

    /** Nummeret til en kontakt med akkurat dette navnet (mobilnummeret først), så meldingen havner i samme samtale som SMS-ene. */
    private fun numberFor(ctx: Context, name: String): String {
        if (!Perms.has(ctx, Manifest.permission.READ_CONTACTS)) return ""
        val phone = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        return runCatching {
            ctx.contentResolver.query(phone, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.CONTACT_ID),
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " = ?", arrayOf(name), null)?.use { c ->
                val l = ArrayList<Triple<String, Int, Long>>()
                while (c.moveToNext()) c.getString(0)?.let { l += Triple(it, c.getInt(1), c.getLong(2)) }
                // To ulike personer med samme navn: gjett ikke
                if (l.map { it.third }.distinct().size > 1 && l.map { norm(it.first) }.distinct().size > 1) null
                else (l.firstOrNull { it.second == ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE } ?: l.firstOrNull())?.first
            }
        }.getOrNull().orEmpty()
    }

    private fun nameFor(ctx: Context, addr: String): String = names.getOrPut(addr) {
        if (!Perms.has(ctx, Manifest.permission.READ_CONTACTS)) return@getOrPut addr
        runCatching {
            ctx.contentResolver.query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(addr)),
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() ?: addr
    }

    /** SMS-ene etter [since] (de siste 90 dagene, høyst 800 om gangen), inn- og utgående. */
    private fun sendSms(ctx: Context, since: Long, live: Boolean) {
        if (!Perms.has(ctx, Manifest.permission.READ_SMS)) return
        val out = ArrayList<JSONObject>(); var max = since
        val cutoff = System.currentTimeMillis() - 90L * 86_400_000L
        // Eldste først, i bolker: tidligere ble bare de 800 nyeste tatt, og resten kom aldri (kodegjennomgang 13. desember)
        var from = since
        var done = false
        repeat(5) {
        if (done) return@repeat
        var got = 0
        ctx.contentResolver.query(Uri.parse("content://sms"), arrayOf("_id", "address", "body", "date", "type"),
            "_id > ? AND date > ?", arrayOf(from.toString(), cutoff.toString()), "_id ASC")?.use { c ->
            while (c.moveToNext() && got < 800) {
                got++; from = maxOf(from, c.getLong(0))
                val id = c.getLong(0); val addr = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                val type = c.getInt(4); if (type != 1 && type != 2) continue      // 1 = mottatt, 2 = sendt
                max = maxOf(max, id)
                val name = nameFor(ctx, addr); val mine = type == 2
                // Alt vist fra varselet, og lagret først etterpå
                if (!mine) { val it2 = SmsMatch.M(norm(addr), c.getString(2).orEmpty(), c.getLong(3)); if (synchronized(fromNotifs) { fromNotifs.any { SmsMatch.same(it, it2) } }) continue }
                out += JSONObject().put("id", "s$id").put("c", "sms:" + norm(addr)).put("ti", name.take(80)).put("f", if (mine) "" else name.take(80))
                    .put("x", c.getString(2).orEmpty().take(2000)).put("at", c.getLong(3)).put("me", mine).put("a", "SMS").put("p", addr)
                book += addr
            }
        }
        if (got < 800) done = true
        }
        smsSent = maxOf(max, from)
        if (out.isEmpty()) return
        out.chunked(200).forEach { ch -> Hub.send(JSONObject().put("t", "msgs").put("live", live).put("smsMax", max).put("m", JSONArray(ch))) }
        AppLog.i("phone", "messages sent to the screen: ${out.size}${if (live) " (just arrived)" else ""}")
    }

    fun removed(ctx: Context, sbn: StatusBarNotification) {
        if (sbn.key == callKey) { callKey = null; callNotif = null; callState(ctx) }
        if (trusted && sentNotifs.remove(sbn.key)) Hub.send(JSONObject().put("t", "notif_rm").put("id", sbn.key))
    }

    private fun isDialer(ctx: Context, pkg: String) = pkg == runCatching { ctx.getSystemService(TelecomManager::class.java).defaultDialerPackage }.getOrNull() ||
        pkg in setOf("com.samsung.android.incallui", "com.android.incallui", "com.google.android.dialer", "com.samsung.android.dialer", "com.android.server.telecom")

    // ---------------------------------------------------------------- samtaler

    private var lastCall = ""

    /** Send status på samtalen til skjermen (bare når noe er endret). */
    fun callState(ctx: Context) {
        if (!trusted) return
        val state = when (ctx.getSystemService(AudioManager::class.java).mode) {
            AudioManager.MODE_RINGTONE -> "ring"
            AudioManager.MODE_IN_CALL -> "active"
            else -> if (callNotif?.let { action(it, ANSWER) } != null) "ring" else "none"
        }
        val name = if (state == "none") "" else callNotif?.extras?.let {
            it.getCharSequence(Notification.EXTRA_TITLE) ?: it.getCharSequence(Notification.EXTRA_TEXT)
        }?.toString().orEmpty().take(80)
        val since = activeSince(state)
        val info = if (state == "none") CallerInfo.Info() else infoFor(ctx, name)
        val k = "$state|$name|$since|${info.hashCode()}"
        if (k == lastCall) return
        if (state != lastCall.substringBefore('|')) AppLog.i("phone", "call: $state")
        lastCall = k
        Hub.send(JSONObject().put("t", "callinfo").put("state", state).put("name", name).put("num", info.number).put("kind", info.kind)
            .put("photo", info.photo).put("last", info.last).put("secs", if (since > 0) (System.currentTimeMillis() - since).coerceAtLeast(0) / 1000 else -1L))
    }

    // ---- Mer om den som ringer (slås opp i bakgrunnen, så vinduet kommer med en gang)

    private var infoName = ""
    @Volatile private var info = CallerInfo.Info()
    private val ui = android.os.Handler(android.os.Looper.getMainLooper())

    private fun infoFor(ctx: Context, name: String): CallerInfo.Info {
        if (name.isBlank()) return CallerInfo.Info()
        if (name == infoName) return info
        infoName = name; info = CallerInfo.Info()
        val n = callNotif; val app = ctx.applicationContext
        Thread {
            val found = runCatching { CallerInfo.find(app, name, n) }.onFailure { AppLog.w("phone", "caller info: ${it.javaClass.simpleName}") }.getOrNull() ?: return@Thread
            ui.post { if (name == infoName) { info = found; callState(app) } }
        }.start()
        return info
    }

    private var stateBefore = "none"
    private var answeredAt = 0L

    /** Når samtalen startet (0 = vet ikke, f.eks. mens det ringer ut). Telefonens egen klokke i varselet, ellers da du svarte. */
    private fun activeSince(state: String): Long {
        if (stateBefore == "ring" && state == "active") answeredAt = System.currentTimeMillis()
        if (state == "none") { answeredAt = 0L; infoName = "" }
        stateBefore = state
        if (state != "active") return 0L
        val n = callNotif
        if (n != null && n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) && n.`when` in 1..System.currentTimeMillis()) return n.`when`
        return answeredAt
    }

    private val ANSWER = Regex("(?i)answer|accept|svar|besvar|godta")
    private val HANGUP = Regex("(?i)decline|reject|hang ?up|end call|^end$|avvis|avslå|avslutt|legg på")

    private fun action(n: Notification, re: Regex): PendingIntent? {
        val extra = if (re === ANSWER) listOf("android.answerIntent") else listOf("android.hangUpIntent", "android.declineIntent")
        @Suppress("DEPRECATION")
        extra.forEach { k -> (n.extras.getParcelable<android.os.Parcelable>(k) as? PendingIntent)?.let { return it } }
        return n.actions?.firstOrNull { it.title?.let { t -> re.containsMatchIn(t) } == true }?.actionIntent
    }

    /** Knapp trykket på skjermen. */
    fun command(ctx: Context, o: JSONObject) {
        if (!trusted) return
        val what = o.optString("do")
        AppLog.i("phone", "from the screen: $what")
        val tm = ctx.getSystemService(TelecomManager::class.java)
        when (what) {
            "answer", "end" -> {
                val ok = Build.VERSION.SDK_INT >= 28 && Perms.has(ctx, Manifest.permission.ANSWER_PHONE_CALLS) && runCatching {
                    @Suppress("DEPRECATION")
                    if (what == "answer") { tm.acceptRingingCall(); true } else tm.endCall()
                }.getOrDefault(false)
                // Uten tillatelsen: trykk på knappen i telefonens eget samtalevarsel
                if (!ok) runCatching { callNotif?.let { action(it, if (what == "answer") ANSWER else HANGUP) }?.send() }
            }
            "book" -> Thread { runCatching { sendBook(ctx, o.optString("ch"), o.optLong("sms")) }.onFailure { AppLog.w("phone", "phone book: ${it.javaClass.simpleName}") } }.start()
            "dial" -> {
                // Bare numre skjermen nettopp har fått fra telefonen kan ringes
                val number = o.optString("number")
                // … eller et nummer tastet på skjermens tastatur (bare tall, +, * og #)
                val typed = o.optBoolean("typed") && number.matches(Regex("[0-9+*# ]{2,24}"))
                if (number !in book && !typed) { AppLog.w("phone", "dial refused: not a number from the phone's list"); return }
                if (typed) AppLog.i("phone", "dial: a number typed on the screen")
                if (Perms.has(ctx, Manifest.permission.CALL_PHONE))
                    runCatching { tm.placeCall(Uri.fromParts("tel", number, null), null) }.onFailure { AppLog.w("phone", "dial failed: ${it.javaClass.simpleName}") }
                else AppLog.w("phone", "dial: no permission")
            }
        }
    }

    /** Numrene som sist ble sendt til skjermen (de eneste den kan ringe). */
    private val book = java.util.Collections.synchronizedSet(HashSet<String>())

    /** Typen nummer på engelsk (telefonen gir den ellers på sitt eget språk). */
    private fun typeName(type: Int, label: String?) = when (type) {
        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE -> "Mobile"
        ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> "Home"
        ContactsContract.CommonDataKinds.Phone.TYPE_WORK, ContactsContract.CommonDataKinds.Phone.TYPE_WORK_MOBILE -> "Work"
        ContactsContract.CommonDataKinds.Phone.TYPE_MAIN -> "Main"
        ContactsContract.CommonDataKinds.Phone.TYPE_CUSTOM -> label?.take(20).orEmpty()
        else -> "Other"
    }

    /**
     * Favoritter, siste samtaler og (hvis noe er endret siden [ch]) alle kontaktene, og SMS-ene etter [smsSince].
     * Skjermen lagrer dem, så bare det som er nytt sendes (eier, 12. desember).
     */
    private fun sendBook(ctx: Context, ch: String, smsSince: Long) {
        val fav = JSONArray(); val recent = JSONArray(); val contacts = JSONArray()
        val numbers = HashSet<String>()
        if (Perms.has(ctx, Manifest.permission.READ_CONTACTS)) ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.LABEL, ContactsContract.CommonDataKinds.Phone.STARRED),
            null, null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + ", " + ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY + " DESC")?.use { c ->
            val favNames = HashSet<String>(); val seen = HashSet<String>()
            while (c.moveToNext()) {
                val name = c.getString(0) ?: continue; val num = c.getString(1) ?: continue
                val type = typeName(c.getInt(2), c.getString(3))
                if (c.getInt(4) == 1 && fav.length() < 30 && favNames.add(name)) fav.put(JSONObject().put("n", name).put("p", num).put("ty", type))
                if (contacts.length() < 3000 && seen.add(name + "|" + norm(num))) contacts.put(JSONObject().put("n", name).put("p", num).put("ty", type))
                numbers += num
            }
        }
        if (Perms.has(ctx, Manifest.permission.READ_CALL_LOG)) ctx.contentResolver.query(CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE), null, null,
            CallLog.Calls.DATE + " DESC")?.use { c ->
            val seen = HashSet<String>()
            while (c.moveToNext() && recent.length() < 30) {
                val num = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                if (!seen.add(num)) continue
                recent.put(JSONObject().put("n", c.getString(0)?.takeIf { it.isNotBlank() } ?: num).put("p", num)
                    .put("k", when (c.getInt(2)) { CallLog.Calls.MISSED_TYPE -> "missed"; CallLog.Calls.OUTGOING_TYPE -> "out"; else -> "in" })
                    .put("at", c.getLong(3)))
                numbers += num
            }
        }
        book.clear(); book.addAll(numbers)
        val hash = "${contacts.length()}-${contacts.toString().hashCode()}"
        Hub.send(JSONObject().put("t", "book").put("fav", fav).put("recent", recent)
            .put("perm", Perms.has(ctx, Manifest.permission.READ_CONTACTS) && Perms.has(ctx, Manifest.permission.READ_CALL_LOG))
            .apply { if (hash != ch) { put("contacts", contacts).put("ch", hash); AppLog.i("phone", "contacts sent to the screen: ${contacts.length()}") } })
        sendSms(ctx, maxOf(smsSince, 0L), live = false)
    }
}

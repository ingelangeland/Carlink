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
    val perms = arrayOf(Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG)

    fun on(ctx: Context) = ctx.prefs().getBoolean("phoneShare", false)

    /** Nøkkelen til skjermen som er tilkoblet nå (tom = ingen). */
    @Volatile var peerKey = ""; private set
    /** Er skjermen som er tilkoblet nå, den du har godkjent? */
    @Volatile private var trusted = false

    /** Slå på for skjermen som er tilkoblet nå. Gir false hvis ingen (ny nok) skjerm er tilkoblet. */
    fun allow(ctx: Context): Boolean {
        if (peerKey.isBlank()) return false
        ctx.prefs().edit().putBoolean("phoneShare", true).putString("phoneShareKey", peerKey).apply()
        AppLog.i("phone", "calls and messages allowed on the connected screen")
        check(ctx)
        return true
    }

    fun disallow(ctx: Context) {
        ctx.prefs().edit().putBoolean("phoneShare", false).remove("phoneShareKey").apply()
        AppLog.i("phone", "calls and messages turned off")
        check(ctx)
    }

    /** Skjermen har presentert seg. */
    fun hello(ctx: Context, key: String) { peerKey = key; check(ctx) }

    fun ended() { peerKey = ""; trusted = false; book.clear() }

    private fun check(ctx: Context) {
        trusted = on(ctx) && peerKey.isNotBlank() && peerKey == ctx.prefs().getString("phoneShareKey", null)
        Hub.send(JSONObject().put("t", "phone").put("on", trusted))
        if (!trusted) return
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
        if (!trusted || sbn.packageName != runCatching { Telephony.Sms.getDefaultSmsPackage(ctx) }.getOrNull()) return
        if (n.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) != 0) return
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
        if (text.isBlank()) return
        val id = "$from|$at|${text.hashCode()}"
        // Skjermen har selv kontroll på hva den har fått (samme id to ganger teller ikke)
        if (sentSms.add(id) && sentSms.size > 200) sentSms.remove(sentSms.first())
        Hub.send(JSONObject().put("t", "sms").put("id", id).put("from", from.take(80)).put("text", text.take(2000)).put("at", at))
    }

    fun removed(ctx: Context, sbn: StatusBarNotification) {
        if (sbn.key == callKey) { callKey = null; callNotif = null; callState(ctx) }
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
            "book" -> Thread { runCatching { sendBook(ctx) }.onFailure { AppLog.w("phone", "phone book: ${it.javaClass.simpleName}") } }.start()
            "dial" -> {
                // Bare numre skjermen nettopp har fått fra telefonen kan ringes
                val number = o.optString("number")
                if (number !in book) { AppLog.w("phone", "dial refused: not a number from the phone's list"); return }
                if (Perms.has(ctx, Manifest.permission.CALL_PHONE))
                    runCatching { tm.placeCall(Uri.fromParts("tel", number, null), null) }.onFailure { AppLog.w("phone", "dial failed: ${it.javaClass.simpleName}") }
                else AppLog.w("phone", "dial: no permission")
            }
        }
    }

    /** Numrene som sist ble sendt til skjermen (de eneste den kan ringe). */
    private val book = java.util.Collections.synchronizedSet(HashSet<String>())

    private fun sendBook(ctx: Context) {
        val fav = JSONArray(); val recent = JSONArray()
        val numbers = HashSet<String>()
        if (Perms.has(ctx, Manifest.permission.READ_CONTACTS)) ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            ContactsContract.CommonDataKinds.Phone.STARRED + "=1", null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + ", " + ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY + " DESC")?.use { c ->
            val names = HashSet<String>()
            while (c.moveToNext() && fav.length() < 30) {
                val name = c.getString(0) ?: continue; val num = c.getString(1) ?: continue
                if (names.add(name)) { fav.put(JSONObject().put("n", name).put("p", num)); numbers += num }
            }
        }
        if (Perms.has(ctx, Manifest.permission.READ_CALL_LOG)) ctx.contentResolver.query(CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE), null, null,
            CallLog.Calls.DATE + " DESC")?.use { c ->
            val seen = HashSet<String>()
            while (c.moveToNext() && recent.length() < 20) {
                val num = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                if (!seen.add(num)) continue
                recent.put(JSONObject().put("n", c.getString(0)?.takeIf { it.isNotBlank() } ?: num).put("p", num)
                    .put("k", when (c.getInt(2)) { CallLog.Calls.MISSED_TYPE -> "missed"; CallLog.Calls.OUTGOING_TYPE -> "out"; else -> "in" })
                    .put("at", c.getLong(3)))
                numbers += num
            }
        }
        book.clear(); book.addAll(numbers)
        Hub.send(JSONObject().put("t", "book").put("fav", fav).put("recent", recent)
            .put("perm", Perms.has(ctx, Manifest.permission.READ_CONTACTS) && Perms.has(ctx, Manifest.permission.READ_CALL_LOG)))
    }
}

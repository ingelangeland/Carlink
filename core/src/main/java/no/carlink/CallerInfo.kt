package no.carlink

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.CallLog
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telephony.PhoneNumberUtils
import android.util.Base64
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Telefonen: mer om den som ringer, til samtalevinduet på bilskjermen – nummer, type, bilde og når dere sist snakket.
 * Slås opp fra det telefonens eget samtalevarsel viser. Ved tvil (to kontakter eller to numre) utelates nummeret.
 * Ingenting av dette skrives i loggen.
 */
@SuppressLint("MissingPermission")
object CallerInfo {
    data class Info(val number: String = "", val kind: String = "", val photo: String = "", val last: String = "")

    private val NUMBER = Regex("\\+?[0-9][0-9 ()\\-]{2,}")
    private val NUMBER_IN_TEXT = Regex("\\+?[0-9][0-9 ]{6,}[0-9]")
    private const val PHOTO_MAX = 60_000

    /** Nummeret slik varselet oppgir det, eller tomt. */
    private fun fromNotification(n: Notification?): String {
        val e = n?.extras ?: return ""
        if (Build.VERSION.SDK_INT >= 28) runCatching {
            @Suppress("DEPRECATION")
            (e.getParcelable<android.os.Parcelable>("android.callPerson") as? android.app.Person)?.uri?.let { u ->
                if (u.startsWith("tel:")) return Uri.decode(u.removePrefix("tel:"))
            }
        }
        for (k in listOf(Notification.EXTRA_TEXT, Notification.EXTRA_SUB_TEXT))
            NUMBER_IN_TEXT.find(e.getCharSequence(k)?.toString().orEmpty())?.let { return it.value.trim() }
        return ""
    }

    /** Ta bare siffrene vi kan sammenligne på (de 8 siste – med og uten landkode blir like). */
    private fun tail(number: String) = number.filter { it.isDigit() }.takeLast(8)

    /** Slå opp [name] (det telefonen viser). Kan ta litt tid – kalles utenfor hovedtråden. */
    fun find(ctx: Context, name: String, n: Notification?): Info {
        if (name.isBlank()) return Info()
        val shownAsNumber = NUMBER.matches(name.trim())
        var number = if (shownAsNumber) name.trim() else fromNotification(n)
        var kind = ""; var photo = ""
        if (!shownAsNumber && Perms.has(ctx, Manifest.permission.READ_CONTACTS)) runCatching {
            data class Hit(val contact: Long, val number: String, val type: Int, val label: String?, val photo: String?)
            val hits = ArrayList<Hit>()
            ctx.contentResolver.query(Phone.CONTENT_URI, arrayOf(Phone.CONTACT_ID, Phone.NUMBER, Phone.TYPE, Phone.LABEL, Phone.PHOTO_THUMBNAIL_URI),
                Phone.DISPLAY_NAME + "=?", arrayOf(name), null)?.use { c ->
                while (c.moveToNext() && hits.size < 30) hits += Hit(c.getLong(0), c.getString(1).orEmpty(), c.getInt(2), c.getString(3), c.getString(4))
            }
            val known = tail(number)
            // Vet vi nummeret, gjelder bare kontakten som har det. Ellers må det være én kontakt, og ett nummer, for å være sikker.
            val mine = if (known.isNotEmpty()) hits.filter { tail(it.number) == known } else hits
            val sameContact = mine.map { it.contact }.distinct().size == 1
            val hit = mine.firstOrNull()?.takeIf { sameContact && mine.map { h -> tail(h.number) }.distinct().size == 1 }
            if (hit != null) {
                if (number.isBlank()) number = hit.number
                kind = when (hit.type) {
                    Phone.TYPE_MOBILE -> "Mobile"; Phone.TYPE_WORK -> "Work"; Phone.TYPE_WORK_MOBILE -> "Work mobile"; Phone.TYPE_HOME -> "Home"
                    Phone.TYPE_CUSTOM -> hit.label.orEmpty().take(20); else -> ""
                }
            }
            if (sameContact) mine.firstNotNullOfOrNull { it.photo }?.let { uri ->
                val bytes = ctx.contentResolver.openInputStream(Uri.parse(uri))?.use { it.readBytes() }
                if (bytes != null && bytes.size <= PHOTO_MAX) photo = Base64.encodeToString(bytes, Base64.NO_WRAP)
            }
        }
        val last = runCatching { lastCall(ctx, name, number, shownAsNumber) }.getOrNull().orEmpty()
        val pretty = if (number.isBlank()) "" else runCatching { PhoneNumberUtils.formatNumber(number, "NO") }.getOrNull() ?: number
        // Står nummeret alt som navn, trengs det ikke én gang til
        return Info(if (shownAsNumber) "" else pretty, kind, photo, last)
    }

    private fun lastCall(ctx: Context, name: String, number: String, shownAsNumber: Boolean): String {
        if (!Perms.has(ctx, Manifest.permission.READ_CALL_LOG)) return ""
        val digits = tail(number)
        ctx.contentResolver.query(CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE),
            null, null, CallLog.Calls.DATE + " DESC")?.use { c ->
            var left = 500
            while (c.moveToNext() && left-- > 0) {
                val same = if (digits.length >= 5) tail(c.getString(1).orEmpty()) == digits else !shownAsNumber && c.getString(0) == name
                if (!same) continue
                val what = when (c.getInt(2)) { CallLog.Calls.MISSED_TYPE -> "Missed call"; CallLog.Calls.OUTGOING_TYPE -> "You called"; else -> "Last call" }
                return "$what ${whenText(c.getLong(3), System.currentTimeMillis())}"
            }
        }
        return ""
    }

    /** «today 18:40», «yesterday 18:40», «Monday 18:40» eller «3 December». */
    fun whenText(at: Long, now: Long): String {
        fun day(ms: Long) = Calendar.getInstance().apply { timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        val days = Math.round((day(now) - day(at)) / 86_400_000.0).toInt()
        fun f(p: String) = SimpleDateFormat(p, Locale.ENGLISH).format(at)
        return when {
            days <= 0 -> "today ${f("HH:mm")}"
            days == 1 -> "yesterday ${f("HH:mm")}"
            days < 7 -> "${f("EEEE")} ${f("HH:mm")}"
            days < 300 -> f("d MMMM")
            else -> f("d MMMM yyyy")
        }
    }
}

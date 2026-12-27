package no.carlink

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.provider.CalendarContract
import org.json.JSONObject
import java.util.TimeZone

/**
 * Telefonen: avtalene og turnusen til bilskjermen. Går bare mens den godkjente skjermen er tilkoblet ([PhoneShare]): leses én gang når den kobler til, og
 * når noe er endret. Ingenting vekker telefonen, og ingenting går ellers. Titler, steder og datoer skrives aldri i loggen.
 */
@SuppressLint("MissingPermission")
object PhoneCalendar {
    private const val SHIFT = "content://no.turnus.app.rotation/rotation"
    private const val SHIFT_FORMAT = 1
    /** Tilkoblingen, musikken og samtalene går først. */
    private const val FIRST_MS = 3_000L

    private var run: Run? = null
    @Synchronized fun start(ctx: Context) { run?.end(); run = Run(ctx.applicationContext).also { it.begin() } }
    @Synchronized fun stop() { run?.end(); run = null }
    /** Tilgangen er gitt mens skjermen er tilkoblet. */
    @Synchronized fun again(ctx: Context) { if (run != null) start(ctx) }

    private class Run(private val ctx: Context) {
        private val thread = HandlerThread("carlink-calendar", android.os.Process.THREAD_PRIORITY_BACKGROUND).apply { start() }
        private val h = Handler(thread.looper)
        @Volatile private var ended = false
        private var sentCal = ""
        private var sentShift = ""
        /** Avslåtte avtaler som ble utelatt i siste lesing (bare til loggen). */
        private var declined = 0
        private val pace = CalendarPace()
        private val calLater = Runnable { pace.done(); calendar() }
        private val shiftLater = Runnable { shift() }

        private val calSeen = object : ContentObserver(h) {
            override fun onChange(self: Boolean) { h.removeCallbacks(calLater); h.postDelayed(calLater, pace.wait(SystemClock.elapsedRealtime())) }
        }
        private val shiftSeen = object : ContentObserver(h) {
            override fun onChange(self: Boolean) { h.removeCallbacks(shiftLater); h.postDelayed(shiftLater, 500) }
        }

        fun begin() {
            h.postDelayed({
                if (Perms.has(ctx, Manifest.permission.READ_CALENDAR))
                    runCatching { ctx.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, calSeen) }.logFail("calendar: watching for changes")
                // Uten Turnus-appen (eller med en eldre) finnes den ikke
                runCatching { ctx.contentResolver.registerContentObserver(Uri.parse(SHIFT), true, shiftSeen) }
                    .onFailure { AppLog.i("calendar", "no rotation from the Turnus app (${it.javaClass.simpleName})") }
                shift(); calendar()
            }, FIRST_MS)
        }

        fun end() {
            ended = true
            h.removeCallbacksAndMessages(null)
            // På tråden selv: den kan holde på med å begynne å følge med
            h.post { ctx.contentResolver.unregisterContentObserver(calSeen); ctx.contentResolver.unregisterContentObserver(shiftSeen) }
            thread.quitSafely()
        }

        private fun send(o: JSONObject): Boolean = !ended && Hub.send(o)

        private fun calendar() {
            val t0 = SystemClock.elapsedRealtime()
            val a = if (!Perms.has(ctx, Manifest.permission.READ_CALENDAR)) Appointments(0, -1, emptyList(), access = false)
                else runCatching { read() }.onFailure { AppLog.w("calendar", "could not be read: ${it.javaClass.simpleName}") }.getOrNull() ?: return
            val ms = SystemClock.elapsedRealtime() - t0
            val o = CalendarMessages.appointments(a); val text = o.toString()
            if (text == sentCal || !send(o)) return
            sentCal = text
            AppLog.i("calendar", if (a.access) "${a.list.size} appointments sent, $declined declined left out, read in $ms ms" else "no access to the calendar – nothing to send")
        }

        /** Bare kalenderne som er slått på i telefonens kalender, uten det eieren har takket nei til. */
        private fun read(): Appointments {
            val today = CalendarRules.dayOf(System.currentTimeMillis(), TimeZone.getDefault())
            val first = CalendarSpan.first(today); var last = CalendarSpan.last(today)
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
                // Et døgn ekstra i hver ende: skjermen legger dem på dagene i sin egen tidssone
                ContentUris.appendId(it, (first - 1) * CalendarRules.DAY_MS); ContentUris.appendId(it, (last + 2) * CalendarRules.DAY_MS)
            }.build()
            val cols = arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.SELF_ATTENDEE_STATUS)
            val list = ArrayList<Appointment>(); declined = 0
            ctx.contentResolver.query(uri, cols, "${CalendarContract.Instances.VISIBLE} = 1", null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                while (c.moveToNext()) {
                    if (!CalendarRead.shown(if (c.isNull(5)) null else c.getInt(5))) { declined++; continue }
                    val a = CalendarRead.appointment(c.getString(0), c.getString(1), c.getLong(2), c.getLong(3), c.getInt(4) == 1)
                    if (list.size == CalendarSpan.MOST) {
                        last = minOf(last, CalendarRead.firstDay(a, TimeZone.getDefault()) - 1); break
                    }
                    list += a
                }
            } ?: error("no answer")
            return Appointments(first, last, list)
        }

        private fun shift() {
            // Svarer ikke Turnus-appen, eller er svaret ukjent, sendes ingenting: skjermen beholder den siste
            val o = runCatching {
                ctx.contentResolver.query(Uri.parse(SHIFT), null, null, null, null)?.use { c ->
                    if (!c.moveToFirst()) return@use CalendarMessages.shift(null as Rotation?)
                    if (c.getInt(c.getColumnIndexOrThrow("format")) != SHIFT_FORMAT) return@use null
                    Rotation.of(c.getInt(c.getColumnIndexOrThrow("on_days")), c.getInt(c.getColumnIndexOrThrow("off_days")), c.getString(c.getColumnIndexOrThrow("start")))
                        ?.let { CalendarMessages.shift(it) }
                }
            }.onFailure { AppLog.w("calendar", "rotation: ${it.javaClass.simpleName}") }.getOrNull() ?: return
            val text = o.toString()
            if (text == sentShift || !send(o)) return
            sentShift = text
            AppLog.i("calendar", if (o.optBoolean("set")) "rotation sent" else "the rotation is not set in the Turnus app")
        }
    }
}

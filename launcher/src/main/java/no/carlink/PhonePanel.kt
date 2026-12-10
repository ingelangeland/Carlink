package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.min

/** Meldinger, og favoritter/siste samtaler – samme glass-stil som innstillingene. Åpnes fra knappene på hjemmeskjermen. */
@SuppressLint("ViewConstructor")
class PhonePanel(ctx: Context, blurTarget: View) : GlassOverlay(ctx, blurTarget) {
    enum class Mode(val title: String) { MESSAGES("Messages"), CALLS("Calls") }

    private var mode = Mode.MESSAGES
    private val box = LinearLayout(ctx)
    override val body: View get() = box
    private val title = ctx.label("", 24f, C.TEXT, true)
    private val list = LinearLayout(ctx)

    init {
        box.orientation = LinearLayout.VERTICAL
        box.isClickable = true
        box.addView(title, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14.dp })
        list.orientation = LinearLayout.VERTICAL
        list.setPadding(20.dp, 12.dp, 20.dp, 12.dp)
        val card = FrameLayout(ctx).apply {
            background = rounded(0x14FFFFFF, 18, 0x29FFFFFF)
            addView(ScrollView(ctx).apply {
                isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER
                isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(32.dp)
                addView(list)
            })
        }
        box.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(box, LayoutParams(0, 0, Gravity.CENTER))
    }

    override fun onStart(scope: CoroutineScope) {
        super.onStart(scope)
        scope.launch { CarPhone.sms.collect { if (isOpen && mode == Mode.MESSAGES) { CarPhone.unread.value = 0; build() } } }
        scope.launch { CarPhone.book.collect { if (isOpen && mode == Mode.CALLS) build() } }
        scope.launch { CarPhone.allowed.collect { if (isOpen) { if (it && mode == Mode.CALLS) CarPhone.send("book"); build() } } }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        (box.layoutParams as LayoutParams).apply { width = min((w * 0.62f).toInt(), 1000.dp); height = (h * 0.84f).toInt() }
        box.requestLayout()
    }

    fun show(m: Mode) { mode = m; if (isOpen) onOpening() else open() }

    override fun onOpening() {
        if (mode == Mode.MESSAGES) CarPhone.unread.value = 0 else if (CarPhone.allowed.value) CarPhone.send("book")
        build()
    }

    private fun build() {
        title.text = mode.title
        list.removeAllViews()
        if (!Hub.connected.value) { note("The phone is not connected"); if (mode == Mode.CALLS) return }
        else if (!CarPhone.allowed.value) note("Not allowed on the phone yet. In CarLink Sender on the phone, tap «Calls and messages in the car» while CarLink is connected.")
        if (mode == Mode.MESSAGES) {
            val l = CarPhone.sms.value
            if (l.isEmpty()) { if (CarPhone.allowed.value) note("No messages since the phone connected"); return }
            l.forEach { m -> message(m) }
        } else {
            val b = CarPhone.book.value ?: run { if (CarPhone.allowed.value) note("Getting the list from the phone …"); return }
            if (!b.permitted) note("Allow contacts and call history for CarLink Sender on the phone to see everything here")
            if (b.fav.isNotEmpty()) { head("Favourites"); b.fav.forEach { person(it) } }
            if (b.recent.isNotEmpty()) { head("Recent calls"); b.recent.forEach { person(it) } }
            if (b.fav.isEmpty() && b.recent.isEmpty() && b.permitted) note("No favourites or recent calls")
        }
    }

    private fun note(s: String) = list.addView(context.label(s, 16f, 0xB3FFFFFF.toInt()).apply { setPadding(0, 10.dp, 0, 10.dp) })
    private fun head(s: String) = list.addView(context.label(s, 14f, Ambient.theme.value.accent, true).apply { setPadding(0, 12.dp, 0, 6.dp) })

    private fun row(left: LinearLayout.() -> Unit, right: String): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(18.dp, 14.dp, 18.dp, 14.dp)
        background = rounded(0x14FFFFFF, 14)
        addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; left() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(context.label(right, 13f, 0xA6FFFFFF.toInt()), LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 16.dp })
        list.addView(this, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 8.dp })
    }

    private fun message(m: CarPhone.Sms) = row({
        addView(context.label(m.from.ifBlank { "Unknown" }, 17f, C.TEXT, true))
        addView(context.label(m.text, 18f, 0xE6FFFFFF.toInt()).apply { setPadding(0, 4.dp, 0, 0) })
    }, time(m.at))

    private fun person(p: CarPhone.Person) = row({
        addView(context.label(p.name, 18f, if (p.kind == "missed") 0xFFFF7A70.toInt() else C.TEXT, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        val kind = when (p.kind) { "missed" -> "Missed"; "out" -> "Outgoing"; "in" -> "Incoming"; else -> "" }
        if (kind.isNotEmpty()) addView(context.label(kind, 13f, 0xA6FFFFFF.toInt()))
    }, if (p.at > 0) time(p.at) else "").apply { setOnClickListener { askToCall(p) } }

    /** Ett ekstra trykk før det ringes, så du ikke ringer noen ved et uhell. */
    private fun askToCall(p: CarPhone.Person) {
        list.removeAllViews()
        title.text = "Call ${p.name}?"
        list.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, 60.dp, 0, 0)
            fun b(t: String, c: Int, go: () -> Unit) = addView(context.label(t, 20f, 0xFFFFFFFF.toInt(), true).apply {
                gravity = Gravity.CENTER; setPadding(48.dp, 22.dp, 48.dp, 22.dp); background = rounded(c, 30); setOnClickListener { go() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 12.dp; rightMargin = 12.dp })
            b("Call", 0xFF2E9E4F.toInt()) { CarPhone.send("dial", p.number); close() }
            b("Cancel", 0x33FFFFFF) { build() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun time(at: Long): String {
        val d = Calendar.getInstance().apply { timeInMillis = at }; val n = Calendar.getInstance()
        val today = d.get(Calendar.YEAR) == n.get(Calendar.YEAR) && d.get(Calendar.DAY_OF_YEAR) == n.get(Calendar.DAY_OF_YEAR)
        return SimpleDateFormat(if (today) "HH:mm" else "d MMM HH:mm", Locale.ENGLISH).format(Date(at))
    }
}

package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import no.carlink.launcher.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.min

/**
 * Kortet med favoritter og siste samtaler (eller meldinger), i samme stil som samtalevinduet. Det er bare så stort som innholdet
 * trenger, og ruller når det blir mer. Brukes både på hjemmeskjermen (PhonePanel) og over andre apper (PhoneWindow).
 */
@SuppressLint("ViewConstructor")
class PhoneCard(ctx: Context, private val onClose: () -> Unit) : LinearLayout(ctx) {
    companion object {
        private const val FAV_SHARE = 1.35f
        /** Det som er markert (grønt) akkurat nå: svarknappen på rattet ringer det (eier, 12. desember). */
        @Volatile var armed: (() -> Unit)? = null
        private const val GREEN = 0xFF5ADC8C.toInt()
    }
    enum class Mode(val title: String) { MESSAGES("Messages"), CALLS("Phone") }

    var mode = Mode.CALLS; private set
    /** Er kortet framme? (Da regnes meldinger som lest.) */
    var active = false
    private var maxList = 300.dp
    private var cardW = 0
    /** Hele skjermen i stedet for et kort (Settings → Phone). */
    var full = false; private set
    private val icon = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_INSIDE; setPadding(11.dp, 11.dp, 11.dp, 11.dp); setColorFilter(Color.WHITE) }
    private val title = ctx.label("", 24f, Color.WHITE, true)
    /** Grønn prikk foran tittelen i kortet (i stedet for ikonet). */
    private val dot = View(ctx).apply { background = rounded(GREEN, 5) }
    private val content = LinearLayout(ctx)
    /** Lukker «Ring?» på raden som sist ble valgt. */
    private var unask: (() -> Unit)? = null
    private var scope: CoroutineScope? = null

    init {
        orientation = VERTICAL
        isClickable = true                      // trykk på kortet skal ikke lukke det
        addView(LinearLayout(ctx).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(icon, LayoutParams(46.dp, 46.dp).apply { rightMargin = 16.dp })
            addView(dot, LayoutParams(10.dp, 10.dp).apply { rightMargin = 10.dp })
            addView(title, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            addView(ctx.label("✕", 19f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER; setPadding(19.dp, 12.dp, 6.dp, 12.dp); setOnClickListener { onClose() }
            })
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        content.orientation = HORIZONTAL
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = 6.dp })
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = MainScope().also { s ->
            s.launch { Ambient.theme.collect { look(it) } }
            s.launch { CarPhone.sms.collect { if (active && mode == Mode.MESSAGES) { CarPhone.unread.value = 0; build() } } }
            s.launch { CarPhone.book.collect { if (active && mode == Mode.CALLS) build() } }
            s.launch { CarPhone.allowed.collect { if (active) { if (it && mode == Mode.CALLS) CarPhone.send("book"); build() } } }
        }
    }

    override fun onDetachedFromWindow() { scope?.cancel(); scope = null; unask?.invoke(); unask = null; armed = null; super.onDetachedFromWindow() }

    /** Kortet lukkes: ingenting er markert lenger. */
    fun disarm() { unask?.invoke(); unask = null; armed = null }

    private fun look(t: Ambient.Theme) {
        val deep = Ambient.deep(t.dark)
        // Som kort: uten egen bakgrunn – det mørke feltet bak (SoftPanel) tegnes av vinduet rundt, og toner ut mot skjermen
        background = if (full) GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(ColorUtils.blendARGB(deep, t.accent, 0.16f), ColorUtils.blendARGB(deep, Color.WHITE, 0.05f), deep)) else null
        icon.background = rounded(ColorUtils.blendARGB(deep, t.accent, 0.55f), 23)
        icon.visibility = if (full) View.VISIBLE else View.GONE
        dot.visibility = if (full) View.GONE else View.VISIBLE
        title.setTextColor(if (full) Color.WHITE else GREEN)
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, if (full) 24f else 15f)
    }

    /** Hvor stort kortet skal være på en skjerm på [w] × [h]. Gir bredden. */
    fun fit(w: Int, h: Int): Int {
        val cw = if (full) w else if (mode == Mode.CALLS) min((w * 0.66f).toInt(), 900.dp) else min((w * 0.5f).toInt(), 640.dp)
        val ml = if (full) h - 136.dp else (h * 0.84f).toInt() - 104.dp
        if (cw != cardW || ml != maxList) { cardW = cw; maxList = ml; if (active) build() }
        return cw
    }

    fun show(m: Mode) {
        mode = m; active = true; full = CarPhone.fullOn(context)
        if (full) setPadding(48.dp, 22.dp, 48.dp, 20.dp) else setPadding(26.dp, 18.dp, 26.dp, 22.dp)
        look(Ambient.theme.value)
        if (m == Mode.MESSAGES) CarPhone.unread.value = 0 else if (CarPhone.allowed.value) CarPhone.send("book")
        build()
    }

    private fun build() {
        title.text = if (full) mode.title else mode.title.uppercase(Locale.ENGLISH)
        icon.setImageResource(if (mode == Mode.CALLS) R.drawable.ic_phone else R.drawable.ic_sms)
        unask = null
        content.removeAllViews()
        if (!Hub.connected.value || !CarPhone.allowed.value) {
            val list = column()
            list.note(if (!Hub.connected.value) "The phone is not connected"
                else "Not allowed on the phone yet. In CarLink Sender on the phone, tap «Calls and messages in the car» while CarLink is connected.")
            if (mode == Mode.MESSAGES) CarPhone.sms.value.forEach { list.message(it) }
            return
        }
        if (mode == Mode.MESSAGES) {
            val list = column(); val l = CarPhone.sms.value
            if (l.isEmpty()) list.note("No messages since the phone connected")
            l.forEach { list.message(it) }
            return
        }
        val b = CarPhone.book.value ?: run { column().note("Getting the list from the phone …"); return }
        if (b.fav.isEmpty() && b.recent.isEmpty())
            column().note(if (b.permitted) "No favourites or recent calls" else "Allow contacts and call history for CarLink Sender on the phone to see everything here")
        val both = b.fav.isNotEmpty() && b.recent.isNotEmpty()
        if (b.fav.isNotEmpty()) column("Favourites", if (both) FAV_SHARE else 1f).tiles(b.fav, if (both) FAV_SHARE / (FAV_SHARE + 1f) else 1f)
        if (b.recent.isNotEmpty()) column("Recent calls").let { c -> b.recent.forEach { c.person(it) } }
    }

    /** En kolonne som ruller for seg selv. Flere kolonner deler bredden likt. */
    private fun column(head: String? = null, share: Float = 1f): LinearLayout {
        val list = LinearLayout(context).apply { orientation = VERTICAL }
        val col = LinearLayout(context).apply {
            orientation = VERTICAL
            if (head != null) addView(context.label(head, 15f, Color.WHITE).apply { setPadding(6.dp, 4.dp, 0, 2.dp) })
            addView(object : ScrollView(context) {
                override fun onMeasure(ws: Int, hs: Int) = super.onMeasure(ws, MeasureSpec.makeMeasureSpec(maxList, MeasureSpec.AT_MOST))
            }.apply {
                isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER
                isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(28.dp)
                addView(list)
            })
        }
        content.addView(col, LayoutParams(0, LayoutParams.WRAP_CONTENT, share).apply { if (content.childCount > 0) leftMargin = 22.dp })
        return list
    }

    private fun LinearLayout.note(s: String) = addView(context.label(s, 17f, Color.WHITE).apply { setPadding(6.dp, 12.dp, 6.dp, 12.dp) })

    private fun LinearLayout.row(): LinearLayout = LinearLayout(context).also { r ->
        r.orientation = HORIZONTAL; r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(12.dp, 9.dp, 12.dp, 9.dp)
        r.background = rest()
        addView(r, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = 7.dp })
    }

    /** Rad i ro: uten egen flate på kortet (bare en tynn strek under), litt lysere i fullskjerm. */
    private fun rest(): android.graphics.drawable.Drawable =
        if (full) rounded(0x1AFFFFFF, 20)
        else android.graphics.drawable.LayerDrawable(arrayOf(android.graphics.drawable.ColorDrawable(0x2DFFFFFF))).apply { setLayerInset(0, 6.dp, 0, 6.dp, 0); setLayerGravity(0, Gravity.BOTTOM or Gravity.FILL_HORIZONTAL); setLayerHeight(0, 1) }

    private fun wrap() = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)

    private val tints = intArrayOf(0xFF4F7CC4.toInt(), 0xFF3E9B7E.toInt(), 0xFFB0699B.toInt(), 0xFFC0803F.toInt(), 0xFF7E6BC4.toInt(), 0xFF4796AC.toInt())

    private fun avatar(name: String): TextView =
        context.label(name.trim().firstOrNull()?.takeIf { it.isLetter() }?.uppercase() ?: "☎", 18f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; background = rounded(tints[Math.floorMod(name.hashCode(), tints.size)], 21)
        }

    private fun LinearLayout.message(m: CarPhone.Sms) = row().apply {
        addView(avatar(m.from), LayoutParams(42.dp, 42.dp).apply { rightMargin = 14.dp; gravity = Gravity.TOP })
        addView(LinearLayout(context).apply {
            orientation = VERTICAL
            addView(context.label(m.from.ifBlank { "Unknown" }, 17f, Color.WHITE, true))
            addView(context.label(m.text, 18f, Color.WHITE).apply { setPadding(0, 3.dp, 0, 0) })
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(context.label(time(m.at), 14f, Color.WHITE), wrap().apply { leftMargin = 14.dp; gravity = Gravity.TOP })
    }

    /** Favorittene som glassfliser, så mange i bredden som det er plass til. [share] = hvor stor del av kortet de får. */
    private fun LinearLayout.tiles(people: List<CarPhone.Person>, share: Float) {
        val gap = 8.dp
        val w = ((cardW - paddingOfCard() - 22.dp) * share).toInt()
        val cols = ((w + gap) / (104.dp + gap)).coerceIn(2, 8)
        people.chunked(cols).forEach { line ->
            val r = LinearLayout(context).apply { orientation = HORIZONTAL }
            for (i in 0 until cols) {
                val v = line.getOrNull(i)?.let { tile(it) } ?: View(context)
                r.addView(v, LayoutParams(0, 92.dp, 1f).apply { if (i > 0) leftMargin = gap })
            }
            addView(r, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = gap })
        }
    }

    private fun paddingOfCard() = this@PhoneCard.paddingLeft + this@PhoneCard.paddingRight

    private fun glass(top: Int, bottom: Int, edge: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(top, bottom)).apply {
        cornerRadius = 22.dp.toFloat(); setStroke(1.dp, edge)
    }

    /** Én favoritt: første trykk gjør flisen grønn, neste ringer. */
    private fun tile(p: CarPhone.Person): View = LinearLayout(context).also { t ->
        fun rest() = if (full) glass(0x47FFFFFF, 0x12FFFFFF, 0x59FFFFFF) else null
        t.orientation = VERTICAL; t.gravity = Gravity.CENTER
        t.setPadding(8.dp, 8.dp, 8.dp, 8.dp)
        t.background = rest()
        val face = avatar(p.name)
        val phone = ImageView(context).apply { setImageResource(R.drawable.ic_phone); setColorFilter(Color.WHITE); setPadding(9.dp, 9.dp, 9.dp, 9.dp); visibility = View.GONE }
        t.addView(FrameLayout(context).apply { addView(face, FrameLayout.LayoutParams(42.dp, 42.dp)); addView(phone, FrameLayout.LayoutParams(42.dp, 42.dp)) },
            LayoutParams(42.dp, 42.dp))
        t.addView(context.label(p.name, 15f, Color.WHITE, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER; setPadding(0, 5.dp, 0, 0) },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        var asking = false
        t.setOnClickListener {
            if (asking) { armed = null; CarPhone.send("dial", p.number); onClose(); return@setOnClickListener }
            unask?.invoke()
            asking = true
            t.background = glass(0xFF3DB864.toInt(), 0xFF2A8F48.toInt(), 0x80FFFFFF.toInt()); face.visibility = View.INVISIBLE; phone.visibility = View.VISIBLE
            armed = { if (asking && active && t.isAttachedToWindow) { armed = null; CarPhone.send("dial", p.number); onClose() } }
            unask = { asking = false; armed = null; t.background = rest(); face.visibility = View.VISIBLE; phone.visibility = View.GONE }
        }
    }

    private fun LinearLayout.person(p: CarPhone.Person) {
        val r = row()
        r.addView(avatar(p.name), LayoutParams(42.dp, 42.dp).apply { rightMargin = 14.dp })
        r.addView(LinearLayout(context).apply {
            orientation = VERTICAL
            val missed = p.kind == "missed"
            addView(context.label(p.name, 18f, if (missed) 0xFFFF8A80.toInt() else Color.WHITE, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            val kind = when (p.kind) { "missed" -> "↙ Missed"; "out" -> "↗ Outgoing"; "in" -> "↙ Incoming"; else -> "" }
            val sub = listOf(kind, if (p.at > 0) time(p.at) else "").filter { it.isNotEmpty() }.joinToString(" · ")
            if (sub.isNotEmpty()) addView(context.label(sub, 14f, if (missed) 0xFFFF8A80.toInt() else Color.WHITE).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        // Ett ekstra trykk før det ringes, så du ikke ringer noen ved et uhell
        val call = context.label("Call", 17f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; setPadding(24.dp, 9.dp, 24.dp, 9.dp); background = rounded(0xFF2E9E4F.toInt(), 22); visibility = View.GONE
            setOnClickListener { armed = null; CarPhone.send("dial", p.number); onClose() }
        }
        val hint = ImageView(context).apply {
            setImageResource(R.drawable.ic_phone); setColorFilter(0xFF63D184.toInt()); scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(9.dp, 9.dp, 9.dp, 9.dp)
        }
        r.addView(FrameLayout(context).apply {
            addView(hint, FrameLayout.LayoutParams(40.dp, 40.dp, Gravity.CENTER)); addView(call, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }, wrap().apply { leftMargin = 10.dp })
        r.setOnClickListener {
            val open = call.visibility == View.VISIBLE
            unask?.invoke(); unask = null
            if (open) return@setOnClickListener
            call.visibility = View.VISIBLE; hint.visibility = View.GONE; r.background = rounded(0x33FFFFFF, 20)
            armed = { if (call.visibility == View.VISIBLE && active && r.isAttachedToWindow) { armed = null; CarPhone.send("dial", p.number); onClose() } }
            unask = { armed = null; call.visibility = View.GONE; hint.visibility = View.VISIBLE; r.background = rest() }
        }
    }

    private fun time(at: Long): String {
        val d = Calendar.getInstance().apply { timeInMillis = at }; val n = Calendar.getInstance()
        val today = d.get(Calendar.YEAR) == n.get(Calendar.YEAR) && d.get(Calendar.DAY_OF_YEAR) == n.get(Calendar.DAY_OF_YEAR)
        return SimpleDateFormat(if (today) "HH:mm" else "d MMM HH:mm", Locale.ENGLISH).format(Date(at))
    }
}

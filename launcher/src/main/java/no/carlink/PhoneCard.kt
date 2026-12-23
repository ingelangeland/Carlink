package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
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
 * Telefonmenyen (eier, 12. desember): øverst ikon, tittel, hvilken telefon som er koblet til, faner og lukk.
 * «Favourites»: favorittene som kort og siste samtaler; «Contacts»: alle kontaktene med et tastatur ved siden av som søker med T9.
 * «Messages»: samtalene til venstre og meldingene i den valgte til høyre (SMS og chat-apper, med merke for hvor de kommer fra).
 * Første trykk markerer (da kommer den grønne telefonen fram), neste ringer – eller svarknappen på rattet. All tekst i full styrke.
 */
@SuppressLint("ViewConstructor")
class PhoneCard(ctx: Context, private val onClose: () -> Unit) : LinearLayout(ctx) {
    companion object {
        /** Det som er markert akkurat nå: svarknappen på rattet ringer det. */
        @Volatile var armed: (() -> Unit)? = null
        private const val GREEN = 0xFF5ADC8C.toInt()
        private const val CALL_GREEN = 0xFF28AA50.toInt()
        private const val RED = 0xFFFF6B60.toInt()
        private const val BLUE = 0xFF5AA0FF.toInt()
        private const val TILE = 0x1EFFFFFF
        private const val LINE = 0x2DFFFFFF
        /** Så mange kontakter tegnes om gangen (resten finner du med tastaturet). */
        private const val MAX_ROWS = 120

        /** Kortet som sist ble vist (i CarLink eller over en annen app). */
        private var latest = java.lang.ref.WeakReference<PhoneCard>(null)
        /** Står samtalen [conv] åpen på skjermen nå? (Da trengs ikke noe meldingskort.) */
        fun showing(conv: String) = latest.get()?.let {
            it.active && it.mode == Mode.MESSAGES && it.conv == conv && it.isShown && it.windowVisibility == VISIBLE } == true
    }

    enum class Mode(val title: String) { MESSAGES("Messages"), CALLS("Phone"), NOTIFS("Notifications") }
    private enum class Tab { FAVOURITES, CONTACTS }

    var mode = Mode.CALLS; private set
    private var tab = Tab.FAVOURITES
    /** Er kortet framme? (Da regnes meldinger som lest.) */
    var active = false
    private var contentH = 300.dp
    private var cardW = 0
    /** Hele skjermen i stedet for et kort (Settings → Phone). */
    var full = false; private set

    private val icon = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_INSIDE; setPadding(10.dp, 10.dp, 10.dp, 10.dp); setColorFilter(Color.WHITE) }
    private val title = ctx.label("", 22f, Color.WHITE, true)
    private val sub = ctx.label("", 14f, Color.WHITE).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
    /** Toppen: én linje med ikon, tittel og «Connected» – i meldingene også dagen og ringeknappen over samtalen (eier, 13. desember). */
    // Øverst (ikke midtstilt): en midtstilt rad med marg under skyver innholdet opp, og da kuttes toppen av ikonet og knappene
    private val head = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.TOP; isBaselineAligned = false }
    /** Streken under toppen – i meldingene bare under lista til venstre. */
    private val headLine = LinearLayout(ctx).apply { orientation = HORIZONTAL }
    /** Meldinger: dagen for meldingene øverst i samtalen (følger med når du blar), og plassen til ringeknappen. */
    private var dayHead: TextView? = null
    private var callSlot: FrameLayout? = null
    private val tabs = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val content = FrameLayout(ctx)
    /** Lukker markeringen som sist ble valgt. */
    private var unask: (() -> Unit)? = null
    private var scope: CoroutineScope? = null
    /** Det som er tastet på tastaturet. */
    private var typed = ""
    private var list: LinearLayout? = null
    private var listHead: TextView? = null
    private var typedView: TextView? = null
    private var callTyped: TextView? = null
    /** Hvor langt hver liste er rullet (glemmes når kortet lukkes). */
    private val scrolls = HashMap<String, Int>()
    /** Samtalen som er valgt i meldingene. */
    private var conv: String? = null
    /** Fanen i meldingene: SMS eller Messenger. */
    private var messenger = false

    init {
        orientation = VERTICAL
        isClickable = true                      // trykk på kortet skal ikke lukke det
        addView(head, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(headLine, LayoutParams(LayoutParams.MATCH_PARENT, 1))
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    /** Ikon midt på teksten, og «Connected: …» på samme linje som tittelen. */
    private fun titleBlock(): View = LinearLayout(context).apply {
        orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        (icon.parent as? android.view.ViewGroup)?.removeView(icon)
        (title.parent as? android.view.ViewGroup)?.removeView(title)
        (sub.parent as? android.view.ViewGroup)?.removeView(sub)
        addView(icon, LayoutParams(40.dp, 40.dp).apply { rightMargin = 12.dp })
        addView(LinearLayout(context).apply {
            orientation = HORIZONTAL; isBaselineAligned = true
            addView(title)
            addView(sub, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { leftMargin = 12.dp })
        })
    }

    /**
     * Toppen. Telefon: tittel, faner og lukk, med strek under hele bredden.
     * Meldinger (eier, 13. desember): samme fordeling som lista (1) og samtalen (1,3) under; skillestreken går helt opp,
     * over samtalen står dagen i midten og ringeknappen der krysset var. Kortet lukkes med Tilbake/Hjem eller trykk utenfor
     * (på hele skjermen er krysset der fortsatt, ved siden av ringeknappen).
     */
    private fun header() {
        head.removeAllViews(); headLine.removeAllViews(); dayHead = null; callSlot = null
        val gap = 12.dp
        if (mode == Mode.MESSAGES) {
            head.addView(titleBlock(), LayoutParams(0, 40.dp, 1f).apply { bottomMargin = gap })
            head.addView(View(context).apply { setBackgroundColor(LINE) }, LayoutParams(1, LayoutParams.MATCH_PARENT).apply { leftMargin = 18.dp; rightMargin = 18.dp })
            val right = FrameLayout(context)
            dayHead = context.label("", 16f, Color.WHITE, true).apply { gravity = Gravity.CENTER; maxLines = 1 }
            right.addView(dayHead, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL).apply {
                leftMargin = 56.dp; rightMargin = 56.dp })
            val ends = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            callSlot = FrameLayout(context)
            ends.addView(callSlot, LayoutParams(40.dp, 40.dp))
            right.addView(ends, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, 40.dp, Gravity.END or Gravity.CENTER_VERTICAL))
            head.addView(right, LayoutParams(0, 40.dp, 1.3f).apply { bottomMargin = gap })
            headLine.addView(View(context).apply { setBackgroundColor(LINE) }, LayoutParams(0, 1, 1f))
            headLine.addView(View(context).apply { setBackgroundColor(LINE) }, LayoutParams(1, 1).apply { leftMargin = 18.dp; rightMargin = 18.dp })
            headLine.addView(View(context), LayoutParams(0, 1, 1.3f))
            (content.layoutParams as? LayoutParams)?.topMargin = 0
        } else {
            head.addView(titleBlock(), LayoutParams(0, 40.dp, 1f).apply { bottomMargin = gap })
            (tabs.parent as? android.view.ViewGroup)?.removeView(tabs)
            head.addView(tabs, LayoutParams(LayoutParams.WRAP_CONTENT, 40.dp).apply { rightMargin = 16.dp; bottomMargin = gap })
            // Notifikasjoner: «Clear all» der telefonen har fanene
            if (mode == Mode.NOTIFS && CarNotifs.list.value.isNotEmpty()) head.addView(context.label("Clear all", 16f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER; setPadding(20.dp, 0, 20.dp, 0); background = rounded(0x3CFFFFFF, 20)
                setOnClickListener { clearAll() }
            }, LayoutParams(LayoutParams.WRAP_CONTENT, 40.dp).apply { rightMargin = 16.dp; bottomMargin = gap })
            // Ingen kryss (eier, 20. desember 2026): kortet lukkes med Hjem, Meny (Tilbake) eller trykk utenfor
            headLine.addView(View(context).apply { setBackgroundColor(LINE) }, LayoutParams(LayoutParams.MATCH_PARENT, 1))
            (content.layoutParams as? LayoutParams)?.topMargin = gap
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = MainScope().also { s ->
            s.launch { Ambient.theme.collect { look(it) } }
            s.launch { CarPhone.msgs.collect { if (active && mode == Mode.MESSAGES) { CarPhone.readAll(); build() } } }
            s.launch { CarPhone.book.collect { if (active && mode == Mode.CALLS) build() } }
            s.launch { CarNotifs.list.collect { if (active && mode == Mode.NOTIFS) { CarNotifs.readAll(); build() } } }
            s.launch { CarPhone.allowed.collect { if (active) { if (it) CarPhone.requestBook(); build() } } }
            s.launch { Hub.peerName.collect { subtitle() } }
        }
    }

    override fun onDetachedFromWindow() { scope?.cancel(); scope = null; disarm(); super.onDetachedFromWindow() }

    /** Kortet lukkes: ingenting er markert lenger. */
    fun disarm() { unask?.invoke(); unask = null; armed = null }

    private fun look(t: Ambient.Theme) {
        val deep = Ambient.deep(t.dark)
        // Som kort: uten egen bakgrunn – det mørke feltet bak (SoftPanel) tegnes av vinduet rundt, og toner ut mot skjermen
        background = if (full) GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(ColorUtils.blendARGB(deep, t.accent, 0.16f), ColorUtils.blendARGB(deep, Color.WHITE, 0.05f), deep)) else null
        icon.background = rounded(ColorUtils.blendARGB(0xFF1E8C6E.toInt(), t.accent, 0.25f), 20)
    }

    private fun subtitle() {
        val n = Hub.peerName.value
        sub.text = if (!Hub.connected.value) "Not connected" else if (n.isNotBlank()) "Connected: $n" else "Connected"
    }

    /** Hvor stort kortet skal være på en skjerm på [w] × [h]. Gir bredden. */
    fun fit(w: Int, h: Int): Int {
        val cw = if (full) w else min((w * 0.64f).toInt(), 940.dp)
        // Samme høyde som før: kortet må ikke bli høyere enn vinduet (da kuttes toppen). Plassen toppen sparer går til innholdet.
        val ch = if (full) h - 150.dp else (h * 0.84f).toInt() - 110.dp
        if (cw != cardW || ch != contentH) { cardW = cw; contentH = ch; if (active) build() }
        return cw
    }

    /** Simuleringen: kontaktene med [t9] tastet. */
    fun demoContacts(t9: String) { tab = Tab.CONTACTS; typed = t9; build() }

    /** [openAt] = samtalen som skal stå åpen i meldingene (null = den nyeste). */
    fun show(m: Mode, openAt: String? = null) {
        latest = java.lang.ref.WeakReference(this)
        mode = m; active = true; clearing = false; clearGen++; full = CarPhone.fullOn(context)
        tab = Tab.FAVOURITES
        if (full) setPadding(48.dp, 22.dp, 48.dp, 20.dp) else setPadding(6.dp, 4.dp, 6.dp, 4.dp)
        look(Ambient.theme.value)
        if (m == Mode.MESSAGES) { CarPhone.readAll(); conv = openAt; openAt?.let { messenger = CarPhone.isMessenger(it) } } else if (m == Mode.NOTIFS) { CarNotifs.readAll(); openNotif = null }
        else if (CarPhone.allowed.value) CarPhone.requestBook()
        typed = ""; scrolls.clear()
        build()
    }

    // ------------------------------------------------------------------ oppbygging

    private fun build() {
        if (clearing) return
        title.text = mode.title
        icon.setImageResource(when (mode) { Mode.CALLS -> R.drawable.ic_phone; Mode.NOTIFS -> R.drawable.ic_bell; else -> R.drawable.ic_sms })
        subtitle()
        buildTabs()
        header()
        disarm()
        content.removeAllViews(); list = null; listHead = null; typedView = null; callTyped = null
        val box = LinearLayout(context).apply { orientation = HORIZONTAL }
        content.addView(box, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, contentH))
        if (mode == Mode.NOTIFS) { notifs(box); return }
        if (!Hub.connected.value && CarPhone.book.value == null && CarPhone.msgs.value.isEmpty()) { box.note("The phone is not connected"); return }
        if (mode == Mode.MESSAGES) { messages(box); return }
        if (!CarPhone.allowed.value && CarPhone.book.value == null) {
            box.note("Not allowed on the phone yet. In CarLink Sender on the phone, tap «Calls and messages in the car» while CarLink is connected."); return
        }
        val b = CarPhone.book.value ?: run { box.note("Getting the lists from the phone …"); return }
        if (tab == Tab.FAVOURITES) favourites(box, b) else contacts(box, b)
    }

    private fun buildTabs() {
        tabs.removeAllViews()
        if (mode != Mode.CALLS) return
        for ((t, name) in listOf(Tab.FAVOURITES to "★  Favourites", Tab.CONTACTS to "Contacts")) {
            tabs.addView(context.label(name, 16f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER; setPadding(20.dp, 9.dp, 20.dp, 9.dp)
                background = if (t == tab) rounded(0x3CFFFFFF, 20) else null
                setOnClickListener { if (tab != t) { tab = t; typed = ""; build() } }
            }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { leftMargin = 6.dp })
        }
    }

    private fun LinearLayout.note(s: String) = addView(context.label(s, 17f, Color.WHITE).apply { setPadding(6.dp, 12.dp, 6.dp, 12.dp) },
        LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

    /** En kolonne med overskrift og en liste som ruller for seg selv. */
    private fun LinearLayout.column(head: String?, weight: Float, left: Int = 0, top: Int = 0): kotlin.Pair<TextView?, LinearLayout> {
        val inner = LinearLayout(context).apply { orientation = VERTICAL }
        val h = head?.let { context.label(it, 13f, Color.WHITE, true).apply { setPadding(4.dp, 0, 0, 6.dp); letterSpacing = 0.04f } }
        addView(LinearLayout(context).apply {
            orientation = VERTICAL
            h?.let { addView(it) }
            // Lista står der du var når kortet bygges på nytt (f.eks. når du trykker på en samtale), til du lukker det (eier, 12. desember)
            val key = "$mode/$tab/$messenger/${head ?: "list"}"
            val sv = ScrollView(context).apply {
                isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER
                isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(24.dp)
                addView(inner)
            }
            // Til toppen
            val top = context.label("↑  Top", 15f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER; setPadding(14.dp, 0, 14.dp, 0); background = rounded(0x66333333, 18); visibility = GONE
                setOnClickListener { sv.smoothScrollTo(0, 0) }
            }
            sv.setOnScrollChangeListener { _, _, y, _, _ -> scrolls[key] = y; top.visibility = if (y > 60.dp) VISIBLE else GONE }
            scrolls[key]?.takeIf { it > 0 }?.let { y -> sv.post { sv.scrollTo(0, y) } }
            addView(FrameLayout(context).apply {
                addView(sv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                addView(top, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, 36.dp, Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, 8.dp, 8.dp) })
            }, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        }, LayoutParams(0, LayoutParams.MATCH_PARENT, weight).apply { leftMargin = left; topMargin = top })
        return h to inner
    }

    private fun LinearLayout.divider() = addView(View(context).apply { setBackgroundColor(LINE) },
        LayoutParams(1, LayoutParams.MATCH_PARENT).apply { leftMargin = 18.dp; rightMargin = 18.dp })

    // ------------------------------------------------------------------ Favourites

    private fun favourites(box: LinearLayout, b: CarPhone.Book) {
        if (b.fav.isEmpty() && b.recent.isEmpty()) {
            box.note(if (b.permitted) "No favourites or recent calls" else "Allow contacts and call history for CarLink Sender on the phone to see everything here"); return
        }
        if (b.fav.isNotEmpty()) {
            val (_, col) = box.column("FAVOURITES", 1.35f)
            // Tre i bredden ved siden av siste samtaler, fem når kortene har hele bredden
            val cols = if (b.recent.isEmpty()) 5 else 3
            b.fav.chunked(cols).forEach { line ->
                col.addView(LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    for (i in 0 until cols) addView(line.getOrNull(i)?.let { tile(it) } ?: View(context),
                        LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { if (i > 0) leftMargin = 10.dp })
                }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10.dp })
            }
        }
        if (b.fav.isNotEmpty() && b.recent.isNotEmpty()) box.divider()
        if (b.recent.isNotEmpty()) { val (_, col) = box.column("RECENT CALLS", 1f); b.recent.forEach { col.recent(it) } }
    }

    /** Én favoritt som kort: bokstav, navn og type. Den grønne telefonen kommer når kortet er markert. */
    private fun tile(p: CarPhone.Person): View = FrameLayout(context).also { t ->
        val rest = rounded(TILE, 16)
        t.background = rest
        t.setPadding(10.dp, 10.dp, 10.dp, 10.dp)
        val call = callButton(36)
        t.addView(LinearLayout(context).apply {
            orientation = VERTICAL
            addView(avatar(p.name, 40), LayoutParams(40.dp, 40.dp))
            addView(context.label(p.name, 15f, Color.WHITE, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPadding(0, 8.dp, 0, 0) })
            addView(context.label(p.type.ifBlank { "Phone" }, 13f, Color.WHITE).apply { maxLines = 1 })
        })
        t.addView(call, FrameLayout.LayoutParams(36.dp, 36.dp, Gravity.TOP or Gravity.END))
        mark(t, call, p.number, { t.background = rounded(0xFF2A8F4C.toInt(), 16) }, { t.background = rest })
    }

    /** Én rad i siste samtaler: telefon med pil (inn/ut) eller kryss (ubesvart), navn, type og tid. */
    private fun LinearLayout.recent(p: CarPhone.Person) {
        val missed = p.kind == "missed"
        val r = row()
        r.addView(CallKindIcon(context, p.kind), LayoutParams(34.dp, 34.dp).apply { rightMargin = 12.dp })
        r.addView(LinearLayout(context).apply {
            orientation = VERTICAL
            addView(context.label(p.name, 17f, if (missed) RED else Color.WHITE, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            val kind = when (p.kind) { "missed" -> "Missed"; "out" -> "Outgoing"; "in" -> "Incoming"; else -> "" }
            val s = listOf(kind, if (p.at > 0) time(p.at) else "").filter { it.isNotEmpty() }.joinToString(" · ")
            if (s.isNotEmpty()) addView(context.label(s, 13f, if (missed) RED else Color.WHITE).apply { maxLines = 1 })
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        val call = callButton(36)
        r.addView(call, LayoutParams(36.dp, 36.dp).apply { leftMargin = 8.dp })
        mark(r, call, p.number, { r.background = selected() }, { r.background = line() })
    }

    // ------------------------------------------------------------------ Contacts + tastatur

    private fun contacts(box: LinearLayout, b: CarPhone.Book) {
        val (h, col) = box.column("", 1.4f)
        listHead = h; list = col
        box.divider()
        box.addView(keypad(), LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        fillContacts()
    }

    /** Nytt søk: kontaktlista fra toppen. */
    private fun toTop() { scrolls.keys.removeAll { it.startsWith("$mode/${Tab.CONTACTS}") }; (list?.parent as? ScrollView)?.scrollTo(0, 0) }

    private fun fillContacts() {
        val b = CarPhone.book.value ?: return
        val col = list ?: return
        disarm(); col.removeAllViews()
        val all = b.contacts.ifEmpty { (b.fav + b.recent).distinctBy { it.number } }
        val hits = if (typed.isEmpty()) all else all.filter { T9.matches(it.name, it.number, typed) }
        listHead?.text = when {
            all.isEmpty() -> if (b.permitted) "NO CONTACTS" else "ALLOW CONTACTS FOR CARLINK SENDER ON THE PHONE"
            typed.isEmpty() -> "${all.size} CONTACTS"
            else -> "${hits.size} ${if (hits.size == 1) "CONTACT MATCHES" else "CONTACTS MATCH"}  ·  $typed"
        }
        hits.take(MAX_ROWS).forEach { col.contact(it) }
        if (hits.size > MAX_ROWS) col.addView(context.label("Type on the keypad to find the others", 14f, Color.WHITE).apply { setPadding(6.dp, 12.dp, 6.dp, 6.dp) })
        typedView?.text = typed
        callTyped?.let { it.visibility = if (typed.isEmpty()) INVISIBLE else VISIBLE }
    }

    private fun LinearLayout.contact(p: CarPhone.Person) {
        val r = row()
        r.addView(avatar(p.name, 38), LayoutParams(38.dp, 38.dp).apply { rightMargin = 12.dp })
        r.addView(LinearLayout(context).apply {
            orientation = VERTICAL
            addView(context.label(hit(p.name, T9.nameHit(p.name, typed)), 17f, Color.WHITE, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            val pre = if (p.type.isNotBlank()) "${p.type} · " else ""
            val nh = T9.numberHit(p.number, typed)?.let { (it.first + pre.length)..(it.last + pre.length) }
            addView(context.label(hit(pre + p.number, nh), 13f, Color.WHITE).apply { maxLines = 1 })
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        val call = callButton(36)
        r.addView(call, LayoutParams(36.dp, 36.dp).apply { leftMargin = 8.dp })
        mark(r, call, p.number, { r.background = selected() }, { r.background = line() })
    }

    /** Det som passer med det som er tastet, i grønt (fet). */
    private fun hit(text: String, range: IntRange?): CharSequence {
        if (range == null || range.last >= text.length) return text
        return SpannableString(text).apply { setSpan(ForegroundColorSpan(GREEN), range.first, range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }

    private fun keypad(): View = LinearLayout(context).apply {
        orientation = VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
        val shown = context.label(typed, 26f, Color.WHITE).apply { maxLines = 1; gravity = Gravity.CENTER_VERTICAL }
        typedView = shown
        addView(LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(shown, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            addView(Backspace(context).apply {
                setOnClickListener { if (typed.isNotEmpty()) { typed = typed.dropLast(1); toTop(); fillContacts() } }
                setOnLongClickListener { typed = ""; toTop(); fillContacts(); true }
            }, LayoutParams(44.dp, 36.dp))
            // Ringer det som er tastet – oppe ved nummeret, så tastene kan fylle hele høyden under (eier, 12. desember)
            callTyped = context.label("Call", 17f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER; setPadding(18.dp, 0, 18.dp, 0); background = rounded(CALL_GREEN, 19)
                visibility = if (typed.isEmpty()) INVISIBLE else VISIBLE
                setOnClickListener { if (typed.isNotEmpty()) { armed = null; CarPhone.send("dial", typed, typed = true); onClose() } }
            }
            addView(callTyped, LayoutParams(LayoutParams.WRAP_CONTENT, 38.dp).apply { leftMargin = 8.dp })
        }, LayoutParams(LayoutParams.MATCH_PARENT, 40.dp).apply { bottomMargin = 8.dp })
        val keys = listOf("1" to "", "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO", "7" to "PQRS", "8" to "TUV", "9" to "WXYZ",
            "*" to "", "0" to "+", "#" to "")
        // Tastene fyller hele høyden (eier, 12. desember); tall og bokstaver tilpasses høyden, så ingenting kuttes
        val keyDp = (contentH - 40.dp - 8.dp - 4 * 6.dp) / 4 / Ui.density
        val digitSp = (keyDp * 0.42f).coerceIn(14f, 26f); val lettersSp = (keyDp * 0.2f).coerceIn(8f, 12f)
        val showLetters = keyDp >= 30f
        keys.chunked(3).forEach { line ->
            addView(LinearLayout(context).apply {
                orientation = HORIZONTAL
                line.forEachIndexed { i, (d, letters) ->
                    addView(LinearLayout(context).apply {
                        orientation = VERTICAL; gravity = Gravity.CENTER
                        background = rounded(TILE, 29)
                        addView(context.label(d, digitSp, Color.WHITE, true).apply { gravity = Gravity.CENTER; includeFontPadding = false })
                        if (letters.isNotEmpty() && showLetters) addView(context.label(letters, lettersSp, Color.WHITE).apply {
                            gravity = Gravity.CENTER; includeFontPadding = false; setPadding(0, 1.dp, 0, 0)
                        })
                        setOnClickListener { if (typed.length < 20) { typed += d; toTop(); fillContacts() } }
                        if (d == "0") setOnLongClickListener { if (typed.length < 20) { typed += "+"; toTop(); fillContacts() }; true }
                    }, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { if (i > 0) leftMargin = 8.dp })
                }
            }, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply { bottomMargin = 6.dp })
        }
    }

    // ------------------------------------------------------------------ Messages

    private fun messages(box: LinearLayout) {
        val t0 = android.os.SystemClock.uptimeMillis()
        messagesInner(box)
        // Testversjon 2 (bil-økten): hvor lang tid det tar å bygge meldingene og få dem på skjermen (de første 12 gangene)
        if (perfLogs++ < 12) {
            val built = android.os.SystemClock.uptimeMillis() - t0
            val ch = android.view.Choreographer.getInstance()
            ch.postFrameCallback { ch.postFrameCallback {
                AppLog.i("perf", "messages: built in $built ms (${CarPhone.msgs.value.size} messages, $lastConvs conversations, $lastBubbles bubbles), " +
                    "on screen after ${android.os.SystemClock.uptimeMillis() - t0} ms")
            } }
        }
    }
    private var perfLogs = 0
    private var rowsGen = 0
    private var lastConvs = 0
    private var lastBubbles = 0

    private fun messagesInner(box: LinearLayout) {
        val all = CarPhone.convs()
        val convs = all.filter { CarPhone.isMessenger(it.key) == messenger }
        if (all.isEmpty() && !CarPhone.allowed.value) {
            box.note("Not allowed on the phone yet. In CarLink Sender on the phone, tap «Calls and messages in the car» while CarLink is connected."); return
        }
        // Skillestreken går helt opp i toppen, så lista og samtalen begynner litt under streken under toppen
        val (_, left) = box.column(null, 1f, top = 12.dp)
        left.addView(LinearLayout(context).apply {
            orientation = HORIZONTAL
            for ((m, name) in listOf(false to "SMS", true to "Messenger")) addView(context.label(name, 15f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER; setPadding(18.dp, 7.dp, 18.dp, 7.dp)
                background = if (m == messenger) rounded(0x3CFFFFFF, 18) else null
                val news = all.any { it.unread && CarPhone.isMessenger(it.key) == m }
                if (news && m != messenger) text = "$name  •"
                setOnClickListener { if (messenger != m) { messenger = m; conv = null; build() } }
            }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { rightMargin = 6.dp })
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { bottomMargin = 8.dp })
        if (convs.isEmpty()) { left.note(if (messenger) "No Messenger messages yet" else "No messages yet"); return }
        lastConvs = convs.size
        val chosen = convs.firstOrNull { it.key == conv } ?: convs.first()
        conv = chosen.key
        // De som får plass på skjermen først, resten 8 om gangen i de neste bildene: lista kommer opp med en gang (bil-økten
        // 20. desember: 56 samtaler tok 170–280 ms å bygge før noe ble vist). Står lista rullet ned, bygges alt med en gang som før.
        val first = if ((scrolls["$mode/$tab/$messenger/list"] ?: 0) > 0) convs.size else 12
        convs.take(first).forEach { c -> left.convRow(c, c.key == chosen.key) }
        if (convs.size > first) {
            val gen = ++rowsGen
            var next = first
            val ch = android.view.Choreographer.getInstance()
            fun more() {
                if (gen != rowsGen || !left.isAttachedToWindow) return
                convs.subList(next, minOf(next + 8, convs.size)).forEach { c -> left.convRow(c, c.key == chosen.key) }
                next += 8
                if (next < convs.size) ch.postFrameCallback { left.post { more() } }
            }
            ch.postFrameCallback { left.post { more() } }
        }
        box.divider()
        box.addView(thread(chosen), LayoutParams(0, LayoutParams.MATCH_PARENT, 1.3f).apply { topMargin = 12.dp })
        callSlot?.let { slot -> if (chosen.number.isNotBlank()) slot.addView(threadCall(chosen), FrameLayout.LayoutParams(40.dp, 40.dp)) }
    }

    private fun LinearLayout.convRow(c: CarPhone.Conv, on: Boolean) {
        val r = row()
        if (on) r.background = selected()
        r.addView(avatar(c.title, 40), LayoutParams(40.dp, 40.dp).apply { rightMargin = 12.dp })
        r.addView(LinearLayout(context).apply {
            orientation = VERTICAL
            addView(LinearLayout(context).apply {
                orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(context.label(c.title.ifBlank { "Unknown" }, 17f, Color.WHITE, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END },
                    LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
                addView(context.label(time(c.last.at), 12f, Color.WHITE), LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { leftMargin = 8.dp })
            })
            addView(LinearLayout(context).apply {
                orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                if (c.app != "SMS" && !CarPhone.isMessenger(c.key)) addView(appChip(c.app), LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { rightMargin = 6.dp })
                addView(context.label((if (c.last.me) "You: " else "") + c.last.text.replace('\n', ' '), 14f, Color.WHITE).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END },
                    LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
                if (c.unread) addView(View(context).apply { background = rounded(GREEN, 5) }, LayoutParams(10.dp, 10.dp).apply { leftMargin = 8.dp })
            })
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        r.setOnClickListener { if (conv != c.key) { conv = c.key; build() } }
    }

    /** Hvor meldingen kommer fra (WhatsApp, Messenger …). SMS har ikke noe merke. */
    private fun appChip(app: String) = context.label(app, 11f, Color.WHITE, true).apply {
        setPadding(7.dp, 1.dp, 7.dp, 1.dp); background = rounded(0x40FFFFFF, 8); maxLines = 1
    }

    /** Meldingene i én samtale, som bobler: dine til høyre i grønt, de andres til venstre. Nyeste nederst. */
    /** Ringeknappen øverst til høyre. Samme regel som i telefonmenyen: første trykk markerer (grønn), neste – eller svarknappen på rattet – ringer. */
    private fun threadCall(c: CarPhone.Conv): View {
        val call = callButton(40).apply { visibility = VISIBLE; background = rounded(TILE, 20) }
        var asking = false
        call.setOnClickListener {
            if (asking) { armed = null; CarPhone.send("dial", c.number); onClose(); return@setOnClickListener }
            unask?.invoke(); asking = true; call.background = rounded(CALL_GREEN, 20)
            armed = { if (asking && active && call.isAttachedToWindow) { armed = null; CarPhone.send("dial", c.number); onClose() } }
            unask = { asking = false; armed = null; call.background = rounded(TILE, 20) }
        }
        return call
    }

    private fun thread(c: CarPhone.Conv): View = LinearLayout(context).apply {
        orientation = VERTICAL
        val bubbles = LinearLayout(context).apply { orientation = VERTICAL }
        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER; isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(24.dp)
            addView(bubbles)
        }
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        var day = ""
        // Dagen står i toppen og følger med når du blar; inne i samtalen står bare skiftet til en ny dag
        val days = ArrayList<kotlin.Pair<View, String>>()
        val shown = CarPhone.msgs.value.filter { it.conv == c.key }.sortedBy { it.at }.takeLast(60)
        lastBubbles = shown.size
        shown.forEach { m ->
            val d = dayName(m.at)
            if (d != day) {
                if (day.isNotEmpty()) bubbles.addView(context.label(d, 12f, Color.WHITE, true).apply { gravity = Gravity.CENTER; setPadding(0, 6.dp, 0, 4.dp) },
                    LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
                day = d
            }
            bubbles.addView(LinearLayout(context).apply {
                days.add(this to d)
                orientation = VERTICAL; gravity = if (m.me) Gravity.END else Gravity.START
                if (!m.me && m.from.isNotBlank() && m.from != c.title) addView(context.label(m.from, 12f, Color.WHITE, true).apply { setPadding(6.dp, 0, 6.dp, 1.dp) })
                addView(context.label(m.text, 16f, Color.WHITE).apply {
                    setPadding(14.dp, 9.dp, 14.dp, 9.dp); maxWidth = (cardW * 0.42f).toInt()
                    background = rounded(if (m.me) 0xFF23784F.toInt() else 0x2DFFFFFF, 18)
                }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
                addView(context.label(time(m.at, clockOnly = true), 11f, Color.WHITE).apply { setPadding(6.dp, 2.dp, 6.dp, 0) }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { bottomMargin = 6.dp })
        }
        val showDay = { y: Int -> dayHead?.text = days.lastOrNull { it.first.top <= y + 8.dp }?.second ?: days.firstOrNull()?.second ?: "" }
        scroll.setOnScrollChangeListener { _, _, y, _, _ -> showDay(y) }
        dayHead?.text = days.lastOrNull()?.second ?: ""
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN); scroll.post { showDay(scroll.scrollY) } }
    }

    // ------------------------------------------------------------------ Notifications

    /** Notifikasjonen som er åpnet (hele teksten vises). */
    private var openNotif: String? = null

    /** Alle notifikasjoner fra telefonen som ikke er meldinger, nyeste øverst. Trykk viser hele teksten og «Hide <app>». */
    private fun notifs(box: LinearLayout) {
        notifCol = null
        val all = CarNotifs.list.value
        if (all.isEmpty()) {
            box.note(if (!Hub.connected.value) "The phone is not connected" else "No notifications"); return
        }
        val (_, col) = box.column(null, 1f)
        notifCol = col
        all.forEach { n -> col.notifRow(n, n.id == openNotif) }
    }

    private var notifCol: LinearLayout? = null
    /** «Clear all» er trykket og radene glir ut: ikke bygg lista på nytt imens. */
    private var clearing = false
    private var clearGen = 0

    /**
     * «Clear all» (eier, 19. desember, forslag C): radene du ser glir ut til høyre og tones bort én etter én, nederste først,
     * og lista lukker seg bak hver rad (ca. 1 s i alt). Så er alle fjernet, og vinduet lukkes til hjemmeskjermen.
     */
    private fun clearAll() {
        if (clearing) return
        val col = notifCol ?: run { CarNotifs.clear(); build(); return }
        clearing = true
        val gen = ++clearGen
        val sv = col.parent as? ScrollView
        val top = sv?.scrollY ?: 0
        val bottom = top + (sv?.height ?: col.height)
        val rows = (0 until col.childCount).map { col.getChildAt(it) }.filter { it.bottom > top && it.top < bottom }.reversed()
        val step = if (rows.size > 1) minOf(160L, 520L / (rows.size - 1)) else 0L
        val dur = 300L
        val shut = 180L    // lista begynner å lukke seg når raden er godt på vei ut
        rows.forEachIndexed { i, r ->
            r.animate().translationX(r.width * 1.1f).alpha(0f).setStartDelay(i * step).setDuration(dur)
                .setInterpolator(android.view.animation.AccelerateInterpolator(1.2f)).start()
            val h0 = r.height
            android.animation.ValueAnimator.ofInt(h0, 0).apply {
                startDelay = i * step + shut; duration = dur
                interpolator = android.view.animation.DecelerateInterpolator()
                addUpdateListener { a -> r.layoutParams?.let { lp -> lp.height = a.animatedValue as Int; r.layoutParams = lp } }
                start()
            }
        }
        val end = (rows.size - 1).coerceAtLeast(0) * step + shut + dur + 60
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            CarNotifs.clear()
            if (gen != clearGen) return@postDelayed   // vinduet ble åpnet på nytt imens: bare tøm lista
            clearing = false
            if (active && mode == Mode.NOTIFS) onClose()
        }, end)
    }

    private fun LinearLayout.notifRow(n: CarNotifs.Notif, open: Boolean) {
        val r = row()
        if (open) r.background = selected()
        // Appens eget ikon fra telefonen (3.2.0), ellers bokstaven som før
        val icon = AppIcons.get(context, n.pkg)
        r.addView(if (icon != null) android.widget.ImageView(context).apply {
            setImageBitmap(icon); scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            background = rounded(0x33FFFFFF, 11); clipToOutline = true; setPadding(4.dp, 4.dp, 4.dp, 4.dp)
        } else avatar(n.app, 44), LayoutParams(44.dp, 44.dp).apply { rightMargin = 14.dp })
        r.addView(LinearLayout(context).apply {
            orientation = VERTICAL
            addView(LinearLayout(context).apply {
                orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(context.label(n.app, 12f, Color.WHITE, true).apply { maxLines = 1 }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
                addView(context.label(time(n.at), 12f, Color.WHITE), LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { leftMargin = 8.dp })
            })
            addView(LinearLayout(context).apply {
                orientation = if (open) VERTICAL else HORIZONTAL
                if (n.title.isNotBlank()) addView(context.label(n.title, 17f, Color.WHITE, true).apply { maxLines = if (open) 3 else 1; ellipsize = TextUtils.TruncateAt.END },
                    LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { if (!open) rightMargin = 12.dp })
                addView(context.label(n.text.replace('\n', if (open) '\n' else ' '), 15f, Color.WHITE).apply { maxLines = if (open) 12 else 1; ellipsize = TextUtils.TruncateAt.END },
                    LayoutParams(if (open) LayoutParams.MATCH_PARENT else 0, LayoutParams.WRAP_CONTENT, if (open) 0f else 1f))
            })
            if (open) addView(LinearLayout(context).apply {
                orientation = HORIZONTAL
                addView(context.label("Remove", 14f, Color.WHITE, true).apply {
                    gravity = Gravity.CENTER; setPadding(16.dp, 7.dp, 16.dp, 7.dp); background = rounded(TILE, 16)
                    setOnClickListener { openNotif = null; CarNotifs.dismiss(n.id) }
                })
                addView(context.label("Hide ${n.app}", 14f, Color.WHITE, true).apply {
                    gravity = Gravity.CENTER; setPadding(16.dp, 7.dp, 16.dp, 7.dp); background = rounded(TILE, 16)
                    setOnClickListener { openNotif = null; CarNotifs.hide(context, n.pkg) }
                }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { leftMargin = 10.dp })
            }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = 8.dp })
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        r.setOnClickListener { openNotif = if (open) null else n.id; build() }
    }

    // ------------------------------------------------------------------ felles

    /** Rad i ro: ingen egen flate, bare en tynn strek under. */
    private fun line(): Drawable = LayerDrawable(arrayOf(ColorDrawable(LINE))).apply {
        setLayerGravity(0, Gravity.BOTTOM or Gravity.FILL_HORIZONTAL); setLayerHeight(0, 1)
    }
    private fun selected(): Drawable = rounded(0x33FFFFFF, 16)

    private fun LinearLayout.row(): LinearLayout = LinearLayout(context).also { r ->
        r.orientation = HORIZONTAL; r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(10.dp, 9.dp, 10.dp, 9.dp)
        r.background = line()
        addView(r, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    /** Grønn rund telefonknapp – skjult til raden eller kortet er markert. */
    private fun callButton(size: Int) = ImageView(context).apply {
        setImageResource(R.drawable.ic_phone); setColorFilter(Color.WHITE); scaleType = ImageView.ScaleType.CENTER_INSIDE
        val pad = size.dp / 4; setPadding(pad, pad, pad, pad)
        background = rounded(CALL_GREEN, size / 2); visibility = INVISIBLE
    }

    /** Første trykk markerer (grønn telefon fram), neste ringer – eller svarknappen på rattet. Bare én markert om gangen. */
    private fun mark(v: View, call: View, number: String, on: () -> Unit, off: () -> Unit) {
        var asking = false
        val dial = { armed = null; CarPhone.send("dial", number); onClose() }
        call.setOnClickListener { if (asking) dial() }
        v.setOnClickListener {
            if (asking) { dial(); return@setOnClickListener }
            unask?.invoke()
            asking = true; on(); call.visibility = VISIBLE
            armed = { if (asking && active && v.isAttachedToWindow) dial() }
            unask = { asking = false; armed = null; off(); call.visibility = INVISIBLE }
        }
    }

    private val tints = intArrayOf(0xFF4F7CC4.toInt(), 0xFF3E9B7E.toInt(), 0xFFB0699B.toInt(), 0xFFC0803F.toInt(), 0xFF7E6BC4.toInt(), 0xFF4796AC.toInt())

    private fun avatar(name: String, size: Int): TextView =
        context.label(name.trim().firstOrNull()?.takeIf { it.isLetter() }?.uppercase() ?: "☎", size * 0.42f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; background = rounded(tints[Math.floorMod(name.hashCode(), tints.size)], size / 2)
        }

    private fun time(at: Long, clockOnly: Boolean = false): String {
        val d = Calendar.getInstance().apply { timeInMillis = at }; val n = Calendar.getInstance()
        val today = d.get(Calendar.YEAR) == n.get(Calendar.YEAR) && d.get(Calendar.DAY_OF_YEAR) == n.get(Calendar.DAY_OF_YEAR)
        return fmt(if (today || clockOnly) "HH:mm" else "d MMM HH:mm").format(Date(at))
    }

    private fun dayName(at: Long): String {
        val d = Calendar.getInstance().apply { timeInMillis = at }; val n = Calendar.getInstance()
        if (d.get(Calendar.YEAR) == n.get(Calendar.YEAR)) {
            val diff = n.get(Calendar.DAY_OF_YEAR) - d.get(Calendar.DAY_OF_YEAR)
            if (diff == 0) return "Today"
            if (diff == 1) return "Yesterday"
        }
        return fmt("EEEE d MMMM").format(Date(at))
    }

    /**
     * Datoformatene lages én gang (før: et nytt for hver melding og hver rad, flere hundre når meldingene åpnes). Samme tekst:
     * lages på nytt hvis tidssonen er endret, siden et format husker tidssonen det ble laget i. Bare på skjermtråden.
     */
    private fun fmt(pattern: String): SimpleDateFormat {
        val tz = java.util.TimeZone.getDefault().id
        if (tz != fmtTz) { fmts.clear(); fmtTz = tz }
        return fmts.getOrPut(pattern) { SimpleDateFormat(pattern, Locale.ENGLISH) }
    }
    private var fmtTz = ""
    private val fmts = HashMap<String, SimpleDateFormat>()

    /** Telefonrør i fargen for samtalen, med en liten pil inn (grønn), ut (blå) eller et kryss (rød, ubesvart). */
    private class CallKindIcon(ctx: Context, private val kind: String) : View(ctx) {
        private val color = when (kind) { "missed" -> RED; "out" -> BLUE; else -> GREEN }
        private val phone = ContextCompat.getDrawable(ctx, R.drawable.ic_phone)?.mutate()?.apply { setTint(color) }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).also { it.color = color; it.style = Paint.Style.STROKE; it.strokeCap = Paint.Cap.ROUND; it.strokeJoin = Paint.Join.ROUND }
        private val path = Path()
        /**
         * Stil 4 (eier, 13. desember): fylt telefonrør med pil øverst til høyre – ↙ inn (grønn), ↗ ut (blå) – og for ubesvart et
         * liggende rør (som «legg på») med den klassiske V-pila over (rød).
         */
        override fun onDraw(c: Canvas) {
            val s = min(width, height).toFloat()
            val ox = (width - s) / 2f; val oy = (height - s) / 2f
            c.save(); c.translate(ox, oy)
            p.strokeWidth = s * 0.09f
            val head = s * 0.2f
            path.reset()
            if (kind == "missed") {
                // Liggende rør: telefonikonet dreid 135°, nederst
                val sz = s * 0.78f; val cx = s * 0.5f; val cy = s * 0.7f
                c.save(); c.rotate(135f, cx, cy)
                phone?.setBounds((cx - sz / 2).toInt(), (cy - sz / 2).toInt(), (cx + sz / 2).toInt(), (cy + sz / 2).toInt()); phone?.draw(c)
                c.restore()
                // V-pil over: ned, knekk, opp til høyre med pilspiss
                val x0 = s * 0.16f; val y0 = s * 0.08f; val xm = s * 0.46f; val ym = s * 0.36f; val x1 = s * 0.88f; val y1 = s * 0.06f
                path.moveTo(x0, y0); path.lineTo(xm, ym); path.lineTo(x1, y1)
                path.moveTo(x1 - head, y1); path.lineTo(x1, y1); path.lineTo(x1, y1 + head)
            } else {
                phone?.setBounds(0, (s * 0.25f).toInt(), (s * 0.75f).toInt(), s.toInt()); phone?.draw(c)
                val ax0 = s * 0.56f; val ay0 = s * 0.44f; val ax1 = s * 0.94f; val ay1 = s * 0.06f
                if (kind == "out") {
                    path.moveTo(ax0, ay0); path.lineTo(ax1, ay1)
                    path.moveTo(ax1 - head, ay1); path.lineTo(ax1, ay1); path.lineTo(ax1, ay1 + head)
                } else {
                    path.moveTo(ax1, ay1); path.lineTo(ax0, ay0)
                    path.moveTo(ax0, ay0 - head); path.lineTo(ax0, ay0); path.lineTo(ax0 + head, ay0)
                }
            }
            c.drawPath(path, p)
            c.restore()
        }
    }

    /** Slett-tasten på tastaturet (langt trykk sletter alt). */
    private class Backspace(ctx: Context) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
        private val path = Path()
        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat(); val s = min(w, h) * 0.62f
            val cx = w / 2; val cy = h / 2
            p.strokeWidth = s * 0.08f
            path.reset()
            path.moveTo(cx - s * 0.6f, cy); path.lineTo(cx - s * 0.25f, cy - s * 0.38f); path.lineTo(cx + s * 0.6f, cy - s * 0.38f)
            path.lineTo(cx + s * 0.6f, cy + s * 0.38f); path.lineTo(cx - s * 0.25f, cy + s * 0.38f); path.close()
            c.drawPath(path, p)
            c.drawLine(cx - s * 0.05f, cy - s * 0.17f, cx + s * 0.3f, cy + s * 0.17f, p)
            c.drawLine(cx + s * 0.3f, cy - s * 0.17f, cx - s * 0.05f, cy + s * 0.17f, p)
        }
    }
}

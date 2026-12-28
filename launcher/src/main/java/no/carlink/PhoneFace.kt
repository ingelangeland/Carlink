package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import no.carlink.PhoneLook.Rows
import no.carlink.PhoneSkin.Face
import no.carlink.PhoneSkin.Line
import no.carlink.PhoneSkin.Press
import no.carlink.PhoneSkin.Still
import no.carlink.PhoneSkin.Word
import no.carlink.PhoneSkin.widest
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min

/**
 * Telefon, meldinger og varsellista slik de ser ut i Showroom og «Classic, new menu» (kombo 3 B, PLAN 2.62). [card] eier alt som huskes og alt
 * trykkene gjør; her er bare tegningen og plassene. Mål på tegningen (1920 × 720), regnet fra skjermkanten.
 */
@SuppressLint("ViewConstructor")
class PhoneFace(ctx: Context, private val card: PhoneCard) : FrameLayout(ctx) {
    private val u = PhoneSkin.scale(ctx)
    /** Tekststørrelsen eieren har valgt. */
    private val chosen = UiScale.factor(ctx)
    private val big = PhoneLook.big(chosen)
    private var full = false
    private var sheet = PhoneLook.sheet(false)
    private var f = chosen
    private var glass: PhoneSkin.Glass? = null
    private var made = 0
    private var head: Press? = null
    private var title = ""; private var under = ""
    /** Så langt til høyre toppen har plass (der fanene begynner). */
    private var headTo = 0f
    /** Kontaktene og linjen over dem. */
    private var list: LinearLayout? = null
    private var over: Still? = null; private var overText = ""
    private var typed: Still? = null; private var call: Press? = null
    private val scrollers = ArrayList<ScrollView>(3)

    init { clipChildren = false; clipToPadding = false }

    fun width(full: Boolean) = px(PhoneLook.sheet(full).wide.toFloat())
    fun height(full: Boolean) = px(PhoneLook.sheet(full).tall.toFloat())
    fun color(m: PhoneCard.Mode) = when (m) { PhoneCard.Mode.CALLS -> PhoneLook.PHONE; PhoneCard.Mode.MESSAGES -> PhoneLook.MESSAGES; else -> PhoneLook.OTHER }
    private fun px(v: Float) = (v * u + 0.5f).toInt()

    /** Coveret er byttet mens vinduet står. */
    fun cover() { if (card.active) glass?.cover = HomeSpots.cover() }

    fun subtitle(s: String) {
        val t = if (card.mode == PhoneCard.Mode.MESSAGES) "" else s
        if (under != t) { under = t; header() }
    }

    /** ([x], [y]) = hjørnet på skjermen. */
    private fun <T : View> put(v: T, x: Float, y: Float, w: Float, h: Float): T {
        addView(v, LayoutParams(px(w), px(h)).apply { leftMargin = px(x - sheet.l); topMargin = px(y - sheet.t) }); return v
    }

    fun build(opening: Boolean) {
        full = card.full; sheet = PhoneLook.sheet(full); f = PhoneLook.size(chosen, full)
        val c = color(card.mode); val look = if (full) c else 1
        if (glass == null || made != look) { made = look
            glass = PhoneSkin.Glass(u, sheet.l.toFloat(), sheet.t.toFloat(), sheet.radius.toFloat(), false, if (full) c else 0); background = glass }
        cover()
        removeAllViews(); scrollers.clear(); head = null; list = null; over = null; typed = null; call = null; card.notifCol = null
        title = card.mode.title; headTo = sheet.right + 8f
        val none = card.missing()
        when (card.mode) {
            PhoneCard.Mode.CALLS -> headTo = tabs(listOf("Favourites", "Contacts"), if (card.tab == PhoneCard.Tab.CONTACTS) 1 else 0) { card.choose(if (it == 1) PhoneCard.Tab.CONTACTS else PhoneCard.Tab.FAVOURITES) }
            PhoneCard.Mode.MESSAGES -> if (none == null) {
                val news = CarPhone.convs().filter { it.unread }.map { CarPhone.isMessenger(it.key) }
                headTo = tabs(listOf(false to "SMS", true to "Messenger").map { (m, n) -> if (m != card.messenger && m in news) "$n  •" else n }, if (card.messenger) 1 else 0) { card.choose(it == 1) }
            }
            PhoneCard.Mode.NOTIFS -> if (none == null) {
                headTo = sheet.right - 170f
                put(word("Clear all", 30f * min(f, 1.2f), c, lit = true) { card.clearAll() }, headTo, 30f, 176f, 76f)
            }
        }
        header()
        if (none != null) { note(none, sheet.left + 10f, 130f, sheet.inner - 20f); return }
        when (card.mode) {
            PhoneCard.Mode.NOTIFS -> notifs()
            PhoneCard.Mode.MESSAGES -> messages(opening)
            else -> CarPhone.book.value?.let { if (card.tab == PhoneCard.Tab.FAVOURITES) favourites(it) else contacts(it) }
        }
    }

    // ---------------------------------------------------------------- toppen

    /** «‹ Phone  Connected: …». Et trykk lukker, som Tilbake. */
    private fun header() {
        head?.let { removeView(it) }
        val c = color(card.mode); val room = headTo - sheet.left - 24
        val back = Line("‹", 52 * f, c, 60f); val t = Line(title, 42 * f, -1, room)
        val from = 12 + back.wide + 14; val s = under.takeIf { it.isNotEmpty() }?.let { Line(it, 21 * f, PhoneSkin.SUB, room - from - t.wide - 22, bold = false) }
        head = put(Press(context, u) { g ->
            back.draw(g, 12f, 34 - 52 * f * 0.6f, hot = hot, glow = c); t.draw(g, from, 38 - 42 * f * 0.6f, hot = hot, glow = c, grow = 0.04f)
            s?.draw(g, from + t.wide * (1 + 0.04f * hot) + 22, 38 - 21 * f * 0.6f)
        }.apply { setOnClickListener { card.close() } }, sheet.left - 2f, 30f, min(room, from + t.wide + (s?.let { it.wide + 22 } ?: 0f) + 12), 76f)
    }

    /** Fanene fra høyre kant. Gir hvor de begynner. */
    private fun tabs(names: List<String>, on: Int, press: (Int) -> Unit): Float {
        val z = 30 * min(f, 1.2f); var x = sheet.right + 8f; val c = color(card.mode)
        for (i in names.indices.reversed()) {
            val mine = i == on; val t = Line(names[i], z, if (mine) -1 else 0xFFB4B7BC.toInt(), 400f); val w = t.wide + 44; x -= w
            put(Press(context, u) { g ->
                if (mine) PhoneSkin.floor(g, this.w / 2, 69f, this.w + 12, c, 0.85f)
                t.draw(g, this.w / 2, 38 - z * 0.6f, 0.5f, hot, c)
            }.apply { setOnClickListener { press(i) } }, x, 30f, w, 76f)
            x -= 6
        }
        return x
    }

    private fun word(text: String, px: Float, color: Int, lit: Boolean = false, press: () -> Unit): Press {
        var t: Word? = null
        return Press(context, u) { g -> (t ?: Word(text, px, color, w, lit).also { t = it }).draw(g, w / 2, h / 2, hot) }.apply { setOnClickListener { press() } }
    }

    private fun note(s: String, x: Float, y: Float, w: Float) {
        val t = PhoneSkin.lines(s, 27 * f, -1, w, 6, 1.35f)
        put(Still(context, u) { g -> t.draw(g) }, x, y, w, t.height + 4f)
    }
    private fun small(s: String, x: Float, y: Float) { val t = Line(s, 21 * f, PhoneSkin.DIM_TEXT, 500f); put(Still(context, u) { g -> t.draw(g, 0f, 0f) }, x, y, 500f, 30 * f) }
    private fun divide(x: Float, y: Float, h: Float) { put(Still(context, u) { g -> PhoneSkin.upright(g, 0f, 0f, this.h) }, x, y, 2f, h) }

    // ---------------------------------------------------------------- listene

    /** Så mye lista tegner utenfor radene, så lyset rundt et ansikt ikke kuttes. */
    private val air = 30f

    /** Så langt ned lista går: til kanten, eller i «Full screen» til siste hele rad, så ingen halv rad står nederst. */
    private fun end(k: Rows): Float = if (!full) sheet.end.toFloat() else PhoneLook.top(k, chosen) + PhoneLook.rows(k, chosen, true) * PhoneLook.step(k, chosen, true) + 2
    /** Toppen av de to linjene i en rad: som på tegningen med vanlig tekst, ellers midt i raden. */
    private fun two(h: Float, a: Float, b: Float, ya: Float, yb: Float) = if (f <= 1f) floatArrayOf(ya, yb) else PhoneSkin.middle(0f, h - 2, a * f, b * f)

    /** [above] = luften over (liten når det står en linje rett over). En liste som ruller for seg selv, og står der du var når kortet bygges på nytt. «↑ Top» når den er rullet et stykke. */
    private fun column(key: String, x: Float, y: Float, w: Float, end: Float = sheet.end.toFloat(), above: Float = 14f, scrolled: (Int) -> Unit = {}): LinearLayout {
        // Hver rad klippes til sin egen plass: da tegnes bare raden musa er på om igjen, ikke hele lista (bil-økten 28. desember: 41 → 5 % trege bilder)
        val inner = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val sv = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER; isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(px(18f))
            clipToPadding = false; setPadding(px(air), px(above), px(air), 0); addView(inner)
        }
        val z = 24 * min(f, 1.2f); val t = Line("↑  Top", z, -1, 130f); val r = android.graphics.RectF()
        val plate = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val top = Press(context, u) { g ->
            r.set(0f, 0f, this.w, this.h); plate.color = 0xE614161A.toInt(); g.drawRoundRect(r, 22f, 22f, plate)
            t.draw(g, this.w / 2, this.h / 2 - z * 0.6f, 0.5f, hot, color(card.mode))
        }.apply { visibility = GONE; setOnClickListener { sv.smoothScrollTo(0, 0) } }
        val name = "${card.mode}/${card.tab}/${card.messenger}/$key"
        sv.setOnScrollChangeListener { _, _, at, _, _ -> card.scrolls[name] = at; top.visibility = if (at > px(96f)) VISIBLE else GONE; scrolled(at); Hover.changed() }
        card.scrolls[name]?.takeIf { it > 0 }?.let { at -> sv.post { sv.scrollTo(0, at) } }
        put(clipped(sv), x - air, y - above, w + 2 * air, end - y + above); scrollers += sv
        put(top, x + w - 140, end - 76, 132f, 60f)
        return inner
    }
    /** Lista klippes til sin egen plass. (Resten av vinduet klipper ikke, så lyset rundt knappene får plass.) */
    private fun clipped(sv: ScrollView) = FrameLayout(context).apply { addView(sv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)) }
    /** Nytt søk: kontaktlista fra toppen. */
    fun top() { if (list != null) scrollers.firstOrNull()?.scrollTo(0, 0) }

    private fun LinearLayout.add(v: View, tall: Float) = addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(tall)))

    // ---------------------------------------------------------------- Favourites

    private fun favourites(b: CarPhone.Book) {
        val alone = b.recent.isEmpty(); val x = sheet.left.toFloat()
        val wide = if (alone) sheet.inner.toFloat() else if (full) 1200f else 664f
        if (b.fav.isNotEmpty()) {
            val n = PhoneLook.across(full, alone); val step = PhoneLook.step(Rows.FAVOURITES, chosen, full); val col = column("fav", x, PhoneLook.top(Rows.FAVOURITES, chosen), wide, end(Rows.FAVOURITES))
            b.fav.chunked(n).forEach { line ->
                col.add(LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL; clipChildren = false
                    for (i in 0 until n) addView(line.getOrNull(i)?.let { favourite(it, wide / n - 14, step - 4) } ?: View(context), LinearLayout.LayoutParams(0, px(step - 4), 1f).apply { rightMargin = px(14f) })
                }, step)
            }
        }
        if (b.recent.isEmpty()) return
        val from = if (b.fav.isEmpty()) x else x + wide + 28
        if (b.fav.isNotEmpty()) divide(x + wide + 8, 122f, 560f)
        small("Recent calls", from + 8, 116f)
        val col = column("recent", from, PhoneLook.top(Rows.RECENT, chosen), sheet.right - from, end(Rows.RECENT), 2f)
        b.recent.forEach { p -> col.add(recent(p, sheet.right - from), PhoneLook.step(Rows.RECENT, chosen, full)) }
    }

    /** Trykket én gang: «Press again to call», kortere når det ikke er plass. */
    private fun ask(w: Float, px: Float): Line = Line("Press again to call", px, PhoneSkin.ASK, 9999f, bold = false).takeIf { it.wide <= w } ?: Line("Press to call", px, PhoneSkin.ASK, w, bold = false)

    private fun favourite(p: CarPhone.Person, w: Float, h: Float): View {
        val d = if (full) 86f else 72f; val x = if (full) 119f else 106f; val tw = w - x - 6; val at = two(h, 31f, 21f, 25f, 65f)
        return caller(p, w, h, d, 14 + d / 2, (h - d) / 2 - 1 + d / 2, x, at, Line(p.name, 31 * f, -1, tw), Line(p.type.ifBlank { "Phone" }, 21 * f, PhoneSkin.SUB, tw, bold = false), ask(tw, 21 * f), h)
    }
    /** En rad med ansikt, navn og én linje under. Første trykk merker den, neste ringer. */
    private fun caller(p: CarPhone.Person, w: Float, tall: Float, d: Float, cx: Float, cy: Float, x: Float, at: FloatArray, name: Line, sub: Line, ask: Line, low: Float): Press {
        val rest = Face(p.name, d); val green = Face(p.name, d, PhoneSkin.CALL, icon = true)
        return Press(context, u, tall) { g ->
            val face = if (chosen) green else rest
            PhoneSkin.stripe(g, 0f, low - 1, w, face.color, lit)
            face.draw(g, cx, cy, lit, hot, min(cy, tall - cy))
            name.draw(g, x, at[0], hot = hot, glow = face.color); (if (chosen) ask else sub).draw(g, x, at[1])
        }.also { v -> card.mark(v, null, p.number, { v.chosen = true }, { v.chosen = false }) }
    }

    private fun recent(p: CarPhone.Person, w: Float): Press {
        val h = PhoneLook.step(Rows.RECENT, chosen, full) - 4; val missed = p.kind == "missed"; val at = two(h, 29f, 20f, 13f, 49f)
        val k = if (missed) PhoneLook.MISSED else if (p.kind == "out") 0xFF7DB5FF.toInt() else PhoneSkin.HIT
        val icon = if (missed) PhoneSkin.MISSED else if (p.kind == "out") PhoneSkin.OUT else PhoneSkin.IN
        val (clock, day) = if (p.at > 0) card.time(p.at, clockOnly = true) to shortDay(p.at) else "" to ""
        val time = Line(clock, 25 * f, if (missed) PhoneLook.MISSED else -1, 130f); val date = Line(day, 19 * f, PhoneSkin.DIM_TEXT, 130f, bold = false)
        val tw = w - 58 - 8 - max(time.wide, date.wide) - 16
        val name = Line(p.name, 29 * f, if (missed) PhoneLook.MISSED else -1, tw); val kind = Line(when (p.kind) { "missed" -> "Missed"; "out" -> "Outgoing"; "in" -> "Incoming"; else -> "" }, 20 * f, PhoneSkin.SUB, tw, bold = false)
        val ask = ask(tw, 20 * f); val green = Face(p.name, 44f, PhoneSkin.CALL, icon = true)
        return Press(context, u, h + 4) { g ->
            val c = if (chosen) PhoneSkin.CALL else k
            PhoneSkin.stripe(g, 0f, h - 1, w, c, lit, 58f)
            if (chosen) green.draw(g, 26f, h / 2, 0.6f, hot) else { Showroom.spot(g, 25f, h / 2 - 1, 24f, 24f, k, 0.3f); val s = 1 + 0.15f * hot; PhoneSkin.icon(g, icon, 25f, h / 2 - 1, 30 * s, k) }
            name.draw(g, 58f, at[0], hot = hot, glow = c); (if (chosen) ask else kind).draw(g, 58f, at[1])
            time.draw(g, w - 8, at[0] + 2 * f, 1f); date.draw(g, w - 8, at[1], 1f)
        }.also { v -> card.mark(v, null, p.number, { v.chosen = true }, { v.chosen = false }) }
    }

    /** «Today», ellers «26 Dec». */
    private fun shortDay(at: Long) = if (today(at)) "Today" else java.text.SimpleDateFormat("d MMM", java.util.Locale.ENGLISH).format(java.util.Date(at))
    private fun today(at: Long): Boolean { val d = Calendar.getInstance().apply { timeInMillis = at }; val n = Calendar.getInstance(); return d.get(Calendar.YEAR) == n.get(Calendar.YEAR) && d.get(Calendar.DAY_OF_YEAR) == n.get(Calendar.DAY_OF_YEAR) }
    private fun timeOrDay(at: Long) = if (today(at)) card.time(at, clockOnly = true) else shortDay(at)

    // ---------------------------------------------------------------- Contacts og tastaturet

    private val listWide get() = if (full) 1040f else 600f

    private fun contacts(b: CarPhone.Book) {
        val x = sheet.left.toFloat(); val w = listWide
        over = put(Still(context, u) { g -> Line(overText, 21 * f, PhoneSkin.DIM_TEXT, w - 8).draw(g, 0f, 0f) }, x + 4, 116f, w - 8, 30 * f)
        list = column("contacts", x, PhoneLook.top(Rows.CONTACTS, chosen), w, above = 2f, scrolled = { lazy?.scrolled(it) })
        keypad(x + w + 30, sheet.right - (x + w + 30))
        fill(b)
    }

    /** Kontaktene som passer med det som er tastet. */
    fun fill(b: CarPhone.Book) {
        val col = list ?: return; val (hits, text) = card.hits(b)
        overText = text; over?.invalidate()
        lazy?.release(); lazy = null; col.removeAllViews()
        val w = listWide; val h = 116f; val tw = w - 120; val step = PhoneLook.step(Rows.CONTACTS, chosen, full)
        fun row(p: CarPhone.Person): View {
            val at = two(h - 2, 34f, 22f, 23f, 67f); val pre = if (p.type.isNotBlank()) "${p.type} · " else ""
            val number = T9.numberHit(p.number, card.typed)?.let { (it.first + pre.length)..(it.last + pre.length) }
            return caller(p, w, step, 74f, 51f, 57f, 110f, at, Line(p.name, 34 * f, -1, tw, hit = T9.nameHit(p.name, card.typed)), Line(pre + p.number, 22 * f, -1, tw, bold = false, hit = number), ask(tw, 22 * f), h)
        }
        val shown = hits.take(PhoneCard.MAX_ROWS); val more = hits.size > shown.size
        // Bare radene du ser, og ett skjermbilde over og under, som i Messages (LazyRows)
        lazy = LazyRows(context, shown.size + if (more) 1 else 0, px(step), px(sheet.end - PhoneLook.top(Rows.CONTACTS, chosen)), { i -> px(if (i < shown.size) step else 60f) }) { i ->
            if (i < shown.size) row(shown[i])
            else { val t = Line("Type on the keypad to find the others", 22 * f, PhoneSkin.SUB, w - 12, bold = false); Still(context, u, 60f) { g -> t.draw(g, 6f, 14f) } }
        }.also {
            col.addView(it, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            it.start(col.parent as ScrollView, card.scrolls["${card.mode}/${card.tab}/${card.messenger}/contacts"] ?: 0, shown.size + 1)
        }
        typed?.invalidate(); call?.visibility = if (card.typed.isEmpty()) INVISIBLE else VISIBLE
    }

    private fun keypad(x: Float, w: Float) {
        divide(x - 14, 120f, 564f); val green = PhoneLook.PHONE
        typed = put(Still(context, u) { g -> Line(card.typed, 48f, -1, this.w, bold = false, least = 0.5f).draw(g, 0f, 0f) }, x + 6, 132f, w - 280, 60f)
        put(Press(context, u) { g ->
            if (hot > 0f) Showroom.spot(g, 50f, 45f, 50f, 45f, green, 0.4f * hot)
            PhoneSkin.icon(g, PhoneSkin.ERASE, 50f, 45f, 44 * (1 + 0.12f * hot), PhoneSkin.white(0xFFC9CCD2.toInt(), hot))
        }.apply { setOnClickListener { card.erase(all = false) }; setOnLongClickListener { card.erase(all = true); true } }, x + w - 262, 112f, 100f, 100f)
        call = put(word("Call", 36f, green) { card.callTyped() }, x + w - 150, 116f, 150f, 86f)
        val kw = w / 3; val keys = listOf("1", "2 ABC", "3 DEF", "4 GHI", "5 JKL", "6 MNO", "7 PQRS", "8 TUV", "9 WXYZ", "*", "0 +", "#")
        for (r in 0..3) put(Still(context, u) { g -> PhoneSkin.short(g, this.w / 2, 0f, this.w * 0.9f, -1, 0.22f) }, x, 323f + r * 118, w - 6, 3f)
        // Tastene ligger i en egen flate som klipper: da tegnes bare tasten musa er på om igjen, ikke hele vinduet
        val pad = put(FrameLayout(context), x, 220f, w, 4 * 118f)
        keys.forEachIndexed { i, k ->
            val d = k.substringBefore(' '); val t = Line(d, 54f, -1, kw, font = Showroom.narrowPlain); val l = k.substringAfter(' ', "").takeIf { it.isNotEmpty() }?.let { Line(it, 19f, 0xFFC9CCD2.toInt(), kw, bold = false) }
            pad.addView(Press(context, u) { g ->
                if (hot > 0f) PhoneSkin.floor(g, this.w / 2, 104f, 170f, green, hot)
                t.draw(g, this.w / 2, 5f, 0.5f, hot, green, 0.15f); l?.draw(g, this.w / 2, 68f, 0.5f)
            }.apply { setOnClickListener { card.type(d) }; if (d == "0") setOnLongClickListener { card.type("+"); true } }, LayoutParams(px(kw - 6), px(118f)).apply { leftMargin = px(i % 3 * kw); topMargin = px(i / 3 * 118f) })
        }
    }

    // ---------------------------------------------------------------- Messages

    /** Radene i samtalelista. En samtale som ikke er endret, beholder raden sin når lista bygges på nytt. */
    private class Row(val c: CarPhone.Conv, val time: String, val made: String, val view: Press)
    private var rows = HashMap<String, Row>()
    private var lazy: LazyRows? = null
    private var talk: View? = null
    private var talkCall: Press? = null
    private val talkWide get() = if (full) 760f else 470f

    private fun messages(opening: Boolean) {
        val all = CarPhone.convs(); if (all.isEmpty()) rows.clear()
        val convs = all.filter { CarPhone.isMessenger(it.key) == card.messenger }
        lazy?.release(); lazy = null; talk = null; talkCall = null
        if (convs.isEmpty()) { note(if (card.messenger) "No Messenger messages yet" else "No messages yet", sheet.left + 10f, 130f, sheet.inner - 20f); return }
        val now = convs.firstOrNull { it.key == card.conv } ?: convs.first(); card.show(now)
        val w = talkWide; val step = PhoneLook.step(Rows.TALKS, chosen, full); val y = PhoneLook.top(Rows.TALKS, chosen)
        val old = rows; rows = HashMap(); val made = "$full"
        val col = column("list", sheet.left.toFloat(), y, w, end(Rows.TALKS), scrolled = { lazy?.scrolled(it) })
        lazy = LazyRows(context, convs.size, px(step), px(end(Rows.TALKS) - y)) { i ->
            val c = convs[i]; val t = timeOrDay(c.last.at)
            (rows[c.key] ?: (old[c.key]?.takeIf { it.c == c && it.time == t && it.made == made } ?: Row(c, t, made, talkRow(c, t, w, step))).also { rows[c.key] = it }).view.also { it.chosen = c.key == card.conv }
        }.also {
            col.addView(it, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            // Når kortet åpnes, kommer de første i det første bildet og resten i de neste, mens det toner inn
            it.start(col.parent as ScrollView, card.scrolls["${card.mode}/${card.tab}/${card.messenger}/list"] ?: 0, if (opening) 4 else convs.size)
        }
        divide(sheet.left + w + 16, 120f, 560f)
        thread(now)
    }

    private fun talkRow(c: CarPhone.Conv, at: String, w: Float, step: Float): Press {
        val h = step - 4; val y = two(h, 31f, 21f, 20f, 62f); val face = Face(c.title, 68f)
        val time = Line(at, 20 * f, if (c.unread) PhoneLook.PHONE else PhoneSkin.DIM_TEXT, 150f, bold = false); val name = c.title.ifBlank { "Unknown" }.let { t -> listOf(-1, 0xFFD6D8DC.toInt()).map { Line(t, 31 * f, it, w - 100 - 8 - time.wide - 14) } }
        val app = if (c.app != "SMS" && !CarPhone.isMessenger(c.key)) Line("${c.app} · ", 21 * f, PhoneLook.PHONE, 160f, bold = false) else null
        val x = 100 + (app?.wide ?: 0f)
        val text = Line((if (c.last.me) "You: " else "") + c.last.text.replace('\n', ' '), 21 * f, PhoneSkin.SUB, w - x - if (c.unread) 46 else 12, bold = false, least = 1f)
        val dot = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = PhoneLook.PHONE }
        return Press(context, u, step) { g ->
            // Den valgte er blå; under musa har raden personens farge
            PhoneSkin.stripe(g, 0f, h - 1, w, if (chosen) PhoneLook.MESSAGES else face.color, lit)
            face.draw(g, 46f, 54f, lit, hot, 54f)
            name[if (chosen || hot > 0f) 0 else 1].draw(g, 100f, y[0], hot = hot, glow = face.color); time.draw(g, w - 8, y[0] + 6 * f, 1f)
            app?.draw(g, 100f, y[1]); text.draw(g, x, y[1])
            if (c.unread) { Showroom.spot(g, w - 23, y[1] + 13 * f, 18f, 18f, PhoneLook.PHONE, 0.6f); g.drawCircle(w - 23, y[1] + 13 * f, 7f, dot) }
        }.apply { setOnClickListener { if (card.conv != c.key) pick(c) } }
    }

    /** En annen samtale velges: lista og plassen i den røres ikke. */
    private fun pick(c: CarPhone.Conv) {
        card.disarm(); rows[card.conv]?.view?.chosen = false
        card.show(c); rows[c.key]?.view?.chosen = true
        talk?.let { removeView(it) }; talkCall?.let { removeView(it) }; talkCall = null
        thread(c); post { Hover.changed() }
    }

    /** Samtalen til høyre: navn og dag øverst (dagen følger med når du blar), og meldingene med de nyeste nederst. */
    private fun thread(c: CarPhone.Conv) {
        val x = sheet.left + talkWide + 44; val w = sheet.right - x; val tint = PhoneSkin.tint(c.title)
        val box = put(FrameLayout(context).apply { clipChildren = false }, x, 100f, w, sheet.end - 100f); talk = box
        var day = ""; val name = Line(c.title.ifBlank { "Unknown" }, 34 * f, -1, w - 190); var date = Line("", 21 * f, PhoneSkin.DIM_TEXT, w - 190, bold = false)
        val back = Still(context, u) { g ->
            Showroom.spot(g, w * 0.1f + 310, 180f, 310f, 260f, tint, 0.17f)
            name.draw(g, 0f, 30f); date.draw(g, 0f, 30 + 34 * f * 1.2f + 2)
        }
        box.addView(back, LayoutParams(px(w), px(sheet.end - 100f)))
        val z = if (f > 1.4f) 40f else if (f > 1f) 35f else 29f
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.BOTTOM; setPadding(0, 0, 0, px(8f)) }
        val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER; isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(px(20f)); isFillViewport = true; addView(col, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)) }
        val from = 230f + max(0f, (f - 1.2f) * 40)
        box.addView(clipped(scroll), LayoutParams(px(w + 2 * 16), px(sheet.end - from)).apply { topMargin = px(from - 100); leftMargin = px(-16f) })
        val days = ArrayList<kotlin.Pair<View, String>>()
        CarPhone.msgs.value.filter { it.conv == c.key }.sortedBy { it.at }.takeLast(60).forEach { m ->
            val d = card.dayName(m.at)
            if (d != day) { if (day.isNotEmpty()) col.add(line(d, 20 * f, w), 20 * f * 1.2f + 12); day = d }
            val v = bubble(m, w, z, m.from.takeIf { !m.me && it.isNotBlank() && it != c.title }); days += v.first to d; col.add(v.first, v.second)
        }
        fun show(s: String) { if (date.text != s) { date = Line(s, 21 * f, PhoneSkin.DIM_TEXT, w - 190, bold = false); back.invalidate() } }
        val at = { y: Int -> show(days.lastOrNull { it.first.top <= y + px(18f) }?.second ?: days.firstOrNull()?.second ?: "") }
        scroll.setOnScrollChangeListener { _, _, y, _, _ -> at(y) }
        show(days.lastOrNull()?.second ?: "")
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN); scroll.post { at(scroll.scrollY) } }
        if (c.number.isNotBlank()) {
            // Første trykk merker (lyser grønt), neste ringer
            val rest = Word("Call", 32 * min(f, 1.15f), PhoneLook.PHONE, 150f); val lit = Word("Press to call", 26 * min(f, 1.15f), PhoneLook.PHONE, 170f, lit = true)
            talkCall = put(Press(context, u) { g -> (if (chosen) lit else rest).draw(g, this.w - 75, this.h / 2, hot) }, x + w - 176, 122f, 176f, 84f).also { v -> card.mark(v, null, c.number, { v.chosen = true }, { v.chosen = false }) }
        }
    }
    private fun line(s: String, px: Float, w: Float): View { val t = Line(s, px, PhoneSkin.DIM_TEXT, w); return Still(context, u) { g -> t.draw(g, 16 + w / 2, 6f, 0.5f) } }

    /** Én melding: teksten med en lysstrek ved siden av (dine til høyre i grønt), og klokka under. [from] = avsenderen i en gruppe. */
    private fun bubble(m: CarPhone.Msg, w: Float, z: Float, from: String?): kotlin.Pair<View, Float> {
        val t = PhoneSkin.lines(m.text, z, if (m.me) 0xFFC9F7D3.toInt() else -1, w * 0.78f - 44, 200, 1.28f); val tw = t.widest(); val th = t.height + 12f
        val who = from?.let { Line(it, 20 * f, PhoneSkin.tint(it).let { c -> PhoneSkin.white(c, 0.5f) }, w * 0.7f) }; val y = if (who != null) 20 * f * 1.2f + 2 else 0f
        val clock = Line(card.time(m.at, clockOnly = true), 18 * f, 0xFFC9CCD2.toInt(), 120f, bold = false); val k = if (m.me) PhoneLook.PHONE else PhoneLook.MESSAGES
        val bar = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.LinearGradient(0f, y + 2, 0f, y + th - 2, intArrayOf(k and 0xFFFFFF, -1, k, k and 0xFFFFFF), null, android.graphics.Shader.TileMode.CLAMP) }
        val tall = y + th + 4 + 18 * f * 1.2f + 10
        return Still(context, u) { g ->
            val l = 16f; val r = 16 + w; val x = if (m.me) r - 5 else l
            who?.draw(g, l + 22, 0f)
            Showroom.spot(g, x + 2, y + th / 2, 18f, th * 0.55f, k, 0.6f); g.drawRect(x, y + 2, x + 4, y + th - 2, bar)
            g.save(); g.translate(if (m.me) r - 22 - tw else l + 22, y + 6); if (m.me) g.clipRect(0f, 0f, tw + 2, th); t.draw(g); g.restore()
            if (m.me) clock.draw(g, r - 22, y + th + 4, 1f) else clock.draw(g, l + 22, y + th + 4)
        } to tall
    }

    // ---------------------------------------------------------------- Notifications

    private fun notifs() {
        val col = column("list", sheet.left.toFloat(), PhoneLook.top(Rows.NOTIFS, chosen), sheet.inner.toFloat(), end(Rows.NOTIFS)); card.notifCol = col
        CarNotifs.list.value.forEach { n -> if (card.isOpen(n)) opened(n).let { (v, h) -> col.add(v, h) } else col.add(notif(n), PhoneLook.step(Rows.NOTIFS, chosen, full)) }
    }

    private fun notif(n: CarNotifs.Notif): View {
        val w = sheet.inner.toFloat(); val step = PhoneLook.step(Rows.NOTIFS, chosen, full); val h = step - 3.5f; val at = two(h, 33f, 22f, 12f, 54f)
        val c = PhoneLook.color(n.pkg, false); val face = Face(n.app, 66f, if (AppIcons.get(context, n.pkg) != null) c else PhoneSkin.tint(n.app), AppIcons.get(context, n.pkg))
        val time = Line(timeOrDay(n.at), 24 * f, -1, 180f); val app = Line(n.app, 19 * f, PhoneSkin.DIM_TEXT, 200f, bold = false); val tw = w - 100 - 8 - max(time.wide, app.wide) - 24
        val name = Line(n.title.ifBlank { n.app }, 33 * f, -1, tw); val text = Line(n.text.replace('\n', ' '), 22 * f, PhoneSkin.SUB, tw, bold = false, least = 1f)
        return Press(context, u, step) { g ->
            PhoneSkin.stripe(g, 0f, h - 1, w, c, lit)
            face.draw(g, 45f, h / 2, lit, hot, h / 2)
            name.draw(g, 100f, at[0], hot = hot, glow = c); text.draw(g, 100f, at[1])
            time.draw(g, w - 8, at[0] + 4 * f, 1f); app.draw(g, w - 8, at[1], 1f)
        }.apply { setOnClickListener { card.toggle(n) } }
    }

    /** Et varsel som er åpnet: hele teksten, og «Remove» og «Hide <app>» under. */
    private fun opened(n: CarNotifs.Notif): kotlin.Pair<View, Float> {
        val w = sheet.inner.toFloat(); val c = PhoneLook.color(n.pkg, false); val icon = AppIcons.get(context, n.pkg); val face = Face(n.app, 78f, if (icon != null) c else PhoneSkin.tint(n.app), icon)
        val time = Line(timeOrDay(n.at), 24 * f, -1, 200f); val app = Line(n.app, 19 * f, PhoneSkin.DIM_TEXT, 200f, bold = false)
        val name = Line(n.title.ifBlank { n.app }, 40 * f, -1, w - 112 - 8 - max(time.wide, app.wide) - 24); val text = PhoneSkin.lines(n.text, 27 * f, -1, w - 112 - 24 - max(time.wide, app.wide), 12, 1.35f)
        val y = 16 + 40 * f * 1.2f + 8; val h = max(if (f > 1f) 320f else 276f, y + text.height + 14 + 92)
        val box = FrameLayout(context).apply { clipChildren = false; clipToPadding = false }
        box.addView(Press(context, u) { g ->
            PhoneSkin.stripe(g, 0f, h - 2, w, c, 1f, tall = h)
            face.draw(g, 51f, 57f, 1f, hot); name.draw(g, 112f, 16f); g.save(); g.translate(112f, y); text.draw(g); g.restore()
            time.draw(g, w - 8, 24f, 1f); app.draw(g, w - 8, 24 + 24 * f * 1.2f + 4, 1f)
        }.apply { setOnClickListener { card.toggle(n) } }, LayoutParams(px(w), px(h)))
        val z = 33 * min(f, 1.15f)
        fun button(s: String, k: Int, x: Float, bw: Float, press: () -> Unit) = box.addView(word(s, z, k) { press() }, LayoutParams(px(bw), px(86f)).apply { leftMargin = px(x); topMargin = px(h - 106) })
        button("Remove", c, 92f, 210f) { card.remove(n) }
        button("Hide ${n.app}", PhoneSkin.SILVER, 350f, min(520f, max(260f, Line("Hide ${n.app}", z, -1, 480f).wide + 40))) { card.hide(n) }
        return box to h + 6
    }
}

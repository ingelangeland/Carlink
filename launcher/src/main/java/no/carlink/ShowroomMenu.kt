package no.carlink

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.LinearInterpolator
import android.widget.ScrollView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import no.carlink.Showroom.base
import no.carlink.Showroom.widest
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Noe som glir i menyen: det som tegnes, er flyttet [off] fra der det kan treffes, og tonet med [glass]. */
interface Gliding { var off: Float; val glass: Paint }

/** Én side i menyen, slik SettingsPanel beskriver den: underkategorier og innstillinger. Utseendet bestemmes i [ShowroomMenu]. */
class ShowPage {
    class Sub(val name: String, val text: String?, val icon: Int)
    class Card(val title: String, val text: String?, val kind: Kind) {
        /** Gjelder ikke nå: grå, og kan ikke trykkes på. */
        var off = false
        /** Begynner på en ny rad (til venstre). */
        var first = false
    }
    sealed interface Kind
    class Switch(val on: Boolean, val flip: () -> Unit) : Kind
    class Go(val run: () -> Unit) : Kind
    class Choice(val way: PickWay, val options: List<String>, val selected: Int, val curve: ((Int) -> ((Double) -> Double))?, val pick: (Int) -> Unit) : Kind
    class Slide(val max: Int, val step: Int, var value: Int, val set: (Int) -> Unit) : Kind
    /** Bare tekst ([Card.title]). */
    class Note(val color: Int) : Kind

    val subs = ArrayList<Sub>()
    val cards = ArrayList<Card>()
}

/**
 * Menyen i Showroom: kategoriene svever over gulvet; trykkes en, sklir linjen opp og toner ut mens underkategoriene kommer inn nedenfra.
 * Et flervalg er ett nivå til ([ShowroomChoice]): valgene kommer inn på samme måte, og underkategoriene blir liggende øverst.
 * Knappene (det som kan treffes) flyttes til de nye plassene med en gang; bare det som tegnes, glir. Derfor treffer et trykk underveis alltid
 * det som vises når glidningen er gjort ferdig, og musa får aldri plasser som er på vei. Under glidningen er hver linje ett ferdig bilde
 * (grafikklag) som flyttes og tones; ingenting tegnes på nytt.
 */
@SuppressLint("ViewConstructor")
class ShowroomMenu(ctx: Context, private val book: Book) : ViewGroup(ctx) {
    interface Book {
        val groups: List<ShowPage.Sub>
        /** Siden for en kategori, eller for underkategorien [sub] i den. */
        fun page(group: Int, sub: String?): ShowPage
        /** Åpner kategorien noe utenfor menyen (Android settings)? Da er trykket brukt. */
        fun outside(group: Int): Boolean
        /** Der man er nå (kalles før siden på det stedet hentes). */
        fun moved(group: Int?, sub: String?)
        fun close()
    }

    private val slide = MenuSlide()
    private val levels = ArrayList<Level>()
    /** Innholdet som er på vei bort mens et annet valg i linjen øverst kommer inn, og navnene det hadde i «‹»-raden. */
    private var leaving: Level? = null
    private var leavingNames = emptyList<String>()
    /** Valget streken under linjen øverst kommer fra. */
    private var underFrom = -1
    private var k = 1f
    /** Størrelsen på teksten (Settings → Screen → Display → Text and button size). 1 = som tegnet. */
    private val f = UiScale.factor(ctx)
    private val crumbs = Crumbs(ctx)
    private var question: ShowroomAsk? = null
    private var gliding = false
    private var anim: ValueAnimator? = null
    private var first: ViewTreeObserver.OnPreDrawListener? = null
    private var frames: SlideFrames? = null
    private var car: Bitmap? = null
    private var carTop = 0f
    private val carPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val carAt = RectF()
    private val lid = Paint(Paint.DITHER_FLAG).apply {
        shader = LinearGradient(0f, 0f, 0f, LID / f.coerceAtLeast(1f), intArrayOf(0xFF000000.toInt(), 0xFF000000.toInt(), 0), floatArrayOf(0f, 0.74f, 1f), Shader.TileMode.CLAMP)
    }
    val depth get() = slide.goal
    /** Valgene for en innstilling er åpne. */
    val choosing get() = slide.choice != null
    var status = ""
        set(v) { field = v; crumbs.invalidate() }

    private companion object {
        const val TOP = 150f; const val WIDE = 1848f; const val ROW = 226f; const val LID = 32f
        /** Så mye plass har linjen over og under seg til lyset og det som vokser. */
        const val OVER = 36f; const val BELOW = 40f
        /** Midten av navnet under ikonet, regnet fra toppen av linjen. */
        const val LABEL = 198f; const val LABEL_SUB = 201f
        /** Feltet med «‹ Joystick · Pointer», med plass til at teksten sklir. */
        const val CRUMB_FROM = 50f; const val CRUMB_TALL = 122f
        /** Kanten på en liste som er lengre enn skjermen, mykes så mye øverst og nederst. */
        const val EDGE = 26f; const val EDGE_LOW = 10f
    }

    /** Linjen og innstillingene på ett nivå, eller valgene for én innstilling ([choice]). */
    private inner class Level(val at: Int, var page: ShowPage, val color: Int, val choice: ShowroomChoice? = null) {
        val row: Row? = page.subs.takeIf { it.isNotEmpty() }?.let { Row(context, it, at, color) }
        val cards = ShowroomCards(context, color, f, if (row == null) TOP else TOP + row.tall + 22f) { c, k -> choose(c, k) }
        val scroll: Scroller? = if (at == 0 || choice != null) null else Scroller(context, cards)
        /** Det som kommer inn under linjen. */
        val content: View? get() = scroll ?: choice
        val rise get() = (row?.tall ?: ROW) + 80f
        /** Hvor langt listen er rullet, i punkter på tegningen. */
        val scrolled get() = (scroll?.scrollY ?: 0) / k
    }

    init {
        setWillNotDraw(false)
        // Som før: et trykk utenfor lukker menyen. Bare øverst; lenger nede går man tilbake med ‹ eller Tilbake
        setOnClickListener { if (slide.goal == 0) book.close() }
        addView(crumbs)
    }

    // ---------------------------------------------------------------- hvor man er

    /** Vis menyen her, uten glidning. */
    fun show(path: List<Int>) {
        dropQuestion()
        stop()
        slide.jump(path)
        for (l in levels.size - 1 downTo 0) drop(l)
        for (l in 0..path.size) add(l)
        moved()
        settle()
        loadCar()
    }

    /** Verdiene er endret: hent siden på nytt, uten at noe flytter seg. Er valgene for en innstilling åpne, hentes siden når man kommer tilbake til den. */
    fun rebuild() {
        val l = levels.getOrNull(slide.goal) ?: return
        if (l.at == 0 || l.choice != null) return
        val page = fetch(l.at)
        if (page.subs.map { it.name + it.text } != l.page.subs.map { it.name + it.text }) {
            // Underkategorier er kommet til eller borte (musa slått av eller på)
            val y = l.scroll?.scrollY ?: 0
            stop(); drop(l.at); add(l.at, page); settle(); levels[l.at].scroll?.let { s -> s.post { s.scrollTo(0, y) } }
        } else { l.page = page; l.cards.set(page.cards) }
    }

    fun back(): Boolean {
        if (slide.goal == 0) { stop(); return false }
        val from = name()
        stop()
        slide.back()
        moved()
        rebuild()                                    // det som ble valgt lenger nede, kan stå her
        glide("$from → ${name()} (back)")
        return true
    }

    /** Trykk på nummer [key] i linjen på nivå [level]. */
    private fun press(level: Int, key: Int) {
        if (level == 0 && book.outside(key)) return
        go(level, key, null)
    }

    /** Valgene for innstillingen [c] på siden som vises. */
    private fun choose(c: ShowPage.Card, k: ShowPage.Choice) { val l = levels.getOrNull(slide.goal) ?: return; go(l.at, l.page.subs.size + l.page.cards.indexOf(c), c to k) }

    private fun go(level: Int, key: Int, opens: Pair<ShowPage.Card, ShowPage.Choice>?) {
        val from = name()
        stop()
        val names = names(); val before = slide.path.take(slide.goal); val old = slide.goal
        val state = opens?.second?.let { PickState(it.way, it.options.size, it.selected) }
        if (!slide.press(level, key, state)) return
        moved()
        if (slide.goal < old && before.getOrNull(level) == key) { rebuild(); glide("$from → ${name()} (back)"); return }
        for (l in levels.size - 1 downTo level + 1) if (slide.switching && l == old) leaving = levels.removeAt(l) else drop(l)
        if (slide.switching) { underFrom = before[level]; leavingNames = names }
        add(level + 1, choice = opens?.let { (c, k) -> ShowroomChoice(context, c, k, state!!, Showroom.groupColors[slide.path[0]], f, WIDE) { back() } })
        glide("$from → ${name()}")
    }

    /** «Joystick · Pointer», til loggen. */
    private fun name() = names().takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: "Settings"
    private fun names() = slide.path.take(slide.goal).mapIndexed { i, key -> nameOf(i, key) }
    /** Navnet på det som er valgt på nivå [level]: underkategoriene først, så innstillingene. */
    private fun nameOf(level: Int, key: Int) = levels.getOrNull(level)?.page?.let { p -> p.subs.getOrNull(key)?.name ?: p.cards.getOrNull(key - p.subs.size)?.title } ?: ""

    /** Navnet på underkategorien som er valgt i nivå 1, eller null. */
    private fun sub() = slide.path.getOrNull(1)?.let { levels.getOrNull(1)?.page?.subs?.getOrNull(it)?.name }
    private fun fetch(l: Int) = book.page(slide.path[0], if (l > 1) sub() else null)
    private fun moved() = book.moved(slide.path.firstOrNull()?.takeIf { slide.goal > 0 }, if (slide.goal > 1) sub() else null)

    private fun add(l: Int, ready: ShowPage? = null, choice: ShowroomChoice? = null) {
        val page = ready ?: if (choice != null) ShowPage() else if (l == 0) ShowPage().apply { subs += book.groups } else fetch(l)
        val color = if (l == 0) 0 else Showroom.groupColors[slide.path[0]]
        val v = Level(l, page, color, choice)
        levels.add(l, v)
        v.scroll?.let { addView(it, indexOfChild(crumbs)); v.cards.set(page.cards) }
        v.row?.let { addView(it, indexOfChild(crumbs)) }
        choice?.let { addView(it, indexOfChild(crumbs)) }
        if (question != null) behind(true)
    }

    private fun drop(l: Int) = remove(levels.removeAt(l))
    private fun remove(v: Level) { v.row?.let { removeView(it) }; v.scroll?.let { removeView(it) }; v.choice?.let { removeView(it) } }

    // ---------------------------------------------------------------- glidningen

    /** Linjen som ligger øverst og kan trykkes, når nivået [goal] vises. */
    private fun lineAt() = (slide.goal - 1 downTo 0).firstOrNull { levels.getOrNull(it)?.row != null } ?: -1
    /** Dybden linjen på [v] tegnes for: den blir liggende øverst så lenge nivåene under ikke har noen egen linje. */
    private fun depthOf(v: Level, at: Float) = slide.depthOf(v.at, levels.getOrNull(v.at + 1)?.let { it.row == null } ?: false, at)

    /** Alt som kan trykkes, settes der det skal stå i målet. */
    private fun arrange() {
        val line = lineAt(); val goal = slide.goal.toFloat(); val y = levels.getOrNull(slide.goal)?.scrolled ?: 0f
        for (v in levels) {
            val here = v.at == slide.goal; val above = v.at == line
            v.row?.apply {
                // Det som står over listen, følger med når den er rullet
                translationY = (slide.y(v.at, v.rise, depthOf(v, goal)).coerceAtLeast(-2 * v.rise) - y) * k
                chosen = if (v.at < slide.goal) slide.path[v.at] else -1
                strip = above
                live((here || above) && MenuList.line(y, above) > 0f)
                shifted()
            }
            v.scroll?.apply { cards.live(here); cards.shifted() }
            v.choice?.apply { live(here); shifted() }
        }
        leaving?.apply { row?.live(false); scroll?.cards?.live(false); choice?.live(false) }
        crumbs.arrange(y)
    }
    /** Listen er rullet. */
    private fun rolled() { if (!gliding) { arrange(); apply() } }

    private fun apply() {
        val y = slide.scrolled({ levels.getOrNull(it)?.scrolled ?: 0f }, leaving?.scrolled ?: 0f); val end = levels.getOrNull(slide.goal)?.scrolled ?: 0f
        for (v in levels) {
            val now = slide.y(v.at, v.rise)
            // Byttes det i linjen øverst, kommer bare det nye innholdet inn; linjen selv rører seg ikke
            val new = v.at == slide.goal; val up = if (new) slide.newY() else 0f; val a = if (new) slide.newAlpha() else 1f
            v.row?.apply {
                val d = depthOf(v, slide.depth)
                off = (slide.y(v.at, v.rise, d) - slide.y(v.at, v.rise, depthOf(v, slide.goal.toFloat())) + up - (y - end)) * k
                fade(slide.alpha(v.at, d) * a); quiet = v.at - d < -0.5f
                alpha = MenuList.line(y, quiet)
            }
            v.content?.apply { moved((now + up) * k); fade(slide.cardsAlpha(v.at) * a) }
        }
        leaving?.apply { row?.fade(slide.oldAlpha()); content?.fade(slide.oldAlpha()) }
        crumbs.rolled = y
        crumbs.invalidate()
        invalidate()
    }

    private fun glide(what: String) {
        if (!Showroom.moves(context) || !isShown) { slide.finish(); settle(); return }
        gliding = true
        arrange()
        levels.forEach { v ->
            v.row?.begin(); v.content?.begin(); v.content?.visibility = VISIBLE; v.row?.visibility = VISIBLE
        }
        leaving?.apply { row?.begin(); content?.begin() }
        apply()
        // Den nye siden tegnes helt ferdig i sitt grafikklag i det første bildet, og først da begynner tiden å gå. Ellers ble det bildet
        // langt, og glidningen hoppet over like mye som det tok.
        first = ViewTreeObserver.OnPreDrawListener {
            dropFirst()
            val t0 = android.os.SystemClock.uptimeMillis()
            levels.forEach { v -> v.row?.buildLayer(); v.content?.buildLayer() }
            leaving?.apply { row?.buildLayer(); content?.buildLayer() }
            run(what, android.os.SystemClock.uptimeMillis() - t0)
            true
        }.also { viewTreeObserver.addOnPreDrawListener(it) }
        invalidate()
    }
    private fun dropFirst() { first?.let { viewTreeObserver.removeOnPreDrawListener(it) }; first = null }

    private fun run(what: String, builtMs: Long) {
        frames = Perf.slideStart(what, builtMs)
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = MenuSlide.MS
            interpolator = LinearInterpolator()      // myk start og stopp ligger i MenuSlide.ease
            addUpdateListener { if (gliding) { slide.at(it.animatedValue as Float); this@ShowroomMenu.apply() } }
            addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(a: Animator) { stop() } })
            start()
        }
    }

    /** Gjør en glidning ferdig nå. */
    private fun stop() {
        if (!gliding) return
        gliding = false
        dropFirst()
        anim?.apply { removeAllListeners(); removeAllUpdateListeners(); cancel() }
        anim = null
        slide.finish()
        settle()
        frames?.let { Perf.slideEnd(it) }; frames = null
    }

    /** Målet er nådd: bort med det som er borte, og ingenting ligger igjen i grafikklag. */
    private fun settle() {
        for (l in levels.size - 1 downTo slide.goal + 1) drop(l)
        leaving?.let { remove(it) }; leaving = null
        levels.forEach { v ->
            v.row?.end(); v.content?.end()
            v.row?.invalidate()
            v.row?.visibility = if (v.at == slide.goal || v.at == lineAt()) VISIBLE else INVISIBLE
            v.content?.visibility = if (v.at == slide.goal) VISIBLE else INVISIBLE
        }
        arrange(); apply()
    }

    /** Et drag som begynner på en av knappene over eller ved siden av listen, ruller den også: joysticken drar der musa står. */
    private var grip: MotionEvent? = null
    private var dragged: Scroller? = null
    private val slop = android.view.ViewConfiguration.get(ctx).scaledTouchSlop
    private fun onLine(x: Float, y: Float) = (levels.mapNotNull { it.row } + crumbs).any { p ->
        p.hots.any { h -> h.visibility == VISIBLE && x - p.left - p.translationX in h.left.toFloat()..h.right.toFloat() && y - p.top - p.translationY - h.translationY in h.top.toFloat()..h.bottom.toFloat() }
    }
    private fun drag(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragged = null; grip?.recycle()
                grip = if (question == null && levels.getOrNull(slide.goal)?.scroll?.long == true && onLine(e.x, e.y)) MotionEvent.obtain(e) else null
            }
            MotionEvent.ACTION_MOVE -> grip?.let { g ->
                if (dragged == null && kotlin.math.abs(e.y - g.y) > slop) {
                    dragged = levels.getOrNull(slide.goal)?.scroll
                    val stop = MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_CANCEL }; super.dispatchTouchEvent(stop); stop.recycle()
                    dragged?.onTouchEvent(g)
                }
                dragged?.onTouchEvent(e)
            }
            else -> { dragged?.onTouchEvent(e); grip?.recycle(); grip = null; if (dragged != null) { dragged = null; return true } }
        }
        return dragged != null
    }

    /** Fingeren eller musa trykker mens det glir: gjør det ferdig først, og la trykket treffe det som da står der. */
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            stop()
            if (isLayoutRequested && width > 0) {
                measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
                layout(left, top, right, bottom)
            }
        }
        return drag(e) || super.dispatchTouchEvent(e)
    }

    private fun View.moved(by: Float) { (this as Gliding).off = by }
    private fun View.fade(a: Float) {
        // Aldri helt borte under en glidning: da ville bildet av siden først blitt laget midt i den
        val glass = (this as Gliding).glass
        glass.alpha = max(if (gliding) 1 else 0, (a * 255).roundToInt())
        if (layerType == LAYER_TYPE_HARDWARE) setLayerPaint(glass)
    }
    private fun View.begin() = setLayerType(LAYER_TYPE_HARDWARE, (this as Gliding).glass)
    private fun View.end() { moved(0f); setLayerType(LAYER_TYPE_NONE, null) }

    // ---------------------------------------------------------------- plassering og tegning

    override fun onMeasure(w: Int, h: Int) {
        val pw = MeasureSpec.getSize(w); val ph = MeasureSpec.getSize(h)
        setMeasuredDimension(pw, ph)
        k = Showroom.scale(pw, ph)
        levels.forEach { v ->
            v.row?.k = k; v.cards.k = k; v.choice?.let { it.k = k; fit(it, pw, ph / k) }
            v.row?.let { fit(it, pw, it.tall + OVER + BELOW) }
            v.scroll?.let { it.setFadingEdgeLength((EDGE * k).toInt()); fit(it, pw, ph / k) }
        }
        crumbs.k = k; fit(crumbs, pw, CRUMB_TALL)
        question?.let { it.k = k; fit(it, pw, ph / k) }
    }
    private fun fit(v: View, w: Int, h: Float) = v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec((h * k).roundToInt(), MeasureSpec.EXACTLY))

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        fun put(v: View, y: Float) { val p = (y * k).roundToInt(); v.layout(0, p, v.measuredWidth, p + v.measuredHeight) }
        levels.forEach { v -> v.row?.let { put(it, TOP - OVER) }; v.scroll?.let { put(it, 0f) }; v.choice?.let { put(it, 0f) } }
        put(crumbs, CRUMB_FROM)
        question?.let { put(it, 0f) }
        if (changed) { arrange(); apply() }
    }

    override fun dispatchDraw(c: Canvas) {
        val a = slide.carAlpha()
        car?.let { b ->
            if (a > 0f) {
                carPaint.alpha = (a * 255).roundToInt()
                // Et helt bilde (bredt som skjermen) legges der det hører hjemme; et bilde av bare bilen settes midt på gulvet
                if (carTop >= 0f) carAt.set(0f, carTop * height, width.toFloat(), height.toFloat())
                else { val s = min(620 * k / b.width, 250 * k / b.height); carAt.set((width - b.width * s) / 2, height - 14 * k - b.height * s, (width + b.width * s) / 2, height - 14 * k) }
                c.drawBitmap(b, null, carAt, carPaint)
            }
        }
        super.dispatchDraw(c)
    }

    override fun drawChild(c: Canvas, v: View, time: Long): Boolean {
        if (v === crumbs && crumbs.rolled < LID) { lid.alpha = ((1 - crumbs.rolled / LID) * 255).toInt(); c.save(); c.scale(k, k); c.drawRect(0f, 0f, width / k, LID, lid); c.restore() }
        val off = (v as? Gliding)?.off ?: 0f
        if (off == 0f) return super.drawChild(c, v, time).also { if (slide.switching && v is Row && v.strip) underline(c, v) }
        c.save(); c.translate(0f, off)
        return super.drawChild(c, v, time).also { c.restore() }
    }

    /** Streken på vei fra det gamle valget til det nye. Tegnes her, så linjen selv ikke må tegnes på nytt for hvert bilde. */
    private fun underline(c: Canvas, r: Row) {
        c.save(); c.translate(r.left + r.translationX, r.top + r.translationY); c.scale(k, k)
        val t = slide.underline()
        r.streak(c, underFrom + (r.chosen - underFrom) * t, ColorUtils.blendARGB(r.colorOf(underFrom), r.colorOf(r.chosen), t))
        c.restore()
    }

    // ---------------------------------------------------------------- spørsmålet før noe slettes

    /** Et spørsmål med store svar. Lukkes i det samme det er svart; [answer] får ingenting når det lukkes uten svar. */
    fun ask(text: String, more: String, answers: List<String>, answer: (Int) -> Unit) {
        dropQuestion(); stop()
        val color = levels.getOrNull(slide.goal)?.color ?: return
        val w = ShowroomAsk(context, text, more, answers, color, f, answer) { answered() }
        question = w
        addView(w)
        behind(true)
        if (Showroom.moves(context)) { w.alpha = 0f; w.animate().alpha(1f).setDuration(160).withLayer() }
    }

    /** Spørsmålet er lukket: det som ligger bak, kan trykkes igjen med en gang, og spørsmålet toner ut. */
    private fun answered() {
        val w = question ?: return
        question = null
        behind(false)
        if (Showroom.moves(context) && isShown) w.animate().alpha(0f).setDuration(130).withLayer().withEndAction { removeView(w) } else removeView(w)
    }

    /** Lukk spørsmålet uten å svare. Gir false når det ikke er noe. */
    fun closeQuestion(): Boolean { val w = question ?: return false; w.leave(); return true }

    /** Bort uten å tone: menyen lukkes, eller skjermen er borte. */
    private fun dropQuestion() {
        question?.leave()
        for (i in childCount - 1 downTo 0) (getChildAt(i) as? ShowroomAsk)?.let { it.animate().cancel(); removeView(it) }
    }

    /** Musa skal bare finne svarene, ikke knappene bak dem. */
    private fun behind(on: Boolean) {
        for (i in 0 until childCount) getChildAt(i).let {
            if (it !is ShowroomAsk) it.importantForAccessibility = if (on) IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }
    }

    /** Bilen er slått av, eller en annen app er fremme: menyen skal stå på siden, ikke på et spørsmål eller valgene, når skjermen kommer tilbake. */
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) return
        dropQuestion()
        if (choosing) { stop(); slide.back(); slide.finish(); moved(); rebuild(); settle() }
    }

    // ---------------------------------------------------------------- bilen (bildet fra telefonen)

    private var carWanted = false
    /** Et eldre bilde som ble ferdig lest etter et nyere, skal ikke vises. */
    private var carNo = 0

    /** Bildene fra telefonen er endret eller slettet mens menyen er åpen. */
    fun carChanged() { if (carWanted) { carWanted = false; car = null; invalidate(); loadCar() } }

    private fun loadCar() {
        if (carWanted) return
        carWanted = true
        val no = ++carNo
        val path = CarViews.path(context, CarViews.MENU) ?: return
        Thread({
            val got = runCatching {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, o)
                val w = o.outWidth; val h = o.outHeight
                if (w <= 0 || h <= 0) return@runCatching null
                val s = BitmapFactory.Options().apply { inSampleSize = max(1, w / 1920) }
                if (w >= h * 2.4f && o.outMimeType == "image/jpeg") {
                    // Hele scenen: bare delen under kategoriene hentes, resten er dekket uansett
                    val top = (h * 0.54f).toInt()
                    @Suppress("DEPRECATION") val d = BitmapRegionDecoder.newInstance(path, false) ?: return@runCatching null
                    try { d.decodeRegion(Rect(0, top, w, h), s) to top / h.toFloat() } finally { d.recycle() }
                } else BitmapFactory.decodeFile(path, s)?.let { it to -1f }
            }.logFail("the car in the menu").getOrNull()
            post {
                val b = got?.first ?: return@post
                if (carWanted && no == carNo) { car = b; carTop = got.second; invalidate() }
            }
        }, "carlink-menu-car").start()
    }

    /** Menyen er lukket: slipp sidene, bilen og ikonene. */
    fun release() {
        dropQuestion()
        stop()
        for (l in levels.size - 1 downTo 0) drop(l)
        slide.jump(emptyList())
        carWanted = false; car = null
        icons.clear(); Showroom.release()
    }

    private val icons = HashMap<String, Showroom.Pic>()
    private fun icon(res: Int, color: Int) = icons.getOrPut("$res,$color,$k") {
        Showroom.pic(ResourcesCompat.getDrawable(resources, res, null)!!.mutate(), 126f, color, Showroom.Gloss.MENU, k)
    }

    // ---------------------------------------------------------------- linjen med ikoner

    private inner class Row(ctx: Context, val subs: List<ShowPage.Sub>, val level: Int, val color: Int) : HotPane(ctx), Gliding {
        override var off = 0f
        override val glass = Paint()
        /** Ligger øverst: bare navnene synes, og det valgte har en lysstrek under. */
        var strip = false
            set(v) { if (field != v) { field = v; placeHots(); invalidate() } }
        var quiet = false
            set(v) { if (field != v) { field = v; invalidate() } }
        var chosen = -1
            set(v) { if (field != v) { field = v; invalidate() } }

        /** Navnene og lyset kan tones som de er, uten et ekstra bilde for hver gang listen flytter seg. */
        override fun hasOverlappingRendering() = false

        private val top = level == 0
        private val n = if (top) subs.size else max(subs.size, 2)
        private val pitch = (1848f + 18f) / n
        private val wide = pitch - 18f
        private val size: Float
        private val label: TextPaint
        private val names: List<StaticLayout>
        private val texts: List<StaticLayout?>
        val tall: Float

        init {
            atOnce = true
            // Navnene får den størrelsen som er valgt, så lenge alle får plass på én linje i kolonnen sin (også når de vokser)
            val want = (if (top) 30f else 36f) * f
            val room = if (top) pitch - 10f else wide - 34f - 20f
            val widest = subs.maxOf { Showroom.text(want).measureText(it.name) }
            size = if (widest > room) want * room / widest else want
            label = Showroom.text(size)
            names = subs.map { Showroom.layout(it.name, label, ceil(label.measureText(it.name)) + 1) }
            val small = Showroom.text(21f * f, Showroom.SUB, Showroom.plain)
            texts = subs.map { s -> if (top) null else s.text?.takeIf { it.isNotBlank() }?.let { Showroom.layout(it, small, wide - 186f - 22f, 1.25f) } }
            val free = LABEL_SUB - size * 0.62f - 30f - 6f
            tall = ROW + max(0f, (texts.maxOf { it?.height ?: 0 }) - free)
            subs.forEachIndexed { i, s -> hot(s.name, 0f, 0f, 1f, 1f) { press(level, i) } }
            placeHots()
        }

        private fun placeHots() = hots.forEachIndexed { i, h ->
            val l = 36f + i * pitch
            // Øverst: fra kanten av skjermen og ned til ‹-raden
            val t = if (strip) tall + 80f - (TOP - OVER) else OVER
            move(h, l, t, l + wide, if (strip) t + 78f else t + tall)
        }

        override fun paint(c: Canvas) = subs.forEachIndexed { i, s ->
            val l = 36f + i * pitch; val h = hots[i].eased; val glow = h * light
            val col = if (top) Showroom.groupColors[i] else color
            val cx = if (top) l + wide / 2 else l + 93f
            val g = min(glow, 1f)
            // Lyset, ikonet og speilingen
            if (!quiet) {
                Showroom.floorLight(c, cx, OVER + 138f, if (top) wide / 2 else 97f, col, h, light)
                c.save()
                val grow = 1 + (if (top) 0.17f else 0.12f) * h
                c.translate(0f, (if (top) -8f else -3f) * h); c.scale(grow, grow, cx, OVER + 63f)
                icon(s.icon, col).draw(c, cx - 63f, OVER)
                c.restore()
            }
            // Navnet
            val t = names[i]; val w = t.widest()
            val y = OVER + tall - ROW + if (top) LABEL else LABEL_SUB
            val x = if (top) cx - w / 2 else l + 34f
            val sel = i == chosen
            c.save()
            val grow = 1 + (if (quiet) 0.06f else 0.1f) * h
            c.scale(grow, grow, if (top) cx else x, y)
            Showroom.halo(c, t, x, y - t.height / 2f, col, 0.85f * g)
            c.translate(x, y - t.height / 2f)
            label.color = if (!quiet) Showroom.WHITE else if (sel) 0xFFE4E4E6.toInt() else if (h > 0.5f) Showroom.WHITE else 0xFFB4B7BC.toInt()
            t.draw(c)
            c.restore()
            texts[i]?.let { c.save(); c.translate(l + 186f, OVER + 32f); it.draw(c); c.restore() }
            if (sel && !slide.switching) streak(c, i.toFloat(), col)
        }

        fun colorOf(i: Int) = if (top) Showroom.groupColors[i] else color

        /** Lysstreken under det valgte navnet. [at] = nummeret i linjen; mellom to numre er den på vei fra det ene til det andre. */
        fun streak(c: Canvas, at: Float, col: Int) {
            val m = 36f + at * pitch + wide / 2; val u = OVER + tall + 5f
            Showroom.spot(c, m, u, wide * 0.42f, 9f, col, 0.85f); Showroom.spot(c, m, u, wide * 0.285f, 2.2f, Showroom.WHITE, 1f)
        }
    }

    // ---------------------------------------------------------------- «‹ Joystick · Pointer»

    private inner class Crumbs(ctx: Context) : HotPane(ctx) {
        private val h1 = Showroom.text(46f * f); private val b = Showroom.text(33f * f); private val em = Showroom.text(33f * f, Showroom.QUIET, Showroom.narrowPlain)
        private val mark = Showroom.text(52f * f); private val small = Showroom.text(21f * f, Showroom.SUB, Showroom.plain)
        private val back = hot("Back", 36f, 79f - CRUMB_FROM, 324f, 149f - CRUMB_FROM) { this@ShowroomMenu.back() }

        /** Så langt er listen under rullet: stien følger med, og toner ut. */
        var rolled = 0f

        init { atOnce = true }

        fun arrange(y: Float) {
            back.visibility = if (slide.goal > 0 && MenuList.path(y) > 0f) VISIBLE else GONE
            back.translationY = -y * k
            val right = 36f + if (slide.goal > 0) max(288f, widthOf(names()) + 24f) else 288f
            if (back.box.right != right) move(back, 36f, 79f - CRUMB_FROM, right, 149f - CRUMB_FROM) else shifted()
            invalidate()
        }
        private fun before(n: List<String>) = n.dropLast(1).joinToString(" · ") + " ·"
        private fun widthOf(n: List<String>) = mark.measureText("‹") + 14f + (if (n.size > 1) em.measureText(before(n)) + 14f else 0f) + b.measureText(n.last())

        override fun paint(c: Canvas) {
            val all = slide.path.mapIndexed { i, key -> nameOf(i, key) }
            for (i in 0..all.size) {
                val a = slide.crumbAlpha(i) * MenuList.path(rolled); if (a <= 0f) continue
                val y = 111f - CRUMB_FROM + (i - slide.depth) * 34f - rolled
                if (i == 0) {
                    val x = put(c, h1, "Settings", 36f, y + 1f, Showroom.WHITE, a) + 20f
                    put(c, small, TextUtils.ellipsize(status, small, Showroom.W - x - 36f, TextUtils.TruncateAt.END).toString(), x, y, Showroom.SUB, a)
                    continue
                }
                val now = all.take(i); val color = levels.getOrNull(1)?.color ?: Showroom.WHITE; val gone = leaving
                // Under et bytte: først det gamle navnet ut, så det nye inn. Det som er likt i begge («‹ Joystick ·»), står
                if (gone == null || i != slide.goal) path(c, now, y, color, a, a)
                else if (slide.oldAlpha() > 0f) path(c, leavingNames, y, gone.color, if (same(now)) a else a * slide.oldAlpha(), a * slide.oldAlpha())
                else path(c, now, y, color, if (same(now)) a else a * slide.newAlpha(), a * slide.newAlpha())
            }
        }
        private fun same(n: List<String>) = n.size > 1 && n.size == leavingNames.size && n.dropLast(1) == leavingNames.dropLast(1)

        /** [a] = synligheten til det foran navnet, [last] = til navnet selv. */
        private fun path(c: Canvas, n: List<String>, y: Float, color: Int, a: Float, last: Float) {
            val h = back.eased; val grow = 1 + 0.06f * h; val w = widthOf(n)
            c.save(); c.scale(grow, grow, 36f, y)
            Showroom.spot(c, 36f + w / 2, y, w * 0.75f, 40f * f, color, 0.45f * h * light * a)
            var x = put(c, mark, "‹", 36f, y - 4f, color, a) + 14f
            if (n.size > 1) x = put(c, em, before(n), x, y, Showroom.QUIET, a) + 14f
            put(c, b, n.last(), x, y, Showroom.WHITE, last)
            c.restore()
        }
        private fun put(c: Canvas, p: TextPaint, t: String, x: Float, y: Float, color: Int, a: Float): Float {
            p.color = Showroom.alpha(color, a); c.drawText(t, x, y + p.base(), p); return x + p.measureText(t)
        }
    }

    // ---------------------------------------------------------------- innstillingene

    /** Ruller bare når alt ikke får plass. */
    private inner class Scroller(ctx: Context, val cards: ShowroomCards) : ScrollView(ctx), Gliding {
        override var off = 0f
        override val glass = Paint()
        init {
            isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER; isVerticalFadingEdgeEnabled = true
            addView(cards, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        override fun onScrollChanged(l: Int, t: Int, ol: Int, ot: Int) { super.onScrollChanged(l, t, ol, ot); cards.scrolled = t / k; cards.shifted(); rolled() }
        val long get() = cards.height > height
        /** Mykt når det er mer nedover, og smalere enn øverst. */
        override fun getBottomFadingEdgeStrength() = ((cards.height - height - scrollY) / (EDGE_LOW * k)).coerceIn(0f, 1f) * EDGE_LOW / EDGE
    }
}

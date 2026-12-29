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
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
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
    class Choice(val way: PickWay, val options: List<String>, val selected: Int, val curve: ((Int) -> ((Double) -> Double))?,
                 /** Mange muligheter: listen kan rulles. */ val long: Boolean = false, /** Det som står i raden, når det er noe annet enn navnet på muligheten. */ value: String? = null,
                 /** Muligheten som åpner en liste til. */ val inner: Inner? = null, val pick: (Int) -> Unit) : Kind {
        val shown = value ?: options.getOrNull(selected)
        /** ⇄ rett i raden; ellers åpnes valgene. */
        val swaps get() = way == PickWay.SWAP && options.size == 2
    }
    /** Mulighet nummer [at] velger ikke noe selv, men åpner valgene [open] gir, med navnet [title]. Null = det er ikke noe å velge mellom. */
    class Inner(val at: Int, val title: String, val open: () -> Choice?)
    class Slide(val max: Int, val step: Int, var value: Int, val set: (Int) -> Unit) : Kind
    /** Bare tekst ([Card.title]). */
    class Note(val color: Int) : Kind

    val subs = ArrayList<Sub>()
    val cards = ArrayList<Card>()
}

/**
 * Menyen i Showroom: kategoriene svever over gulvet; trykkes en, sklir linjen opp og toner ut mens underkategoriene kommer inn nedenfra.
 * Et flervalg er ett nivå til ([ShowroomChoice]): valgene kommer inn på samme måte, og underkategoriene blir liggende øverst.
 * [side]: menyen i Classic (Menu style → New). Den samme menyen, men den går mot høyre: linjene er kolonner, og den man kom fra, blir liggende
 * smal til venstre. Er valgene for en innstilling åpne, ligger de andre innstillingene på siden der ([Column]). Kategoriene står høyere på
 * startbildet enn til venstre ([MenuColumn]), og bak undersidene er det farge ([MenuLight]).
 *
 * Knappene (det som kan treffes) flyttes til de nye plassene med en gang; bare det som tegnes, glir. Derfor treffer et trykk underveis alltid
 * det som vises når glidningen er gjort ferdig, og musa får aldri plasser som er på vei. Under glidningen er hver linje ett ferdig bilde
 * (grafikklag) som flyttes og tones; ingenting tegnes på nytt. Unntaket er kategoriene mot høyre mens de også flytter seg i høyden ([Line.shifts]).
 */
@SuppressLint("ViewConstructor")
class ShowroomMenu(ctx: Context, private val book: Book, private val side: Boolean = false) : ViewGroup(ctx) {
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

        // Mot høyre: [NARROW] = der kolonnen ligger når man har gått videre, [AT] = der den nye kommer (kategoriene: [AT0])
        const val NARROW = 36f; const val AT = 470f; const val AT0 = 304f; const val RIGHT = 1884f
        const val UP = MenuColumn.UP; const val LOW = MenuColumn.LOW; const val SUB_WIDE = 540f; const val NARROW_WIDE = 400f
        /** Så mye plass har en kolonne på hver side til lyset og det som vokser. */
        const val AIR = 36f
        /** Så langt over og under plassen sin kan ett navn i en kolonne tegne. */
        const val SPILL = 60f
    }

    /** Linjen og innstillingene på ett nivå, eller valgene for én innstilling ([choice]). */
    private inner class Level(val at: Int, var page: ShowPage, val color: Int, val choice: ShowroomChoice? = null) {
        /** Er dette en liste innenfor en annen: hvor langt den andre var rullet. Tilbake går dit. */
        var outer: Int? = null
        val row: Line? = page.subs.takeIf { it.isNotEmpty() }?.let { if (side) SideRow(context, it, at, color) else Row(context, it, at, color) }
        /** De andre innstillingene på siden, mens valgene for en av dem er åpne. */
        var column: Column? = null
        /** Linjen som kan ligge øverst (eller til venstre) når man er lenger nede. */
        val line: Line? get() = row ?: column
        /** Venstre kant på innholdet. */
        val left = if (!side) 36f else if (row != null) AT + SUB_WIDE + 24f else AT
        val cards = ShowroomCards(context, color, f, if (side) UP else if (row == null) TOP else TOP + row.tall + 22f, if (side) RIGHT - left else WIDE, side && row != null) { c, k -> choose(c, k) }
        val scroll: Scroller? = if (at == 0 || choice?.long == false) null else Scroller(context, choice ?: cards)
        /** Det som kommer inn under linjen. */
        val content: View? get() = scroll ?: choice
        val rise get() = if (!side) (row?.tall ?: ROW) + 80f else if (at == 0) AT0 - NARROW else AT - NARROW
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
        openedAt = if (side) android.os.SystemClock.uptimeMillis() else 0L
        dropQuestion()
        stop()
        slide.jump(path)
        for (l in levels.size - 1 downTo 0) drop(l)
        for (l in 0..path.size) add(l)
        moved()
        light(false)
        settle()
        loadCar()
    }

    /** Verdiene er endret: hent siden på nytt, uten at noe flytter seg. Er valgene for en innstilling åpne, hentes siden når man kommer tilbake til den. */
    fun rebuild() {
        val l = levels.getOrNull(slide.goal) ?: return
        if (l.at == 0) return
        if (l.choice != null) { fresh(null); return }
        val page = fetch(l.at)
        if (page.subs.map { it.name + it.text } != l.page.subs.map { it.name + it.text }) {
            // Underkategorier er kommet til eller borte (musa slått av eller på)
            val y = l.scroll?.scrollY ?: 0
            stop(); drop(l.at); add(l.at, page); settle(); levels[l.at].scroll?.let { s -> s.post { s.scrollTo(0, y) } }
        } else { l.page = page; l.cards.set(page.cards) }
    }

    /** Valgene er åpne: verdiene i kolonnen ved siden av hentes på nytt. [picked] = det som nettopp ble valgt i den som er åpen. */
    private fun fresh(picked: String?) { val at = slide.goal - 1; levels.getOrNull(at)?.column?.update(fetch(at).cards, picked) }

    fun back(): Boolean {
        val y = levels.getOrNull(slide.goal)?.outer ?: return leave()
        // Fra appene til funksjonene, som de var
        val title = setting
        val c = fetch(slide.goal - 1).cards.firstOrNull { it.title == title } ?: return leave()
        swap(title, c, c.kind as? ShowPage.Choice ?: return leave(), y, " (back)")
        return true
    }

    /** Ett nivå opp, også når det er en liste innenfor en annen som står åpen. */
    private fun leave(): Boolean {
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
    private fun choose(c: ShowPage.Card, k: ShowPage.Choice) { stop(); val l = levels.getOrNull(slide.goal) ?: return; go(l.at, l.page.subs.size + l.page.cards.indexOf(c), c to k) }

    private fun go(level: Int, key: Int, opens: Pair<ShowPage.Card, ShowPage.Choice>?) {
        val from = name()
        stop()
        val names = names(); val before = slide.path.take(slide.goal); val old = slide.goal
        val state = opens?.second?.let { PickState(it.way, it.options.size, it.selected) }
        if (!slide.press(level, key, state)) return
        moved()
        light(old > 0)
        if (slide.goal < old && before.getOrNull(level) == key) { rebuild(); glide("$from → ${name()} (back)"); return }
        for (l in levels.size - 1 downTo level + 1) if (slide.switching && l == old) leaving = levels.removeAt(l) else drop(l)
        if (slide.switching) { underFrom = before[level]; leavingNames = names }
        opened = opens?.first?.title ?: ""
        if (side && opens != null) levels[level].let { l -> if (l.line == null) l.column = Column(context, l).also { addView(it, indexOfChild(crumbs)) } }
        add(level + 1, choice = opens?.let { (c, k) ->
            valuesOf(c, k, state!!)
        })
        glide("$from → ${name()}")
    }
    private fun valuesOf(c: ShowPage.Card, k: ShowPage.Choice, state: PickState) =
        ShowroomChoice(context, c, k, state, Showroom.groupColors[slide.path[0]], f, if (side) RIGHT - AT else WIDE, side, { fresh(it) }, { enter(it) }) { leave() }

    /** «An app …»: listen innenfor. */
    private fun enter(i: ShowPage.Inner) {
        val y = levels.getOrNull(slide.goal)?.scroll?.scrollY ?: 0
        val k = i.open() ?: return
        setting = opened
        swap(i.title, ShowPage.Card(i.title, null, k), k, null, "")
        levels[slide.goal].outer = y
    }

    /** Valgene som står åpne, byttes ut; alt annet står. [y] = så langt skal de være rullet (null = så det valgte synes). */
    private fun swap(title: String, c: ShowPage.Card, k: ShowPage.Choice, y: Int?, how: String) {
        val from = name(); stop()
        val names = names(); val at = slide.goal; val state = PickState(k.way, k.options.size, k.selected)
        if (!slide.swap(state)) return
        leaving = levels.removeAt(at); underFrom = slide.path[at - 1]; leavingNames = names
        opened = title
        add(at, choice = valuesOf(c, k, state))
        levels[at].scroll?.begin = y
        glide("$from → ${name()}$how")
    }
    /** Innstillingen listen innenfor hører til. */
    private var setting = ""

    /** Siden som vises, til loggen. */
    val where get() = name()
    /** «Joystick · Pointer», til loggen. */
    private fun name() = names().takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: "Settings"
    private fun names() = slide.path.take(slide.goal).mapIndexed { i, key -> nameOf(i, key) }
    /** Navnet på innstillingen som er åpnet. */
    private var opened = ""
    /** Navnet på det som er valgt på nivå [level]: en underkategori, ellers innstillingen. */
    private fun nameOf(level: Int, key: Int) = levels.getOrNull(level)?.page?.let { p -> p.subs.getOrNull(key)?.name ?: opened } ?: ""

    /** Navnet på underkategorien som er valgt i nivå 1, eller null. */
    private fun sub() = slide.path.getOrNull(1)?.let { levels.getOrNull(1)?.page?.subs?.getOrNull(it)?.name }
    private fun fetch(l: Int) = book.page(slide.path[0], if (l > 1) sub() else null)
    private fun moved() = book.moved(slide.path.firstOrNull()?.takeIf { slide.goal > 0 }, if (slide.goal > 1) sub() else null)

    private fun add(l: Int, ready: ShowPage? = null, choice: ShowroomChoice? = null) {
        val page = ready ?: if (choice != null) ShowPage() else if (l == 0) ShowPage().apply { subs += book.groups } else fetch(l)
        val color = if (l == 0) 0 else Showroom.groupColors[slide.path[0]]
        val v = Level(l, page, color, choice)
        levels.add(l, v)
        // Innholdet ligger under alle linjene: listen dekker hele høyden, og ville ellers tatt trykkene på linjen øverst
        v.scroll?.let { addView(it, 0); if (choice == null) v.cards.set(page.cards) }
        if (v.scroll == null) choice?.let { addView(it, 0) }
        v.row?.let { addView(it, indexOfChild(crumbs)) }
        if (question != null) behind(true)
    }

    private fun drop(l: Int) = remove(levels.removeAt(l))
    private fun remove(v: Level) { v.row?.let { removeView(it) }; v.column?.let { removeView(it) }; v.scroll?.let { removeView(it) }; v.choice?.let { removeView(it) } }

    // ---------------------------------------------------------------- glidningen

    /** Linjen som ligger øverst og kan trykkes, når nivået [goal] vises. */
    private fun lineAt() = (slide.goal - 1 downTo 0).firstOrNull { levels.getOrNull(it)?.line != null } ?: -1
    /** Dybden linjen på [v] tegnes for: den blir liggende øverst så lenge nivåene under ikke har noen egen linje. Mot høyre har de alltid en. */
    private fun depthOf(v: Level, at: Float) = slide.depthOf(v.at, !side && levels.getOrNull(v.at + 1)?.let { it.row == null } ?: false, at)

    /** Alt som kan trykkes, settes der det skal stå i målet. */
    private fun arrange() {
        val line = lineAt(); val goal = slide.goal.toFloat(); val y = levels.getOrNull(slide.goal)?.scrolled ?: 0f
        for (v in levels) {
            val here = v.at == slide.goal; val above = v.at == line
            if (side) v.line?.apply {
                translationX = slide.y(v.at, v.rise, goal).coerceAtLeast(-2 * v.rise) * k
                chosen = if (v.at < slide.goal) slide.path[v.at] else -1
                strip = above
                live((here || above) && (this !is Column || above))
                shifted()
            } else v.row?.apply {
                // Det som står over listen, følger med når den er rullet
                translationY = (slide.y(v.at, v.rise, depthOf(v, goal)).coerceAtLeast(-2 * v.rise) - y) * k
                chosen = if (v.at < slide.goal) slide.path[v.at] else -1
                strip = above
                live((here || above) && MenuList.line(y, above) > 0f)
                shifted()
            }
            if (v.choice == null) v.scroll?.apply { pane.live(here); pane.shifted() }
            v.choice?.apply { live(here); shifted() }
        }
        leaving?.apply { this.line?.live(false); scroll?.pane?.live(false); choice?.live(false) }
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
            if (side) v.line?.apply {
                off = (now - slide.y(v.at, v.rise, slide.goal.toFloat()) + up) * k
                fade(if (this is Column) slide.columnAlpha(v.at) else slide.alpha(v.at) * a)
                passed = slide.passed(v.at); quiet = passed > 0.5f
            } else v.row?.apply {
                val d = depthOf(v, slide.depth)
                off = (slide.y(v.at, v.rise, d) - slide.y(v.at, v.rise, depthOf(v, slide.goal.toFloat())) + up - (y - end)) * k
                fade(slide.alpha(v.at, d) * a); quiet = v.at - d < -0.5f
                alpha = MenuList.line(y, quiet)
            }
            v.content?.apply { moved((now + up) * k); fade(slide.cardsAlpha(v.at) * a) }
        }
        leaving?.apply { line?.fade(slide.oldAlpha()); content?.fade(slide.oldAlpha()) }
        crumbs.rolled = y
        crumbs.invalidate()
        invalidate()
    }

    private fun glide(what: String) {
        if (!Showroom.moves(context) || !isShown) { slide.finish(); settle(); return }
        gliding = true
        Hover.hold(MenuSlide.MS)
        arrange()
        // Bare det som synes et sted på veien, trenger plass i grafikkminnet
        val top = min(slide.depth, slide.goal.toFloat())
        levels.forEach { v ->
            if (depthOf(v, top) - v.at < 2) v.line?.let { if (!it.shifts || top >= 1f) it.begin(); it.visibility = VISIBLE }
            if (top - v.at < 1) v.content?.let { it.begin(); it.visibility = VISIBLE }
        }
        leaving?.apply { line?.begin(); content?.begin() }
        apply()
        // Den nye siden tegnes helt ferdig i sitt grafikklag i det første bildet, og først da begynner tiden å gå. Ellers ble det bildet
        // langt, og glidningen hoppet over like mye som det tok.
        first = ViewTreeObserver.OnPreDrawListener {
            dropFirst()
            val t0 = android.os.SystemClock.uptimeMillis()
            levels.forEach { v -> v.line?.build(); v.content?.build() }
            leaving?.apply { line?.build(); content?.build() }
            run(what, android.os.SystemClock.uptimeMillis() - t0)
            true
        }.also { viewTreeObserver.addOnPreDrawListener(it) }
        invalidate()
    }
    private fun dropFirst() { first?.let { viewTreeObserver.removeOnPreDrawListener(it) }; first = null }

    private fun run(what: String, builtMs: Long) {
        frames = Perf.slideStart(what, builtMs); Perf.menuGlides(true)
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
        Hover.ready()
        frames?.let { Perf.slideEnd(it); Perf.menuGlides(false) }; frames = null
    }

    /** Målet er nådd: bort med det som er borte, og ingenting ligger igjen i grafikklag. */
    private fun settle() {
        for (l in levels.size - 1 downTo slide.goal + 1) drop(l)
        leaving?.let { remove(it) }; leaving = null
        levels.forEach { v ->
            if (v.at >= slide.goal) v.column?.let { removeView(it); v.column = null }
            v.line?.end(); v.content?.end()
            v.line?.invalidate()
            v.line?.visibility = if (v.at == slide.goal || v.at == lineAt()) VISIBLE else INVISIBLE
            v.content?.visibility = if (v.at == slide.goal) VISIBLE else INVISIBLE
        }
        shade.settled()
        arrange(); apply()
    }

    /** Et drag som begynner på en av knappene over eller ved siden av listen, ruller den også: joysticken drar der musa står. */
    private var grip: MotionEvent? = null
    private var dragged: Scroller? = null
    private val slop = android.view.ViewConfiguration.get(ctx).scaledTouchSlop
    private fun onLine(x: Float, y: Float) = (levels.mapNotNull { it.line } + crumbs).any { p ->
        p.hots.any { h -> h.visibility == VISIBLE && x - p.left - p.translationX - h.translationX in h.left.toFloat()..h.right.toFloat() && y - p.top - p.translationY - h.translationY in h.top.toFloat()..h.bottom.toFloat() }
    }
    private fun drag(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragged = null; grip?.recycle()
                grip = if (question == null && levels.getOrNull(slide.goal)?.scroll?.let { it.long && (e.x < it.left || onLine(e.x, e.y)) } == true) MotionEvent.obtain(e) else null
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
    private fun View.build() { if (layerType == LAYER_TYPE_HARDWARE) buildLayer() }
    private fun View.end() { moved(0f); setLayerType(LAYER_TYPE_NONE, null) }

    // ---------------------------------------------------------------- plassering og tegning

    override fun onMeasure(w: Int, h: Int) {
        val pw = MeasureSpec.getSize(w); val ph = MeasureSpec.getSize(h)
        setMeasuredDimension(pw, ph)
        k = Showroom.scale(pw, ph)
        levels.forEach { v ->
            v.row?.k = k; v.cards.k = k; v.choice?.let { it.k = k; if (v.scroll == null) fit(it, pw, it.bottom()) }
            v.row?.let { fit(it, pw, it.tall + OVER + BELOW) }
            v.scroll?.let { it.setFadingEdgeLength((EDGE * k).toInt()); fit(it, pw, ph / k) }
            if (side) {
                // Hver kolonne og side er bare så bred som den må være: mindre å flytte og tone under en glidning
                v.line?.let { it.k = k; fit(it, ((it.wide + 2 * AIR) * k).roundToInt(), ph / k) }
                v.scroll?.let { fit(it, pw - x(v.left), ph / k) }; if (v.scroll == null) v.choice?.let { fit(it, pw - x(v.left), it.bottom()) }
            }
        }
        crumbs.k = k; fit(crumbs, pw, CRUMB_TALL)
        question?.let { it.k = k; fit(it, pw, ph / k) }
    }
    /** Der en flate står når innholdet i den (som begynner i x = 36) skal begynne i [at]. */
    private fun x(at: Float) = ((at - AIR) * k).roundToInt()
    private fun fit(v: View, w: Int, h: Float) = v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec((h * k).roundToInt(), MeasureSpec.EXACTLY))

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        fun put(v: View, y: Float, x: Int = 0) { val p = (y * k).roundToInt(); v.layout(x, p, x + v.measuredWidth, p + v.measuredHeight) }
        if (side) levels.forEach { v -> v.line?.let { put(it, 0f, x(if (v.at == 0) AT0 else AT)) }; v.content?.let { put(it, 0f, x(v.left)) } }
        else levels.forEach { v -> v.row?.let { put(it, TOP - OVER) }; v.content?.let { put(it, 0f) } }
        put(crumbs, crumbs.from)
        question?.let { put(it, 0f) }
        val rolled = levels.count { it.scroll?.start() == true } > 0
        if (changed || rolled) { arrange(); apply() }
    }

    override fun dispatchDraw(c: Canvas) {
        val a = slide.carAlpha()
        shade.now?.let { b ->
            val across = if (slide.switching && slide.goal == 1) slide.underline() else 1f
            shade.before?.let { lay(c, it, shade.oldAlpha(slide.depth, across)) }
            lay(c, b, shade.newAlpha(slide.depth, across))
        }
        car?.let { b ->
            if (a > 0f) {
                carPaint.alpha = (a * 255).roundToInt()
                // Et helt bilde (bredt som skjermen) legges der det hører hjemme; et bilde av bare bilen settes midt på gulvet
                if (side) { if (carTop >= 0f) carAt.set(carSpot) else { val s = min(702f / b.width, 330f / b.height); carAt.set(1282f - b.width * s / 2, 360f - b.height * s / 2, 1282f + b.width * s / 2, 360f + b.height * s / 2) }; carAt.set(carAt.left * k, carAt.top * k, carAt.right * k, carAt.bottom * k) }
                else if (carTop >= 0f) carAt.set(0f, carTop * height, width.toFloat(), height.toFloat())
                else { val s = min(620 * k / b.width, 250 * k / b.height); carAt.set((width - b.width * s) / 2, height - 14 * k - b.height * s, (width + b.width * s) / 2, height - 14 * k) }
                c.drawBitmap(b, null, carAt, carPaint)
            }
        }
        super.dispatchDraw(c)
        if (openedAt != 0L) { Perf.menuOpened(); AppLog.i("ui", "menu opened in ${android.os.SystemClock.uptimeMillis() - openedAt} ms"); openedAt = 0L }
    }
    /** Da menyen begynte å åpne seg, til den er tegnet første gang (0 = ingenting å måle). */
    private var openedAt = 0L

    override fun drawChild(c: Canvas, v: View, time: Long): Boolean {
        if (!side && v === crumbs && crumbs.rolled < LID) { lid.alpha = ((1 - crumbs.rolled / LID) * 255).toInt(); c.save(); c.scale(k, k); c.drawRect(0f, 0f, width / k, LID, lid); c.restore() }
        val off = (v as? Gliding)?.off ?: 0f
        if (off == 0f) return super.drawChild(c, v, time).also { if (slide.switching && v is Line && v.strip) underline(c, v) }
        c.save(); if (side) c.translate(off, 0f) else c.translate(0f, off)
        return super.drawChild(c, v, time).also { c.restore() }
    }

    /** Streken på vei fra det gamle valget til det nye. Tegnes her, så linjen selv ikke må tegnes på nytt for hvert bilde. */
    private fun underline(c: Canvas, r: Line) {
        c.save(); c.translate(r.left + r.translationX, r.top + r.translationY); c.scale(k, k)
        val t = slide.underline(); val from = r.place(underFrom); val to = r.place(r.chosen)
        r.streak(c, from + (to - from) * t, ColorUtils.blendARGB(r.colorOf(from), r.colorOf(to), t), if (side && from != to) slide.streakAlpha() else 1f)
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
        dropQuestion(); endTone()
        if (choosing) { stop(); slide.back(); slide.finish(); moved(); rebuild(); settle() }
    }

    // ---------------------------------------------------------------- fargen bak undersidene (bare mot høyre)

    private val shade = MenuShade<Bitmap>()
    private var toneIn: ValueAnimator? = null
    private val lightPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val lightAt = RectF()
    private fun lay(c: Canvas, b: Bitmap, a: Float) {
        if (a <= 0f) return
        lightPaint.alpha = (a * 255).roundToInt(); lightAt.set(0f, 0f, width.toFloat(), height.toFloat())
        c.drawBitmap(b, null, lightAt, lightPaint)
    }

    /** Fargen til kategorien som er åpen. Regnes ut utenfor skjermtråden; siden venter aldri på den. */
    private fun light(deep: Boolean) {
        val group = slide.path.firstOrNull() ?: return
        if (!side || MenuLight.of(group) == null) return
        if (shade.wanted == group) return
        endTone()
        if (!shade.want(group, deep)) return
        val t0 = android.os.SystemClock.uptimeMillis()
        Thread({
            val b = runCatching { MenuLight.picture(group)?.let { Bitmap.createBitmap(it, MenuLight.W, MenuLight.H, Bitmap.Config.ARGB_8888).apply { setHasAlpha(false); prepareToDraw() } } }
                .logFail("the colour behind the menu").getOrNull() ?: return@Thread
            val ms = android.os.SystemClock.uptimeMillis() - t0; val memory = Perf.memSummary()
            // Rett til skjermtråden: View.post kan miste den når menyen åpnes før den er festet til skjermen (en oppdatering som starter CarLink)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (!shade.came(group, b, isShown && Showroom.moves(context))) return@post
                AppLog.i("ui", "menu colour ${book.groups[group].name}: ready in ${android.os.SystemClock.uptimeMillis() - t0} ms (drawn in $ms ms, ${b.byteCount / 1024} kB), $memory")
                if (shade.toning) tone()
                invalidate()
            }
        }, "carlink-menu-colour").start()
    }
    private fun tone() {
        toneIn = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 240
            interpolator = LinearInterpolator()
            addUpdateListener { shade.tone(it.animatedValue as Float); this@ShowroomMenu.invalidate() }
            addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(a: Animator) { endTone() } })
        }
        toneIn?.start()
    }
    /** Toningen er ferdig, eller gjøres ferdig nå. */
    private fun endTone() {
        toneIn?.apply { removeAllListeners(); removeAllUpdateListeners(); cancel() }; toneIn = null
        shade.tone(1f)
        if (!slide.switching) shade.settled()
        invalidate()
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
                    if (side) return@runCatching scene(path, w, h)?.let { it to 0f }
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

    /**
     * Bilen i menyen mot høyre: utsnittet av scenen, 1,4 ganger så stort, tonet ut mot kantene (ellers synes bildekanten som en rett strek).
     * Tonen legges inn i bildet én gang, og bare utsnittet er i minnet.
     */
    private fun scene(path: String, w: Int, h: Int): Bitmap? {
        @Suppress("DEPRECATION") val d = BitmapRegionDecoder.newInstance(path, false) ?: return null
        val b = try { d.decodeRegion(sceneCut(w, h), BitmapFactory.Options().apply { inMutable = true; inSampleSize = max(1, w / 1920) }) } finally { d.recycle() } ?: return null
        return soften(b)
    }
    private fun sceneCut(w: Int, h: Int): Rect {
        val all = RectF(-64f, -424f, 2624f, 584f)
        return Rect(((carSpot.left - all.left) / all.width() * w).toInt(), ((carSpot.top - all.top) / all.height() * h).toInt(),
            ((carSpot.right - all.left) / all.width() * w).roundToInt(), min(h, ((carSpot.bottom - all.top) / all.height() * h).roundToInt()))
    }
    private fun soften(b: Bitmap): Bitmap? {
        val out = if (b.isMutable) b else b.copy(Bitmap.Config.ARGB_8888, true).also { b.recycle() } ?: return null
        out.setHasAlpha(true)
        val c = Canvas(out); c.density = 0; c.scale(out.width / carSpot.width(), out.height / carSpot.height()); c.translate(-carSpot.left, -carSpot.top)
        val tone = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
        tone.shader = RadialGradient(0f, 0f, 1f, intArrayOf(0xFF000000.toInt(), 0xFF000000.toInt(), 0), floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP)
            .apply { setLocalMatrix(Matrix().apply { setScale(620f, 330f); postTranslate(1282f, 375f) }) }
        c.drawRect(carSpot, tone)
        tone.shader = LinearGradient(0f, 490f, 0f, 580f, 0xFF000000.toInt(), 0, Shader.TileMode.CLAMP)
        c.drawRect(carSpot, tone)
        return out
    }
    /** Der bilen synes i menyen mot høyre. */
    private val carSpot = RectF(662f, 45f, 1902f, 580f)

    /** Menyen er lukket: slipp sidene, bilen og ikonene. */
    fun release() {
        dropQuestion()
        stop()
        for (l in levels.size - 1 downTo 0) drop(l)
        slide.jump(emptyList())
        carWanted = false; car = null
        if (shade.now != null) Thread({ Thread.sleep(3000); AppLog.i("ui", "menu closed: ${Perf.memSummary()}") }, "carlink-menu-memory").start()
        endTone(); shade.clear()
        if (side) Perf.menuClosed()
        icons.clear(); Showroom.release()
    }

    private val icons = HashMap<String, Showroom.Pic>()
    private fun icon(res: Int, color: Int, size: Float = 126f) = icons.getOrPut("$res,$color,$size,$k") {
        val d = ResourcesCompat.getDrawable(resources, res, null)!!.mutate()
        if (side) Showroom.pic(d, size, color, Showroom.Gloss.MENU, k, tail = 0f) else Showroom.pic(d, size, color, Showroom.Gloss.MENU, k)
    }

    // ---------------------------------------------------------------- linjen med ikoner

    /** En linje i menyen: noe å velge mellom, som blir liggende øverst (eller til venstre) når man går videre. */
    private abstract inner class Line(ctx: Context, val color: Int) : HotPane(ctx), Gliding {
        override var off = 0f
        override val glass = Paint()
        /** Ligger øverst: bare navnene synes, og det valgte har en lysstrek under. */
        var strip = false
            set(v) { if (field != v) { field = v; placeHots(); invalidate() } }
        var quiet = false
            set(v) { if (field != v) { field = v; invalidate() } }
        /** Nøkkelen til det valgte, som i [MenuSlide.path]. */
        var chosen = -1
            set(v) { if (field != v) { field = v; invalidate() } }
        /** Hvor langt den er kommet til den smale plassen, 0–1. */
        open var passed = 0f
        /** Navnene flytter seg i forhold til hverandre på vei til den smale plassen: da tegnes de rett på skjermen, ikke som ett ferdig bilde. */
        open val shifts get() = false
        /** Høyden i linjen øverst, og bredden på kolonnen til venstre. */
        open val tall = 0f
        open val wide = 0f
        protected abstract fun placeHots()
        /** Plassen til nøkkelen [key]. */
        open fun place(key: Int) = key
        open fun colorOf(i: Int) = color
        /** Lysstreken under det valgte navnet. [at] = nummeret i linjen; mellom to numre er den på vei fra det ene til det andre. */
        abstract fun streak(c: Canvas, at: Float, col: Int, a: Float)
        protected fun streak(c: Canvas, m: Float, y: Float, half: Float, core: Float, col: Int, a: Float) {
            Showroom.spot(c, m, y, half, 9f, col, 0.85f * a); Showroom.spot(c, m, y, core, 2.2f, Showroom.WHITE, a)
        }
        /** Navnene og lyset kan tones som de er, uten et ekstra bilde for hver gang listen flytter seg. */
        override fun hasOverlappingRendering() = false
    }

    private inner class Row(ctx: Context, val subs: List<ShowPage.Sub>, val level: Int, color: Int) : Line(ctx, color) {

        private val top = level == 0
        private val n = if (top) subs.size else max(subs.size, 2)
        private val pitch = (1848f + 18f) / n
        override val wide = pitch - 18f
        private val size: Float
        private val label: TextPaint
        private val names: List<StaticLayout>
        private val texts: List<StaticLayout?>
        override val tall: Float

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

        override fun placeHots() = hots.forEachIndexed { i, h ->
            val l = 36f + i * pitch
            // Øverst: fra kanten av skjermen og ned til ‹-raden
            val t = if (strip) tall + 80f - (TOP - OVER) else OVER
            move(h, l, t, l + wide, if (strip) t + 78f else t + tall)
        }

        override fun paint(c: Canvas) = subs.forEachIndexed { i, s ->
            val l = 36f + i * pitch; val h = hots[i].eased; val glow = h
            val col = if (top) Showroom.groupColors[i] else color
            val cx = if (top) l + wide / 2 else l + 93f
            val g = min(glow, 1f)
            // Lyset, ikonet og speilingen
            if (!quiet) {
                Showroom.floorLight(c, cx, OVER + 138f, if (top) wide / 2 else 97f, col, h)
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
            if (sel && !slide.switching) streak(c, i.toFloat(), col, 1f)
        }

        override fun colorOf(i: Int) = if (top) Showroom.groupColors[i] else color
        override fun streak(c: Canvas, at: Float, col: Int, a: Float) = streak(c, 36f + at * pitch + wide / 2, OVER + tall + 5f, wide * 0.42f, wide * 0.285f, col, a)
    }

    // ---------------------------------------------------------------- mot høyre: kolonnene

    /** Kategoriene eller underkategoriene under hverandre, med ikonet foran. Innholdet begynner i x = [AIR] på flaten. */
    private inner class SideRow(ctx: Context, val subs: List<ShowPage.Sub>, val level: Int, color: Int) : Line(ctx, color) {
        private val top = level == 0
        private val pitch = min(146f, (LOW - UP) / max(subs.size, 4))
        private val column = if (top) MenuColumn(subs.size) else null
        private val size = (if (top) 52f else 80f) * min(f, 1.12f)
        private val gap = if (top) 26f else 28f
        override val wide = if (top) NARROW_WIDE else SUB_WIDE
        private val textX = AIR + 22f + size + gap
        private val label = Showroom.text((if (top) 39f else 40f) * f)
        /** Hvert navn er så stort at det får plass også når kolonnen er smal. */
        private val names = subs.map { s ->
            val room = NARROW_WIDE - 22f - size - gap - 12f; val w = label.measureText(s.name); val p = TextPaint(label); if (w > room) p.textSize *= room / w
            Showroom.layout(s.name, p, ceil(p.measureText(s.name)) + 1)
        }
        private val small = Showroom.text(21f * f, Showroom.SUB, Showroom.plain)
        private val texts = subs.map { s -> if (top) null else s.text?.takeIf { it.isNotBlank() }?.let { Showroom.layout(it, small, SUB_WIDE - 22f - size - gap - 14f, 1.25f) } }
        private val talks = texts.any { it != null }
        // Forklaringene er borte når kolonnen er en firedel på vei, og navnene glir ned i midten
        override var passed = 0f
            set(v) { if (field != v) { field = v; if (talks || top) invalidate() } }
        override val shifts get() = top
        /** Midten av nummer [i], der kolonnen er nå. */
        private fun middle(i: Float) = column?.middle(i, passed) ?: (UP + (i + 0.5f) * pitch)

        init {
            atOnce = true
            subs.forEachIndexed { i, s ->
                val h = hot(s.name, 0f, 0f, 1f, 1f) { press(level, i) }
                // Kategoriene flytter seg i høyden: plassen rommer begge stedene og veien mellom
                val a = column?.let { min(it.top(i, 0f), it.top(i, 1f)) } ?: (UP + i * pitch); val b = column?.let { max(it.top(i + 1, 0f), it.top(i + 1, 1f)) } ?: (UP + (i + 1) * pitch)
                own(h, 0f, a - SPILL, wide + 2 * AIR, b + SPILL) { c -> row(c, i, s) }
            }
            placeHots()
        }
        override fun placeHots() = hots.forEachIndexed { i, h ->
            val at = if (strip) 1f else 0f
            move(h, AIR, column?.top(i, at) ?: (UP + i * pitch), AIR + if (strip) NARROW_WIDE else wide, column?.top(i + 1, at) ?: (UP + (i + 1) * pitch))
        }

        override fun paint(c: Canvas) = Unit
        private fun row(c: Canvas, i: Int, s: ShowPage.Sub) {
            val h = hots[i].eased; val g = min(h, 1f); val col = colorOf(i); val y = middle(i.toFloat()); val sel = i == chosen
            if (!top && !quiet) Showroom.spot(c, AIR + 4f + size / 2 + 18f, y + size * 0.42f + 13f, size / 2 + 18f, 13f, col, 0.6f)
            if (h > 0f) Showroom.spot(c, AIR + 22f + size / 2, y, size * 0.8f, size * 0.8f, col, 0.35f * g)
            c.save(); val big = 1 + 0.15f * h; c.scale(big, big, AIR + 22f, y)
            icon(s.icon, col, size).draw(c, AIR + 22f, y - size / 2, if (!quiet || sel) 1f else 0.5f + 0.5f * h)
            c.restore()
            val t = names[i]; val more = texts[i]; val block = t.height + (more?.height ?: 0); val at = y - block / 2f + passed * (more?.height ?: 0) / 2f
            c.save(); val grow = 1 + (if (quiet) 0.06f else 0.1f) * h; c.scale(grow, grow, textX, at + t.height / 2f)
            Showroom.halo(c, t, textX, at, col, 0.85f * g)
            c.translate(textX, at); t.paint.color = if (!quiet || sel || h > 0.5f) Showroom.WHITE else 0xFFB4B7BC.toInt(); t.draw(c)
            c.restore()
            val a = 1 - passed * 4
            if (more != null && a > 0f) { small.color = Showroom.alpha(Showroom.SUB, a); c.save(); c.translate(textX, y - block / 2f + t.height); more.draw(c); c.restore() }
            if (sel && quiet && !slide.switching) streak(c, i.toFloat(), col, 1f)
        }

        override fun colorOf(i: Int) = if (top) Showroom.groupColors[i] else color
        override fun streak(c: Canvas, at: Float, col: Int, a: Float) =
            streak(c, AIR + 192f, middle(at) + (if (top) 26f else 41f) * max(1f, f * 0.92f) + 11f, 186f, 134f, col, a)
    }

    /** Innstillingene på siden som åpner valg, med det som er valgt under navnet. Man kan gå rett fra den ene til den andre. */
    private inner class Column(ctx: Context, l: Level) : Line(ctx, l.color) {
        private inner class One(val key: Int, var card: ShowPage.Card, var kind: ShowPage.Choice) {
            val name = Showroom.text(27f * f * small).let { p -> val w = p.measureText(card.title); if (w > 350f) p.textSize *= 350f / w; Showroom.layout(card.title, p, ceil(p.measureText(card.title)) + 1) }
            var value = ""
            /** Finnes ikke, eller gjelder ikke, etter det som nå er valgt. */
            var gone = false
        }
        private val from = l.page.cards.withIndex().filter { (_, c) -> !c.off && (c.kind as? ShowPage.Choice)?.swaps == false }
        private val pitch = min(100f, (LOW - UP) / from.size)
        private val small = min(1f, pitch * 0.96f / ((27f * 1.172f + 22f * 1.2f) * f))
        private val set = from.map { (i, c) -> One(l.page.subs.size + i, c, c.kind as ShowPage.Choice).also { it.value = it.kind.shown ?: "" } }
        private val word = Showroom.text(22f * f * small, 0xFF8F949E.toInt(), Showroom.narrowPlain)
        private val tint = ColorUtils.blendARGB(Showroom.WHITE, color, 0.55f)
        override val wide = NARROW_WIDE

        init {
            atOnce = true; quiet = true
            set.forEachIndexed { i, o -> own(hot(o.card.title, 0f, 0f, 1f, 1f) { go(l.at, o.key, o.card to o.kind) }, 0f, UP + i * pitch - SPILL, wide + 2 * AIR, UP + (i + 1) * pitch + SPILL) { c -> row(c, i, o) } }
            placeHots()
        }
        override fun placeHots() = hots.forEachIndexed { i, h -> move(h, AIR, UP + i * pitch, AIR + wide, UP + (i + 1) * pitch) }
        override fun live(on: Boolean) = hots.forEachIndexed { i, h -> h.visibility = if (on && !set[i].gone) VISIBLE else GONE }
        override fun place(key: Int) = set.indexOfFirst { it.key == key }.coerceAtLeast(0)

        fun update(cards: List<ShowPage.Card>, picked: String?) {
            set.forEach { o ->
                val c = cards.firstOrNull { it.title == o.card.title }; val k = c?.kind as? ShowPage.Choice
                o.gone = o.key != chosen && (k == null || c.off)
                if (k != null) { o.card = c; o.kind = k; o.value = k.shown ?: "" }
                if (picked != null && o.key == chosen) o.value = picked
            }
            live(strip); invalidate()
        }

        override fun paint(c: Canvas) = Unit
        private fun row(c: Canvas, i: Int, o: One) {
            val h = hots[i].eased; val y = UP + (i + 0.5f) * pitch; val sel = o.key == chosen; val x = AIR + 32f
            val t = o.name; val line = word.textSize * 1.2f; val at = y - (t.height + line) / 2
            c.save(); val grow = 1 + 0.06f * h; c.scale(grow, grow, x, at + t.height / 2f)
            Showroom.halo(c, t, x, at, color, 0.85f * min(h, 1f))
            c.translate(x, at); t.paint.color = Showroom.alpha(if (sel || h > 0.5f) Showroom.WHITE else 0xFFB4B7BC.toInt(), if (o.gone) 0.4f else 1f); t.draw(c); c.restore()
            word.color = Showroom.alpha(if (sel) tint else 0xFF8F949E.toInt(), if (o.gone) 0.4f else 1f)
            c.drawText(TextUtils.ellipsize(o.value, word, 350f, TextUtils.TruncateAt.END).toString(), x, at + t.height + line / 2 + word.base(), word)
            if (sel && !slide.switching) streak(c, i.toFloat(), color, 1f)
        }
        override fun streak(c: Canvas, at: Float, col: Int, a: Float) = streak(c, AIR + 192f, UP + (at + 0.5f) * pitch + 30f * max(1f, f * 0.96f) + 11f, 186f, 134f, col, a)
    }

    // ---------------------------------------------------------------- «‹ Joystick · Pointer»

    private inner class Crumbs(ctx: Context) : HotPane(ctx) {
        private val h1 = Showroom.text(46f * f); private val b = Showroom.text(33f * f); private val em = Showroom.text(33f * f, Showroom.QUIET, Showroom.narrowPlain)
        private val mark = Showroom.text(52f * f); private val small = Showroom.text(21f * f, Showroom.SUB, Showroom.plain)
        /** Toppen av flaten, og midten av stien på den. */
        val from = if (side) 1f else CRUMB_FROM
        private val mid = if (side) 62f - from else 111f - from
        private val area = if (side) RectF(24f, 24f - from, 24f, 100f - from) else RectF(36f, 79f - from, 324f, 149f - from)
        private val back = hot("Back", area.left, area.top, area.right, area.bottom) { this@ShowroomMenu.back() }

        /** Så langt er listen under rullet: stien følger med, og toner ut. */
        var rolled = 0f

        init { atOnce = true }

        fun arrange(y: Float) {
            val n = names(); val by = if (n.isNotEmpty() && follows(slide.goal, n)) y else 0f
            back.visibility = if (n.isNotEmpty() && MenuList.path(by) > 0f) VISIBLE else GONE
            back.translationY = -by * k
            val right = if (n.isEmpty()) area.right else if (side) area.left + widthOf(n) + 30f else 36f + max(288f, widthOf(n) + 24f)
            if (back.box.right != right) move(back, area.left, area.top, right, area.bottom) else shifted()
            invalidate()
        }
        /** Ruller stien med listen? Mot høyre bare når den ellers ville stått oppå listen. */
        private fun follows(i: Int, n: List<String>) = !side || i > 0 && levels.getOrNull(i)?.row == null && 36f + widthOf(n) > AT - 8f
        private fun before(n: List<String>) = n.dropLast(1).joinToString(" · ") + " ·"
        private fun widthOf(n: List<String>) = mark.measureText("‹") + 14f + (if (n.size > 1) em.measureText(before(n)) + 14f else 0f) + b.measureText(n.last())

        override fun paint(c: Canvas) {
            val all = slide.path.mapIndexed { i, key -> nameOf(i, key) }
            for (i in 0..all.size) {
                val now = all.take(i); val by = if (rolled > 0f && follows(i, now)) rolled else 0f
                val a = slide.crumbAlpha(i) * MenuList.path(by); if (a <= 0f) continue
                val step = (i - slide.depth) * 34f; val y = mid + (if (side) 0f else step) - by; val x0 = 36f + if (side) step else 0f
                if (i == 0) {
                    val x = put(c, h1, "Settings", x0, y + 1f, Showroom.WHITE, a) + if (side) 14f else 20f
                    // Telefonen helt til høyre, like langt fra kanten som overskriften er til venstre (eier, 26. desember 2026)
                    val right = Showroom.W - 36f + (x0 - 36f)
                    // Mot høyre står den første kategorien i samme høyde: dit når teksten aldri
                    val t = TextUtils.ellipsize(status, small, right - if (side) max(x, AT0 + NARROW_WIDE + step) else x, TextUtils.TruncateAt.END).toString()
                    put(c, small, t, right - small.measureText(t), y, Showroom.SUB, a)
                    continue
                }
                val color = levels.getOrNull(1)?.color ?: Showroom.WHITE; val gone = leaving
                // Under et bytte: først det gamle navnet ut, så det nye inn. Det som er likt i begge («‹ Joystick ·»), står
                if (gone == null || i != slide.goal) path(c, now, x0, y, color, a, a)
                else if (slide.oldAlpha() > 0f) path(c, leavingNames, x0, y, gone.color, if (same(now)) a else a * slide.oldAlpha(), a * slide.oldAlpha())
                else path(c, now, x0, y, color, if (same(now)) a else a * slide.newAlpha(), a * slide.newAlpha())
            }
        }
        private fun same(n: List<String>) = n.size > 1 && n.size == leavingNames.size && n.dropLast(1) == leavingNames.dropLast(1)

        /** [a] = synligheten til det foran navnet, [last] = til navnet selv. */
        private fun path(c: Canvas, n: List<String>, x0: Float, y: Float, color: Int, a: Float, last: Float) {
            val h = back.eased; val grow = 1 + 0.06f * h; val w = widthOf(n)
            c.save(); c.scale(grow, grow, x0, y)
            Showroom.spot(c, x0 + w / 2, y, w * 0.75f, 40f * f, color, 0.45f * h * a)
            var x = put(c, mark, "‹", x0, y - 4f, color, a) + 14f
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
    private inner class Scroller(ctx: Context, val pane: HotPane) : ScrollView(ctx), Gliding {
        override var off = 0f
        override val glass = Paint()
        init {
            isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER; isVerticalFadingEdgeEnabled = true
            addView(pane, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        override fun onScrollChanged(l: Int, t: Int, ol: Int, ot: Int) { super.onScrollChanged(l, t, ol, ot); (pane as? ShowroomCards)?.scrolled = t / k; pane.shifted(); rolled() }
        val long get() = pane.height > height
        /** Der listen skal stå når den kommer fram; null = så det valgte synes. */
        var begin: Int? = null
        private var begun = false
        /** Kalles når plassene er regnet ut. Gir true når listen ble rullet. */
        fun start(): Boolean {
            if (begun || height == 0) return false
            begun = true
            scrollTo(0, begin ?: (pane as? ShowroomChoice)?.start() ?: return false)
            return scrollY > 0
        }
        /** Mykt når det er mer nedover, og smalere enn øverst. */
        override fun getBottomFadingEdgeStrength() = ((pane.height - height - scrollY) / (EDGE_LOW * k)).coerceIn(0f, 1f) * EDGE_LOW / EDGE
    }
}

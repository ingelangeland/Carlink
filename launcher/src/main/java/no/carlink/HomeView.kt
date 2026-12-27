package no.carlink

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextClock
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import no.carlink.launcher.R
import no.carlink.label as plainLabel
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Hjemmeskjermen. Albumcoveret fyller hele bakgrunnen (ArtBackground) og alt her ligger oppå:
 * toppstripe · venstre: klokkekort + favorittapper · høyre: åpent (coveret synes) · musikklinje.
 * Alle flater fargelegges med coverets farger (Ambient.theme).
 */
@SuppressLint("ViewConstructor")
/** Hvor mye appene og overgangen til coveret er flyttet mot klokka (ca. 1 cm). */
const val SHIFT_DP = 63

class HomeView(ctx: Context, private val actions: Actions) : ScopedFrame(ctx) {

    interface Actions {
        fun openMaps(from: String)
        fun openMusic()
        fun openApps()
        fun openSplit()
        fun openSettings()
        fun openCalendar()
        fun openRecents()
        fun openMessages()
        fun openCalls()
        fun openNotifs()
        fun screenOff()
    }

    /** Utseendet Showroom: de samme delene på de samme plassene, tegnet av ShowroomHome.kt. */
    private val sr = CarLook.showroom(ctx)
    /** Ikonene øverst: de frittstående (HomeIcon) eller de runde knappene. Velges for seg i begge utseendene. */
    /** Classic med den nye menyen: klokka, favorittene og musikknappene vokser under musa, som i Showroom. Ellers er alt som i Classic. */
    private val grows = CarLook.newMenu(ctx)
    private val floating = CarLook.floatingIcons(ctx)
    /** Settes av [sizeIcons]. Må stå før init, ellers nullstilles den etterpå. */
    private var iconSize = IconSize.NORMAL
    /** Hvor store fart, spenning og vær er av det som er valgt ([fitTopStatus]). */
    private var statusFit = 1f
    private fun Context.label(text: CharSequence, sp: Float, color: Int, bold: Boolean = false): TextView =
        if (sr) ShowroomWindow.label(this, text, sp, color, bold) else plainLabel(text, sp, color, bold)

    private val icons = ArrayList<HomeIcon>()
    /** Hvor sterke de mørke feltene er nå: hurtigknappene, skiltet, spenning og vær, og så hver favoritt. */
    private var shades = FloatArray(0)

    /** En flate som skal fargelegges etter coveret. */
    private class Glass(
        val view: View, val alpha: Int, val radiusDp: Int,
        val solid: Boolean = false, val soft: Boolean = false, val featherDp: Int = FEATHER,
        /** En rund knapp øverst: den har flaten sin i begge utseendene. */ val icon: Boolean = false,
    )

    private val glass = mutableListOf<Glass>()
    private val favGlass = mutableListOf<Glass>()

    private val weatherTv = OutlineText(ctx, 0xFFFFFFFF.toInt())
    private val speedTv: TextView = if (sr) OutlineText(ctx, 0xFFFFFFFF.toInt()).apply { textSize = 15f } else ctx.label("", 15f, 0xFFFFFFFF.toInt(), true).shadow()
    private val speedPx = speedTv.textSize
    /** Fartsskiltet (fartsgrense + farten under). Står øverst til høyre eller over favorittene. */
    private val speedSign = SpeedSignView(ctx)
    /** Første hurtigknapp i toppstripen (skiltet «over favorittene» sentreres mellom telefonstatus og denne). */
    private val quickFirst: View by lazy { roundIcon(R.drawable.ic_tune, 44, 0xFFD5DDE9) { actions.openSettings() } }
    private val signPrefs = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, k ->
        if (k?.startsWith("speed") == true) placeSign()
        if (k?.startsWith("phoneUi") == true || k == "notifShow") placePhoneButtons()
        if (k == "topStatusSize") { sizeTopStatus(); post { arrangeSign() } }
        if (k == IconSize.key(floating)) { sizeIcons(); placeAppsButton() }
        if (k == "topStatusStyle") protectTopRight(Ambient.theme.value, Ambient.topRightNeed.value)
        if ((sr || floating) && (k == CarLook.ICON_COLOURS || k == CarLook.ICON_BACKGROUND || k == CarLook.COVER_DIM)) {
            icons.forEach { it.restyle() }; favPills.forEach { it.invalidate() }; updateShades()
        }
    }
    private val voltTv = OutlineText(ctx, 0xFFFFFFFF.toInt()).apply {
        setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_battery, 0, 0, 0)
        compoundDrawablePadding = 5.dp
        gravity = Gravity.CENTER_VERTICAL
        visibility = GONE
    }
    private val topBar = LinearLayout(ctx)
    /** Snarveiene midt oppe. Ligger oppå toppstripen, så skillestreken alltid kan stå midt på skjermen. */
    private val shortcuts = LinearLayout(ctx)
    private val iconField = if (floating) HomeField(ctx, shortcuts) else null
    private val phoneBtn: View by lazy { roundIcon(R.drawable.ic_phone, 44, 0xFF5FE07A) { actions.openCalls() } }
    private val smsBadge = ctx.label("", 11f, 0xFFFFFFFF.toInt(), true).apply { gravity = Gravity.CENTER; background = rounded(0xFFE53935.toInt(), 10); visibility = GONE }
    private val smsBtn: View by lazy {
        if (floating) roundIcon(R.drawable.ic_sms, 44, 0xFF4AA8FF) { actions.openMessages() } else FrameLayout(context).apply {
            clipChildren = false
            addView(roundIcon(R.drawable.ic_sms, 44, 0) { actions.openMessages() }, FrameLayout.LayoutParams(44.dp, 44.dp))
            addView(smsBadge, FrameLayout.LayoutParams(20.dp, 20.dp, Gravity.TOP or Gravity.END))
        }
    }

    private val notifBadge = ctx.label("", 11f, 0xFFFFFFFF.toInt(), true).apply { gravity = Gravity.CENTER; background = rounded(0xFFE53935.toInt(), 10); visibility = GONE }
    /** Notifikasjoner fra telefonen (eier, 13. desember): rett til høyre for meldinger. */
    private val notifBtn: View by lazy {
        if (floating) roundIcon(R.drawable.ic_bell, 44, 0xFF2FD6C4) { actions.openNotifs() } else FrameLayout(context).apply {
            clipChildren = false
            addView(roundIcon(R.drawable.ic_bell, 44, 0) { actions.openNotifs() }, FrameLayout.LayoutParams(44.dp, 44.dp))
            addView(notifBadge, FrameLayout.LayoutParams(20.dp, 20.dp, Gravity.TOP or Gravity.END))
        }
    }

    /** Knappene for telefon og meldinger vises bare når de er slått på (Settings → Phone). */
    private fun placePhoneButtons() {
        phoneBtn.visibility = if (CarPhone.phoneOn(context)) VISIBLE else GONE
        smsBtn.visibility = if (CarPhone.smsOn(context)) VISIBLE else GONE
        notifBtn.visibility = if (CarNotifs.on(context)) VISIBLE else GONE
    }
    private val appsBtn: View by lazy { roundIcon(R.drawable.ic_grid, 52, 0xFFE4EAF4) { actions.openApps() } }
    private val statusDot = View(ctx)
    private val statusTv = ctx.label("", 13f, 0xE6FFFFFF.toInt(), true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }.shadow()

    /** Bildene av det som vokser ([FaceLayer]): øverst og i musikklinjen. Hver rad med favoritter har sitt eget ([layoutFavGrid]). */
    private val topFaces by lazy { FaceLayer(context) }
    private val barFaces by lazy { FaceLayer(context) }

    /** Showroom: innholdet på klokkekortet, som vokser samlet inni kortet. */
    private val clockIn: LinearLayout? = if (sr) LinearLayout(ctx) else null
    private val clockCard: LinearLayout = if (sr) StillRow(ctx) { card, hot -> clockIn?.let { it.pivotX = 0f; it.pivotY = card.height / 2f; it.scaleX = 1 + 0.05f * hot; it.scaleY = it.scaleX } } else if (grows) StillRow(ctx, ::growClock) else LinearLayout(ctx)
    private val timeTv = TextClock(ctx)
    private val dateTv = TextClock(ctx)
    /** Alt på kortet samlet, fra venstre kant. Det mørke feltet bak står. */
    private fun growClock(card: StillRow, hot: Float) {
        val s = 1 + 0.05f * hot
        for (i in 0 until card.childCount) card.getChildAt(i).let { it.pivotX = -it.left.toFloat(); it.pivotY = card.height / 2f - it.top; it.scaleX = s; it.scaleY = s }
    }
    private var favPills: List<View> = emptyList()
    private val accentLine = View(ctx)
    private val sourceTv = ctx.label("", 11f, C.ACCENT, true).apply { letterSpacing = 0.08f }

    /** Neste sving under navigasjon (innholdet lages først når det navigeres). */
    private val navBox = NavBoxView(ctx)

    private val favGrid = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    private val leftCol = LinearLayout(ctx)
    private fun over(v: android.view.ViewGroup, faces: FaceLayer) = FrameLayout(context).apply { ShowroomWindow.open(this); addView(v, FrameLayout.LayoutParams(MATCH, MATCH)); addView(faces, FrameLayout.LayoutParams(MATCH, MATCH)) }
    private val rightCol = FrameLayout(ctx)
    private var ultraWide = false

    private val cover = ImageView(ctx)
    /** Bare i Showroom: kula, det lille coveret og logoen på gulvet. */
    private val ball = if (sr) HomeBall(ctx) else null
    private val art = if (sr) HomeCover(ctx) else null
    private val logo = if (sr) HomeLogo(ctx) else null
    private var barGlass: Glass? = null
    private val title = ctx.label("", 18f, 0xFFFFFFFF.toInt(), true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }.shadow()
    private val artist = ctx.label("", 14f, 0xC0FFFFFF.toInt()).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
    private val progress = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 1000
        progressTintList = ColorStateList.valueOf(C.ACCENT)
        progressBackgroundTintList = ColorStateList.valueOf(0x33FFFFFF)
    }
    private val playBtn = ImageView(ctx)
    private val viz = VisualizerView(ctx)
    private var media: Hub.Media? = null

    init {
        // Ingen tastaturmarkering på hjemskjermen: bilens Tab/Enter-knapper ga ellers en firkant
        // rundt knappene (f.eks. appskuffen) til skjermen ble trykket på. Musa og trykk virker som før.
        isFocusable = false
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(28.dp, 16.dp, 28.dp, 18.dp) }

        // ---------- toppstripe
        val top = topBar.apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        // Venstre: alle apper + telefonstatus
        top.addView(appsBtn)
        top.addView(statusDot, lp(10.dp, 10.dp).apply { leftMargin = 18.dp; rightMargin = 8.dp })
        statusDot.background = rounded(C.WARN, 5)
        top.addView(statusTv, lp(WRAP, WRAP))
        // Skiltet «over favorittene» følger midten mellom telefonstatus og hurtigknappene
        statusTv.addOnLayoutChangeListener { _, l, _, r, _, ol, _, or, _ -> if (r - l != or - ol) post { arrangeSign() } }
        speedSign.addOnLayoutChangeListener { _, l, _, r, _, ol, _, or, _ -> if (r - l != or - ol || l != ol) post { arrangeSign() } }
        for (tv in listOf(voltTv, weatherTv)) tv.addOnLayoutChangeListener { _, l, _, r, _, ol, _, or, _ -> if (r - l != or - ol) post { arrangeSign() } }
        quickFirst.addOnLayoutChangeListener { _, l, _, _, _, ol, _, _, _ -> if (l != ol) post { arrangeSign() } }
        // Midten: snarveier
        val mids = shortcuts.apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        mids.addView(quickFirst)
        mids.addView(roundIcon(if (floating) R.drawable.ic_map else R.drawable.ic_nav, 44, 0xFFFFB02E) { actions.openMaps("arrow icon") }, lp(44.dp, 44.dp).apply { leftMargin = 14.dp })
        // Meldinger før telefon (eier, 20. desember 2026: lettere å treffe med joystickens hakk sidelengs).
        // Ingen skillestrek mellom dem (eier, 13. desember); raden står midt på skjermen som helhet
        mids.addView(smsBtn, lp(44.dp, 44.dp).apply { leftMargin = 14.dp })
        mids.addView(phoneBtn, lp(44.dp, 44.dp).apply { leftMargin = 14.dp })
        mids.addView(notifBtn, lp(44.dp, 44.dp).apply { leftMargin = 14.dp })
        placePhoneButtons()
        // Mellomrommet hører til Split selv, så det er der også når knappene foran er skjult
        mids.addView(roundIcon(R.drawable.ic_split, 44, 0xFFA98BFF) { actions.openSplit() }, lp(44.dp, 44.dp).apply { leftMargin = 14.dp })
        mids.addView(roundIcon(R.drawable.ic_recent, 44, 0xFFFF6FAE) { actions.openRecents() }, lp(44.dp, 44.dp).apply { leftMargin = 14.dp })
        mids.addView(roundIcon(R.drawable.ic_power, 44, 0xFFFF7A62) { actions.screenOff() }, lp(44.dp, 44.dp).apply { leftMargin = 14.dp })
        sizeIcons()
        top.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        // Høyre: fart + vær
        top.addView(speedTv)
        top.addView(voltTv, lp(WRAP, WRAP).apply { leftMargin = 8.dp })
        top.addView(weatherTv, lp(WRAP, WRAP))
        sizeTopStatus()
        val topFrame = FrameLayout(ctx).apply { clipChildren = false }
        iconField?.let { topFrame.addView(it, FrameLayout.LayoutParams(MATCH, MATCH)); ShowroomWindow.open(shortcuts, top, col) }
        topFrame.addView(top, FrameLayout.LayoutParams(MATCH, MATCH))
        topFrame.addView(mids, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.START or Gravity.CENTER_VERTICAL))
        if (floating) topFrame.addView(topFaces, FrameLayout.LayoutParams(MATCH, MATCH))
        val align = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> alignTop() }
        top.addOnLayoutChangeListener(align); mids.addOnLayoutChangeListener(align)
        col.addView(topFrame, lp(MATCH, TOP_DP.dp))

        // ---------- midten
        val mid = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 10.dp, 0, 14.dp) }

        val left = leftCol.apply { orientation = LinearLayout.VERTICAL }
        clockIn?.let { ShowroomWindow.open(it); clockCard.orientation = LinearLayout.VERTICAL; clockCard.addView(it, lp(MATCH, WRAP)); clockCard.setOnClickListener { actions.openCalendar() } }
        (clockIn ?: clockCard).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((26 + FEATHER).dp, (14 + FEATHER).dp, (26 + FEATHER).dp, (18 + FEATHER).dp)
            addView(timeTv.apply {
                format24Hour = "HH:mm"; format12Hour = "HH:mm"
                setTextColor(0xFFFFFFFF.toInt()); textSize = 64f
                typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
                includeFontPadding = false
                letterSpacing = -0.02f
                shadow()
            })
            addView(accentLine, LinearLayout.LayoutParams(44.dp, 3.dp).apply { topMargin = 8.dp; bottomMargin = 10.dp })
            addView(dateTv.apply {
                format24Hour = "EEEE, d MMMM"; format12Hour = "EEEE, d MMMM"
                setTextColor(0xE6FFFFFF.toInt()); textSize = 16f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                letterSpacing = 0.03f
                shadow()
            })
            if (sr) {
                timeTv.typeface = Typeface.create("sans-serif-condensed-light", Typeface.NORMAL); timeTv.letterSpacing = 0f
                dateTv.typeface = Showroom.narrowPlain; dateTv.letterSpacing = 0.01f
            }
            if (!sr) setOnClickListener { actions.openCalendar() }
        }
        glass += Glass(clockCard, 0xB3, 34, soft = true)
        left.addView(clockCard, lp(MATCH, WRAP).apply { setMargins(-FEATHER.dp, -FEATHER.dp, -FEATHER.dp, -FEATHER.dp) })
        left.clipChildren = false; left.clipToPadding = false
        mid.clipChildren = false; mid.clipToPadding = false
        col.clipChildren = false
        left.addView(favGrid, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { topMargin = 12.dp })
        favGrid.addOnLayoutChangeListener { _, _, t, _, b, _, ot, _, ob -> if (b - t != ob - ot) post { layoutFavGrid() } else if (sr) post { updateShades() } }
        mid.addView(left, LinearLayout.LayoutParams(0, MATCH, 0.44f))

        // Høyre side står åpen så coveret synes. Under navigasjon vises neste sving her.
        val right = rightCol
        logo?.let { right.addView(it, FrameLayout.LayoutParams(MATCH, MATCH)) }
        navBox.apply {
            visibility = GONE
            setOnClickListener { actions.openMaps("navigation box") }
        }
        glass += Glass(navBox, 0xD9, 28)
        right.addView(navBox, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.START))
        // Trykk på det åpne coveret = musikkvisning
        right.setOnClickListener { actions.openMusic() }
        mid.addView(right, LinearLayout.LayoutParams(0, MATCH, 0.56f).apply { leftMargin = 28.dp })
        col.addView(mid, LinearLayout.LayoutParams(MATCH, 0, 1f))

        // ---------- musikklinje
        val bar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((14 + BAR_FEATHER).dp, (10 + BAR_FEATHER).dp, (22 + BAR_FEATHER).dp, (10 + BAR_FEATHER).dp)
        }
        glass += Glass(bar, 0xBF, 40, soft = true, featherDp = BAR_FEATHER).also { if (sr) barGlass = it }
        if (sr) ShowroomWindow.open(this, col, bar, top, right, favGrid)          // [this]: skiltet kan ligge rett i hjemmeskjermen
        bar.addView(ctrl(R.drawable.ic_prev, 46) { Hub.mediaCommand("prev") })
        playBtn.apply {
            setImageResource(R.drawable.ic_play)
            setPadding(16.dp, 16.dp, 16.dp, 16.dp)
            if (!grows) setOnClickListener { Hub.mediaCommand("toggle") }
        }
        glass += Glass(playBtn, 0xFF, 30, solid = true)
        ball?.layer = barFaces; art?.layer = barFaces
        ball?.setOnClickListener { Hub.mediaCommand("toggle") }
        if (grows) {
            // Knappen er større enn plassen sin når den vokser. Feltet rundt har plass til det, og er det eneste som tegnes på nytt
            val press = StillTap(ctx) { hot -> playBtn.scaleX = 1 + 0.1f * hot; playBtn.scaleY = playBtn.scaleX }
            press.setOnClickListener { Hub.mediaCommand("toggle") }
            bar.addView(FrameLayout(ctx).apply { for (v in listOf(playBtn, press)) addView(v, FrameLayout.LayoutParams(60.dp, 60.dp, Gravity.CENTER)) }, lp(60.dp + 2 * 8.dp, MATCH))
        } else bar.addView(ball ?: playBtn, lp(60.dp, 60.dp).apply { leftMargin = 8.dp; rightMargin = 8.dp })
        bar.addView(ctrl(R.drawable.ic_next, 46) { Hub.mediaCommand("next") })
        cover.apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = rounded(0x33FFFFFF, 12)
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = true
            setOnClickListener { actions.openMusic() }
        }
        art?.setOnClickListener { actions.openMusic() }
        bar.addView(art ?: cover, lp(54.dp, 54.dp).apply { leftMargin = 20.dp })
        if (sr) { artist.typeface = Showroom.narrowPlain; artist.setTextColor(0xFFE3DDE8.toInt()); artist.textSize = 14.6f }
        val txtAir = if (sr) 4.dp else 0
        val txt = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14.dp, txtAir, 18.dp, txtAir)
            if (sr) ShowroomWindow.open(this)
            addView(sourceTv)
            addView(title); addView(artist)
            // Linjen tegner så vidt utenfor sine 3 dp: litt luft over og under, så rammen ikke tar av den
            if (sr) { val air = 2.dp; progress.setPadding(air, air, air, air)
                addView(framed(progress, FrameLayout.LayoutParams(MATCH, 3.dp + 2 * air).apply { setMargins(-air, 7.dp - air, -air, -air) }), LinearLayout.LayoutParams(MATCH, WRAP)) }
            else addView(progress, LinearLayout.LayoutParams(MATCH, 3.dp).apply { topMargin = 7.dp })
            if (!sr) setOnClickListener { actions.openMusic() }
        }
        if (sr) bar.addView(StillText(ctx, txt, txtAir).apply { tap.setOnClickListener { actions.openMusic() } }, LinearLayout.LayoutParams(0, MATCH, 0.42f))
        else bar.addView(txt, LinearLayout.LayoutParams(0, WRAP, 0.42f))
        bar.addView(if (sr) framed(viz, FrameLayout.LayoutParams(MATCH, MATCH)) else viz, LinearLayout.LayoutParams(0, 46.dp, 0.58f))
        if (DebugFlags.noVisualizer) viz.visibility = View.INVISIBLE
        // Sanglinja viser selv hvor langt sangen er kommet: da trengs ikke linja under sang og artist (eier, 22. desember 2026)
        viz.onStyle = { progress.visibility = if (it == VisualizerView.Style.HILLS) View.GONE else View.VISIBLE }
        // Linjen er større enn plassen sin med fadingen, så selve flaten står der den sto
        col.addView(if (sr) over(bar, barFaces) else bar, lp(MATCH, (88 + 2 * BAR_FEATHER).dp).apply {
            setMargins(-BAR_FEATHER.dp, -BAR_FEATHER.dp, -BAR_FEATHER.dp, -BAR_FEATHER.dp)
        })

        addView(col, LayoutParams(MATCH, MATCH))
        if (CornerDrawable.on(ctx)) foreground = CornerDrawable()
        applyTheme(Ambient.theme.value)
    }

    // ------------------------------------------------------------------ farger fra coveret

    private fun glassBg(t: Ambient.Theme, g: Glass): android.graphics.drawable.Drawable? = when {
        g.icon -> rounded(Ambient.alpha(t.dark, g.alpha), g.radiusDp, Ambient.alpha(t.accent, 0x38))
        // Showroom: ingen flater bak knappene. Musikklinja har feltet sitt når den ligger på et cover, ikke på gulvet
        sr && g.view === navBox -> navBox.background as? HomeCard ?: HomeCard(26.dp.toFloat())
        sr && g !== barGlass -> null
        sr -> SoftPanelDrawable(Ambient.alpha(t.dark, (g.alpha * (1 - Ambient.floor.value)).toInt()), g.radiusDp.dp.toFloat(), g.featherDp.dp.toFloat())
        g.solid -> rounded(t.accent, g.radiusDp)
        // Myk flate uten kant: fader ut mot sidene i stedet for å slutte brått
        g.soft -> SoftPanelDrawable(Ambient.alpha(t.dark, g.alpha), g.radiusDp.dp.toFloat(), g.featherDp.dp.toFloat())
        else -> rounded(Ambient.alpha(t.dark, g.alpha), g.radiusDp, Ambient.alpha(t.accent, 0x38))
    }

    private fun applyTheme(t: Ambient.Theme) {
        (glass + favGlass).forEach { it.view.background = glassBg(t, it) }
        accentLine.background = if (sr) HomeStripe(t.accent) else rounded(t.accent, 2)
        iconField?.shade = shadeColor(t)
        if (sr) {
            ball?.accent = t.accent; navBox.arrowColor(t.accent)
            val d = shadeColor(t); speedSign.shade = d
            favPills.forEach { (it as? HomeFavourite)?.shade = d }
            shadeStatus()
        }
        progress.progressTintList = ColorStateList.valueOf(t.accent)
        sourceTv.setTextColor(t.accent)
        // Farten i samme hvite farge som batteriet og været (ikke coverets aksentfarge)
        speedTv.setTextColor(0xFFFFFFFF.toInt())
        viz.accent = t.accent; viz.second = t.second; viz.third = t.third
        // Spill-knappen er fylt med aksentfargen -> mørkt ikon hvis fargen er lys
        playBtn.setColorFilter(if (androidx.core.graphics.ColorUtils.calculateLuminance(t.accent) > 0.5) t.dark else 0xFFFFFFFF.toInt())
    }

    /**
     * Diskret lesbarhet for fart og vær: ingen flate, bare en myk skygge tett rundt bokstavene
     * i coverets mørke farge. Nesten usynlig på rolig, mørk bakgrunn – sterkere bare når
     * bakgrunnen bak teksten er lys eller urolig.
     */
    private fun protectTopRight(t: Ambient.Theme, need: Float) {
        if (sr) { styleStatus(); updateShades(); return }
        val radius = (3f + 9f * need) * resources.displayMetrics.density
        val alpha = (0x38 + (0xD0 - 0x38) * need).toInt()
        val shadow = Ambient.alpha(Ambient.deep(t.dark), alpha)
        // Batteri og vær: en myk, mørk flate bak, så de synes også på lyse cover
        // – eller bare en tynn mørk kant rundt tegnene (Settings → Screen → Display)
        val outline = statusStyle(context) == 1
        for (tv in arrayOf(voltTv, weatherTv)) tv.outline = outline
        for (tv in arrayOf(voltTv, weatherTv)) tv.background = if (outline) null else
            SoftPanelDrawable(Ambient.alpha(Ambient.deep(t.dark), 0x58 + (0x38 * need).toInt()), 14f * resources.displayMetrics.density, 7f * resources.displayMetrics.density)
        speedTv.setShadowLayer(radius, 0f, 0f, shadow)
        for (tv in arrayOf(voltTv, weatherTv)) if (outline) tv.setShadowLayer(0f, 0f, 0f, 0) else tv.setShadowLayer(radius, 0f, 0f, shadow)
    }

    // ------------------------------------------------------------------ Showroom: mørke felt der coveret er lyst

    /** «Battery, weather and sign background»: mørkt felt, eller tynn kant uten felt. Gjelder spenning, vær, skiltet og farten. */
    private fun styleStatus() {
        val outline = statusStyle(context) == 1; val u = resources.displayMetrics.density
        for (tv in arrayOf(speedTv, voltTv, weatherTv)) {
            (tv as? OutlineText)?.outline = outline
            if (outline) tv.setShadowLayer(0f, 0f, 0f, 0) else tv.setShadowLayer(3.5f * u, 0f, u, 0xA6000000.toInt())
        }
        speedSign.outline = outline
    }

    private var shadeGoal = FloatArray(0)
    private var shadeAnim: android.animation.ValueAnimator? = null

    /** Regn ut på nytt (nytt cover, ny demping, noe har flyttet seg). Er det som før, skjer ingenting; ellers tones feltene over. */
    private fun updateShades() {
        if (!sr && !floating || width == 0 || height == 0) return
        val light = Ambient.coverLight.value; val dim = if (sr) CarLook.coverDim(context) else 0
        fun need(l: Int, t: Int, r: Int, b: Int) = if (light == null) 0f else
            (CoverRules.field(light.brightest(l / width.toFloat(), t / height.toFloat(), r / width.toFloat(), b / height.toFloat(), dim)) * 50).roundToInt() / 50f
        fun need(v: View) = xIn(v).let { x -> yIn(v).let { y -> need(x, y, x + v.width, y + v.height) } }
        // I Classic har bare de frittstående ikonene et felt; teksten og favorittene har sitt eget fra før
        val soft = sr && statusStyle(context) != 1
        val goal = FloatArray(3 + favPills.size)
        goal[0] = if (!floating || CarLook.outlineIcons(context)) 0f else need(shortcuts)
        goal[1] = if (soft && speedSign.isShown) xIn(speedSign).let { x -> yIn(speedSign).let { y -> need(x, y + speedSign.height * 6 / 10, x + speedSign.width, y + speedSign.height) } } else 0f
        goal[2] = if (soft) need(weatherTv) else 0f
        if (sr) favPills.forEachIndexed { i, v -> if (v.width > 0) xIn(v).let { x -> yIn(v).let { y -> goal[3 + i] = need(x + 12.dp, y, x + minOf(v.width, 205.dp), y + v.height) } } }
        if (goal.contentEquals(shadeGoal)) return
        val from = if (shades.size == goal.size) shades.copyOf() else FloatArray(goal.size) { shades.getOrElse(it) { 0f } }
        shadeGoal = goal
        shadeAnim?.cancel()
        shadeAnim = android.animation.ValueAnimator.ofFloat(0f, 1f).setDuration(600).apply {
            addUpdateListener { a -> val p = a.animatedValue as Float; if (goal === shadeGoal) { shades = FloatArray(goal.size) { from[it] + (goal[it] - from[it]) * p }; putShades() } }
            start()
        }
    }

    private fun putShades() {
        iconField?.field = shades.getOrElse(0) { 0f }
        if (!sr) return
        speedSign.field = shades.getOrElse(1) { 0f }
        favPills.forEachIndexed { i, v -> (v as? HomeFavourite)?.field = shades.getOrElse(3 + i) { 0f } }
        shadeStatus()
    }

    private fun shadeColor(t: Ambient.Theme) = androidx.core.graphics.ColorUtils.blendARGB(Ambient.deep(t.dark), 0xFF000000.toInt(), 0.5f)

    private fun shadeStatus() {
        val a = shades.getOrElse(2) { 0f }; val u = resources.displayMetrics.density
        for (tv in arrayOf(speedTv, voltTv, weatherTv)) tv.background = if (a <= 0f) null else
            SoftPanelDrawable(Ambient.alpha(shadeColor(Ambient.theme.value), (0xB8 * a).toInt()), 14f * u, 7f * u)
    }

    // ------------------------------------------------------------------ data

    override fun onStart(scope: CoroutineScope) {
        scope.launch { Ambient.theme.collect { applyTheme(it) } }
        scope.launch {
            combine(Ambient.theme, Ambient.topRightNeed) { t, need -> t to need }.collect { (t, need) -> protectTopRight(t, need) }
        }
        scope.launch { Ambient.media.collect { (m, src) -> render(m, src) } }
        scope.launch {
            while (isActive) {
                val m = media
                progress.progress = if (m != null && m.durationMs > 0) (m.currentPosition() * 1000 / m.durationMs).toInt() else 0
                delay(500)
            }
        }
        scope.launch {
            Hub.loc.collect { l -> speedTv.text = if (l == null) "" else "${(l.speed * 3.6f).roundToInt()} km/h"; updateSign() }
        }
        scope.launch { RoadWatch.speed.collect { updateSign() } }
        if (floating) {
            scope.launch { CarPhone.unread.collect { n -> (smsBtn as HomeIcon).badge = n } }
            scope.launch { CarNotifs.unread.collect { n -> (notifBtn as HomeIcon).badge = n } }
        }
        if (sr || floating) { scope.launch { Ambient.coverLight.collect { updateShades() } }; icons.forEach { it.restyle() } }
        if (sr) {
            scope.launch { Ambient.floor.collect { barGlass?.let { g -> g.view.background = glassBg(Ambient.theme.value, g) } } }
            // Logoen viker for neste sving
            scope.launch { combine(Ambient.floor, Ambient.nav) { f, n -> if (n == null) f else 0f }.collect { logo?.show(it) } }
            scope.launch { CarViews.changed.collect { logo?.load() } }
        }
        scope.launch { CarPhone.unread.collect { n -> smsBadge.text = if (n > 9) "9+" else "$n"; smsBadge.visibility = if (n > 0) VISIBLE else GONE } }
        scope.launch { CarNotifs.unread.collect { n -> notifBadge.text = if (n > 9) "9+" else "$n"; notifBadge.visibility = if (n > 0) VISIBLE else GONE } }
        scope.launch { Hub.connected.collect { updateSign() } }
        context.prefs().registerOnSharedPreferenceChangeListener(signPrefs)
        scope.launch { try { kotlinx.coroutines.awaitCancellation() } finally { context.prefs().unregisterOnSharedPreferenceChangeListener(signPrefs) } }
        placeSign()
        scope.launch {
            combine(Hub.connected, Hub.peerName, Hub.audioStreaming) { c, p, a -> Triple(c, p, a) }.collect { (c, p, a) ->
                statusDot.background = rounded(if (c) C.OK else C.WARN, 5)
                statusTv.text = when {
                    c && a -> "${p.ifBlank { "Phone" }} · audio"
                    c -> p.ifBlank { "Phone connected" }
                    else -> "Waiting for phone"
                }
            }
        }
        scope.launch { Ambient.nav.collect { navBox.show(it) } }
        scope.launch {
            Hub.voltage.collect { v ->
                if (v == null) { voltTv.visibility = GONE; return@collect }
                voltTv.visibility = VISIBLE
                voltTv.text = String.format(java.util.Locale("nb", "NO"), "%.1f V", v / 10f)
                // Hvit: normal · gul: lav · rød: for lav eller for høy
                val c = when {
                    v < 118 || v > 150 -> 0xFFFF5A52.toInt()
                    v < 122 -> 0xFFFFC83D.toInt()
                    else -> 0xFFFFFFFF.toInt()
                }
                voltTv.setTextColor(c)
                voltTv.compoundDrawableTintList = ColorStateList.valueOf(c)
            }
        }
        scope.launch { Weather.now.collect { w -> weatherTv.text = w?.let { "${Weather.icon(it.symbol)}  ${it.tempC}°" } ?: "" } }
        Weather.loadLast(context)
        // Nettet er ofte ikke oppe når bilen starter: prøv ofte de første to minuttene, så hvert minutt
        scope.launch { var tries = 0; while (isActive) { Weather.refresh(context); delay(if (!Weather.fresh() && tries++ < 30) 4_000 else 60_000) } }
        scope.launch { Favorites.changed.collect { loadFavorites() } }
    }

    private fun render(m: Hub.Media?, src: String) {
        media = m
        viz.playing = m?.playing == true
        viz.media = m
        playBtn.setImageResource(if (m?.playing == true) R.drawable.ic_pause else R.drawable.ic_play)
        ball?.playing = m?.playing == true
        art?.show(m?.art)
        if (m == null) {
            sourceTv.text = ""
            title.text = "No music"
            artist.text = if (Hub.connected.value) "Start music on the phone" else "Waiting for the phone …"
            cover.setImageResource(R.drawable.ic_music); cover.scaleType = ImageView.ScaleType.CENTER_INSIDE
            return
        }
        sourceTv.text = m.app.uppercase()
        title.text = m.title.ifBlank { "Unknown title" }
        artist.text = listOf(m.artist, m.album).filter { it.isNotBlank() }.joinToString(" · ")
        if (m.art != null) { cover.scaleType = ImageView.ScaleType.CENTER_CROP; cover.setImageBitmap(m.art) }
        else { cover.scaleType = ImageView.ScaleType.CENTER_INSIDE; cover.setImageResource(R.drawable.ic_music) }
    }

    private data class Fav(val cn: ComponentName, val label: String, val icon: Drawable)

    private suspend fun loadFavorites() {
        val pm = context.packageManager
        val favs = withContext(Dispatchers.IO) {
            Favorites.list(context).mapNotNull { cn ->
                runCatching { pm.getActivityInfo(cn, 0) }.getOrNull()?.let { Fav(cn, it.loadLabel(pm).toString(), it.loadIcon(pm)) }
            }
        }
        favGlass.clear()
        val pills = favs.map { f -> favPill(f.icon, f.label, false, { Launch.app(context, f.cn, Launch.defaultMode(context)) }) { _ -> HomeEditor.appOptions(context, f.cn, f.label) } }.toMutableList()
        if (favs.size < HomeEditor.MAX) pills += favPill(context.getDrawable(R.drawable.ic_add), "Add", true, { HomeEditor.show(context) }) { _ -> HomeEditor.show(context) }
        favPills = pills
        layoutFavGrid()
        post { arrangeSign() }
        applyTheme(Ambient.theme.value)
    }

    // ------------------------------------------------------------------ fartsskilt


    /**
     * Setter skiltet på valgt plass med valgt størrelse (kalles også når innstillingene endres):
     *  0 = øverst til høyre under været · 1 = over favorittene, midt mellom telefonstatus og hurtigknappene ·
     *  2 = der været står (været flyttes ett steg til venstre).
     */
    private fun placeSign() {
        speedSign.scale = SpeedSignView.sizes[SpeedSignView.sizeIndex(context)]
        speedSign.translationX = 0f
        (speedSign.parent as? android.view.ViewGroup)?.removeView(speedSign)
        if (RoadWatch.speedSignOn(context)) when (SpeedSignView.position(context)) {
            0 -> rightCol.addView(speedSign, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END))
            // Helt øverst til høyre på hjemmeskjermen, i høyde med toppstripen
            2 -> addView(speedSign, LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END).apply { topMargin = signTop; rightMargin = signSide })
            // Over favorittene og helt til venstre: samme høyde som i hjørnet til høyre
            1, 3 -> addView(speedSign, LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.START).apply { topMargin = signTop; leftMargin = signSide })
        }
        // Skiltet øverst til høyre: pilboksen holder plassen fri hele tiden, så den ikke flytter seg når skiltet kommer og går
        navBox.keepRight = if (speedSign.parent !== rightCol) 0 else {
            speedSign.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED); speedSign.measuredWidth + 6.dp
        }
        logo?.keepRight = navBox.keepRight
        placeAppsButton()
        post { arrangeSign() }
        updateSign()
    }

    /** Størrelsen på batteri og vær øverst til høyre (Settings → Screen → Display). */
    private fun sizeTopStatus() {
        val f = STATUS_SIZES[statusSize(context)] * statusFit
        speedTv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, speedPx * statusFit)
        voltTv.textSize = 15f * f
        weatherTv.textSize = 20f * f
        for (tv in arrayOf(voltTv, weatherTv)) tv.setPadding(12.dp, 6.dp, 12.dp, 6.dp)
        voltTv.compoundDrawablesRelative[0]?.let { d ->
            d.setBounds(0, 0, (d.intrinsicWidth * f).toInt(), (d.intrinsicHeight * f).toInt())
            voltTv.setCompoundDrawablesRelative(d, null, null, null)
        }
    }

    /** Holder plass til skiltet ([sign] bredt, 0 = det står ikke der), og setter [statusFit]: fart, spenning og vær litt mindre når de ellers går inn i snarveiene (stor tekst, særlig med skiltet der været står). */
    private fun fitTopStatus(sign: Int) {
        val lp = weatherTv.layoutParams as LinearLayout.LayoutParams
        fun keep(px: Int) { if (lp.rightMargin != px) { lp.rightMargin = px; weatherTv.layoutParams = lp } }
        val usual = if (sign > 0) sign + 6.dp else 0
        if (topBar.width == 0 || shortcuts.width == 0) { keep(usual); return }
        val f = STATUS_SIZES[statusSize(context)]; val sp = resources.displayMetrics.scaledDensity
        fun wide(tv: TextView, t: String, px: Float) = android.text.TextPaint(tv.paint).apply { textSize = px }.measureText(t)
        var fixed = 0f; var text = 0f
        if (speedTv.visibility == VISIBLE && speedTv.length() > 0) {
            fixed += speedTv.paddingLeft + speedTv.paddingRight
            text += wide(speedTv, "888 km/h", speedPx)          // alltid tre siffer, så størrelsen ikke følger farten
        }
        if (voltTv.visibility == VISIBLE) {
            fixed += 8.dp + voltTv.paddingLeft + voltTv.paddingRight + voltTv.compoundDrawablePadding
            text += wide(voltTv, voltTv.text.toString(), 15f * f * sp) + (voltTv.compoundDrawablesRelative[0]?.intrinsicWidth ?: 0) * f
        }
        fixed += weatherTv.paddingLeft + weatherTv.paddingRight
        text += wide(weatherTv, weatherTv.text.toString(), 20f * f * sp)
        // Den første teksten begynner 12 dp inn i feltet sitt, og det er luft nok til knappen ved siden av
        val room = topBar.width - (shortcuts.translationX + shortcuts.width) + (if (speedTv.visibility == VISIBLE && speedTv.length() > 0) -4.dp else 6.dp)
        val least = HomeFit.STATUS / f
        // Største skilt og største tekst: også litt av luften mellom været og skiltet
        val margin = if (sign > 0 && fixed + usual + text * least > room) sign - 8.dp else usual
        keep(margin); fixed += margin
        val k = HomeFit.scale(fixed + text, room, least, fixed)
        if (kotlin.math.abs(k - statusFit) > 0.01f || k == 1f && statusFit != 1f) { statusFit = k; sizeTopStatus() }
    }

    /** Valgt størrelse på snarveiene. Mellomrommene minker like mye som knappene vokser, så ikonene står på samme sted. */
    private fun sizeIcons() {
        iconSize = IconSize.read(context.prefs().getInt(IconSize.key(floating), 0)); val s = iconSize.dp(IconSize.SMALL, floating).dp
        for (i in 0 until shortcuts.childCount) shortcuts.getChildAt(i).takeIf { it !== appsBtn }?.let { v ->
            (v as? HomeIcon)?.size = iconSize
            // De med rødt tall: knappen ligger i en ramme, og tallet følger hjørnet
            val round = (v as? FrameLayout)?.getChildAt(0)?.also { it.layoutParams = FrameLayout.LayoutParams(s, s) } ?: v
            if (!floating) pad(round, IconSize.SMALL)
            v.layoutParams = (v.layoutParams as LinearLayout.LayoutParams).apply {
                width = s; height = min(s, TOP_DP.dp)
                if (leftMargin != 0) leftMargin = iconGap(s)
                if (rightMargin != 0) rightMargin = iconGap(s)
            }
        }
        (appsBtn as? HomeIcon)?.size = iconSize
    }
    private fun pad(v: View, base: Int) { val p = (iconSize.dp(base, floating) * 0.26f).toInt().dp; v.setPadding(p, p, p, p) }
    private fun iconGap(button: Int) = IconSize.SMALL.dp + (IconSize.STEP - IconSize.SMALL).dp - button

    /** Snarveiene midt på skjermen, og fart, batteri og vær midt på høyden av snarveiene – uansett valgt størrelse. */
    private fun alignTop() {
        val frame = topBar.parent as? View ?: return
        if (frame.width == 0 || shortcuts.width == 0) return
        val tx = frame.width * 0.5f - shortcuts.width * 0.5f
        if (shortcuts.translationX != tx) { shortcuts.translationX = tx; iconField?.invalidate(); post { arrangeSign() } }
        val iconMid = shortcuts.top + quickFirst.top + quickFirst.height / 2f
        for (tv in arrayOf(speedTv, voltTv, weatherTv)) {
            if (tv.visibility == GONE || tv.length() == 0 || tv.layout == null) continue
            val t = tv.text.toString()
            // Midten av selve tallene, ikke av tekstfeltet. Symbolene (sol, måne) er høyere enn tallene og skal ikke telle med.
            val digits = t.filter { it.isDigit() }.ifEmpty { t }
            tv.paint.getTextBounds(digits, 0, digits.length, textBounds)
            val inkMid = tv.baseline + textBounds.exactCenterY()
            val ty = iconMid - tv.top - inkMid
            if (tv.translationY != ty) tv.translationY = ty
        }
    }
    private val textBounds = android.graphics.Rect()

    /** Skiltet øverst til venstre: appknappen står da til venstre for innstillinger-knappen. Ellers helt til venstre. */
    private fun placeAppsButton() {
        val byShortcuts = RoadWatch.speedSignOn(context) && SpeedSignView.position(context) == 3
        (appsBtn.parent as? android.view.ViewGroup)?.removeView(appsBtn)
        if (byShortcuts) {
            pad(appsBtn, IconSize.SMALL)
            shortcuts.addView(appsBtn, shortcuts.indexOfChild(quickFirst), appsLp(IconSize.SMALL).apply { rightMargin = iconGap(width) })
        } else {
            pad(appsBtn, IconSize.APPS)
            topBar.addView(appsBtn, 0, appsLp(IconSize.APPS))
        }
        // Telefonstatusen blir stående når All apps er større
        val dot = statusDot.layoutParams as LinearLayout.LayoutParams; val left = 18.dp + if (byShortcuts) 0 else IconSize.APPS.dp - appsBtn.layoutParams.width
        if (dot.leftMargin != left) { dot.leftMargin = left; statusDot.layoutParams = dot }
    }

    private fun appsLp(base: Int): LinearLayout.LayoutParams {
        // Den runde er alltid rund, også der den er så stor som toppstripen
        val s = iconSize.dp(base, floating).dp.let { if (floating) it else min(it, TOP_DP.dp) }
        return LinearLayout.LayoutParams(s, min(s, TOP_DP.dp))
    }

    /** Mål fra kanten av hjemmeskjermen til skiltet når det står helt oppe. */
    private val signTop get() = 8.dp
    private val signSide get() = 22.dp

    /** Lag plass til skiltet der det står helt oppe, så det ikke dekker klokka, favorittene eller toppstripen. */
    private fun arrangeSign() {
        val taken = speedSign.parent === this && speedSign.visibility != GONE
        speedSign.scale = signScale()
        val pos = if (taken) SpeedSignView.position(context) else -1
        if (taken) speedSign.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
        val w = speedSign.measuredWidth
        val bottom = signTop + speedSign.measuredHeight

        // Der været står: været ett steg til venstre. Helt oppe til venstre: telefonstatusen til høyre.
        fitTopStatus(if (pos == 2) w else 0)
        // Skiltet der været står, kan gå ned i pilboksen
        val corner = RoadWatch.speedSignOn(context) && SpeedSignView.position(context) == 2 && speedSign.parent === this
        if (corner) speedSign.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
        navBox.corner(if (corner) speedSign.measuredWidth else 0, if (corner) signTop + speedSign.measuredHeight - yIn(rightCol) else 0)
        fitStatus(when {
            shortcuts.width == 0 -> Int.MAX_VALUE
            pos == 3 -> xIn(shortcuts) - signSide - w - 52.dp
            // Skiltet mellom statusen og knappene, med litt luft på hver side (det er 6 dp luft i selve skiltet)
            pos == 1 -> xIn(shortcuts) - xIn(statusTv) - w + 4.dp
            else -> xIn(shortcuts) - xIn(statusTv) - 6.dp
        }, if (pos == 3) 8.dp else 0)
        // Showroom: telefonstatusen får en tredel av plassen mellom skiltet og knappene til venstre for seg (fra skiltet til prikken er det 24 dp i Classic)
        val apart = if (sr && pos == 3 && shortcuts.width > 0)
            CoverRules.statusGap(xIn(shortcuts) - signSide - w - 18.dp - statusTv.width, 24.dp, 28.dp) - 24.dp else 0
        val topPad = if (pos == 3) (signSide + w + 6.dp - 28.dp).coerceAtLeast(0) + apart else 0
        if (topBar.paddingLeft != topPad) topBar.setPadding(topPad, 0, 0, 0)

        // Over favorittene: midt mellom telefonstatusen og første hurtigknapp
        speedSign.translationX = if (pos == 1 && quickFirst.width > 0)
            ((xIn(statusTv) + statusTv.width + xIn(quickFirst)) / 2f - w / 2f - signSide) else 0f

        // Er skiltet høyere enn toppstripen: flytt det som står under, akkurat så mye som trengs
        val left = pos == 1 || pos == 3
        val colPad = if (left && !ultraWide) (bottom - yIn(leftCol)).coerceAtLeast(0) else 0
        if (leftCol.paddingTop != colPad) leftCol.setPadding(0, colPad, 0, 0)
        val favPad = if (pos == 1 && ultraWide) (bottom - yIn(leftCol)).coerceAtLeast(0) else 0
        if (favGrid.paddingTop != favPad) { favGrid.setPadding(0, favPad, 0, 0); post { layoutFavGrid() } }
        fitClock(if (pos == 3 && ultraWide) yIn(leftCol) + leftCol.height - bottom + 10.dp else Int.MAX_VALUE)
        val clockTop = yIn(leftCol) + clockCard.top + FEATHER.dp
        val room = (leftCol.height - clockCard.bottom + FEATHER.dp).coerceAtLeast(0)
        clockCard.translationY = if (pos == 3 && ultraWide) (bottom - clockTop).coerceIn(0, room).toFloat() else 0f
        if (sr) post { updateShades() }
    }

    /** Som valgt, men litt mindre over favorittene når det er akkurat det som skal til for at alle seks synes (største skilt og største tekst). */
    private fun signScale(): Float {
        val chosen = SpeedSignView.sizes[SpeedSignView.sizeIndex(context)]
        if (speedSign.parent !== this || SpeedSignView.position(context) != 1 || !ultraWide || leftCol.height == 0) return chosen
        val per = SpeedSignView.PER_SIZE * resources.displayMetrics.density
        val rows = (favPills.size + 2) / 3
        val room = yIn(leftCol) + leftCol.height - signTop - SpeedSignView.AIR * resources.displayMetrics.density - chosen * per - 2
        return HomeFit.sign(chosen, rows * ROW_LEAST.dp - room, per)
    }

    private val statusPx = statusTv.textSize
    /** Stor tekst: telefonstatusen blir litt mindre i stedet for å gå inn i skiltet eller knappene. Er det ikke nok, brukes luften ([air]) foran knappen, og så slutter navnet med «…». */
    private fun fitStatus(room: Int, air: Int) {
        val need = android.text.TextPaint(statusTv.paint).apply { textSize = statusPx }.measureText(statusTv.text.toString())
        val px = statusPx * HomeFit.scale(need, room.toFloat(), HomeFit.TEXT)
        if (kotlin.math.abs(statusTv.textSize - px) > 0.5f) statusTv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px)
        val most = if (need * HomeFit.TEXT > room.toFloat() + air) (room + air).coerceAtLeast(0) else Int.MAX_VALUE
        if (statusTv.maxWidth != most) statusTv.maxWidth = most
    }

    /** Skiltet øverst til venstre: klokka flyttes ned under det, og blir litt mindre når det ikke er høyde nok. */
    private var clockFit = 1f
    private var clockRoom = Int.MAX_VALUE
    private var clockDate = ""
    private fun fitClock(room: Int) {
        if (clockCard.width == 0) return
        // En lengre dato kan trenge en linje til
        val date = if (room == Int.MAX_VALUE) "" else dateTv.text.toString()
        if (room == clockRoom && date == clockDate) return
        clockRoom = room; clockDate = date
        var k = 1f
        fun tall(): Int { sizeClock(k); clockCard.measure(MeasureSpec.makeMeasureSpec(clockCard.width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)); return clockCard.measuredHeight - 2 * FEATHER.dp }
        if (room == Int.MAX_VALUE) { if (clockFit != 1f) sizeClock(1f) } else {
            val was = clockFit; val full = tall()
            k = HomeFit.scale(full.toFloat(), room.toFloat(), HomeFit.CLOCK)
            while (k < 1f && k > HomeFit.CLOCK && tall() > room) k -= 0.02f
            sizeClock(k)
            if (k != was) post { arrangeSign() }
        }
        clockFit = k
    }

    private fun xIn(v: View): Int { val a = IntArray(2); val b = IntArray(2); v.getLocationInWindow(a); getLocationInWindow(b); return a[0] - b[0] }
    private fun yIn(v: View): Int { val a = IntArray(2); val b = IntArray(2); v.getLocationInWindow(a); getLocationInWindow(b); return a[1] - b[1] }

    private fun updateSign() {
        val on = RoadWatch.speedSignOn(context)
        val s = RoadWatch.speed.value
        val kmh = Hub.loc.value?.let { (it.speed * 3.6f).roundToInt() }
        speedSign.limit = s.limit
        speedSign.sure = s.sure
        speedSign.speedKmh = kmh
        speedSign.over = SpeedSignView.warnOn(context) && s.limit != null && kmh != null && kmh > s.limit + SpeedSignView.margin(context)
        val show = on && s.limit != null
        // Over favorittene og der været står holdes plassen mens telefonen er tilkoblet, så ingenting hopper
        speedSign.visibility = when { show -> VISIBLE; SpeedSignView.position(context) != 0 && on && Hub.connected.value -> INVISIBLE; else -> GONE }
        speedTv.visibility = if (show) GONE else VISIBLE   // farten står under skiltet når det vises
        arrangeSign()
    }

    /** 2 eller 3 kolonner etter hvor mye høyde det er (f.eks. 1280×720 vs 1920×1080). */
    private fun layoutFavGrid() {
        val n = favPills.size
        favGrid.removeAllViews()
        if (n == 0) return
        val fit = HomeFit.rows(n, 3, favGrid.height - favGrid.paddingTop, 66.dp, ROW_LEAST.dp)
        val rows = fit.rows
        val tall = (54 + PILL_FEATHER).dp - (66.dp - fit.pitch)
        val cols = if (favGrid.height == 0) 2 else ((n + rows - 1) / rows).coerceIn(2, 3)
        favPills.forEach { (it.parent as? android.view.ViewGroup)?.removeView(it) }
        val shown = if (favGrid.height == 0) favPills else favPills.take(rows * cols)
        shown.chunked(cols).forEach { chunk ->
            val row = (if (sr) HomeFavourites(context) else LinearLayout(context)).apply { orientation = LinearLayout.HORIZONTAL }
            // Et lag for hver rad: feltet bak favorittene i neste rad ligger da over speilingen av denne
            val faces = if (sr) FaceLayer(context) else null
            for (i in 0 until cols) {
                val v = chunk.getOrNull(i) ?: View(context)
                (v as? HomePiece)?.layer = faces
                // Knappene overlapper litt, så fadingen ikke lager store hull mellom dem
                row.addView(v, LinearLayout.LayoutParams(0, tall, 1f).apply {
                    if (i > 0) leftMargin = (6 - PILL_FEATHER).dp
                    if (i < cols - 1) rightMargin = (6 - PILL_FEATHER).dp
                })
            }
            favGrid.addView(if (faces != null) over(row, faces) else row, LinearLayout.LayoutParams(MATCH, if (faces != null) tall else WRAP).apply { bottomMargin = (12 - PILL_FEATHER).dp })
        }
    }

    /**
     * Tilpasser seg skjermformatet:
     *  - Høyre side er nøyaktig så bred som det skarpe coveret i bakgrunnen (kvadrat i full høyde):
     *    56 % på 16:9, 43 % på 21:9.
     *  - 16:9: klokke over apper. 21:9 og bredere: klokke og apper i hver sin kolonne.
     *  - Mindre klokke på lave skjermer (f.eks. 1280×720 eller 1024×600).
     */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) post { adaptToAspect(w, h) }
        clockRoom = Int.MAX_VALUE; clockFit = 1f
        sizeClock(1f)
    }

    /** [k] = 1 som vanlig, mindre når skiltet tar av høyden ([fitClock]). */
    private fun sizeClock(k: Float) {
        val compact = height < 560.dp
        timeTv.textSize = (if (compact) 46f else 64f) * k
        dateTv.textSize = (if (compact) 14f else 16f) * k
        if (sr) { timeTv.textSize = (if (compact) 47f else 65f) * k; dateTv.textSize = (if (compact) 16f else 18f) * k }
        (clockIn ?: clockCard).setPadding((22 + FEATHER).dp, ((if (compact) 8 else 12).dp * k).toInt() + FEATHER.dp, (22 + FEATHER).dp, ((if (compact) 10 else 16).dp * k).toInt() + FEATHER.dp)
    }

    private fun adaptToAspect(w: Int, h: Int) {
        val coverFrac = minOf(h.toFloat(), w * 0.62f) / w
        (leftCol.layoutParams as LinearLayout.LayoutParams).weight = 1f - coverFrac
        (rightCol.layoutParams as LinearLayout.LayoutParams).weight = coverFrac

        val ultra = w.toFloat() / h >= 2.0f
        if (ultra || ultra != ultraWide || leftCol.childCount > 0 && (favGrid.layoutParams as LinearLayout.LayoutParams).weight == 0f) {
            ultraWide = ultra
            val cardLp = clockCard.layoutParams as LinearLayout.LayoutParams
            val gridLp = favGrid.layoutParams as LinearLayout.LayoutParams
            if (ultra) {
                leftCol.orientation = LinearLayout.HORIZONTAL
                leftCol.gravity = Gravity.CENTER_VERTICAL
                // Appene står ca. 1 cm (63 dp) nærmere klokka enn en jevn deling ville gitt
                val leftW = (w * (1f - coverFrac)).coerceAtLeast(1f)
                val cardW = (0.46f - SHIFT_DP.dp / leftW).coerceIn(0.3f, 0.46f)
                cardLp.width = 0; cardLp.height = WRAP; cardLp.weight = cardW
                gridLp.width = 0; gridLp.height = MATCH; gridLp.weight = 1f - cardW
                gridLp.topMargin = 0; gridLp.leftMargin = 24.dp
                favGrid.gravity = Gravity.CENTER_VERTICAL
            } else {
                leftCol.orientation = LinearLayout.VERTICAL
                leftCol.gravity = Gravity.NO_GRAVITY
                cardLp.width = MATCH; cardLp.height = WRAP; cardLp.weight = 0f
                gridLp.width = MATCH; gridLp.height = 0; gridLp.weight = 1f
                gridLp.topMargin = 12.dp; gridLp.leftMargin = 0
                favGrid.gravity = Gravity.TOP
            }
            clockCard.layoutParams = cardLp
            favGrid.layoutParams = gridLp
        }
        leftCol.requestLayout()
        (leftCol.parent as? View)?.requestLayout()
        post { arrangeSign() }
    }


    // ------------------------------------------------------------------ byggeklosser

    private fun favPill(icon: Drawable?, text: String, tintIcon: Boolean, click: () -> Unit, longClick: ((View) -> Unit)?): View =
        if (sr) HomeFavourite(context, icon, text, tintIcon).apply {
            setOnClickListener { click() }
            if (longClick != null) setOnLongClickListener { longClick(it); true }
        } else (if (grows) StillRow(context, ::growPill) else LinearLayout(context)).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((4 + PILL_FEATHER).dp, 0, (10 + PILL_FEATHER).dp, 0)
            val iconWrap = FrameLayout(context).apply { background = rounded(0xF2FFFFFF.toInt(), 21) }
            iconWrap.addView(ImageView(context).apply {
                setImageDrawable(icon)
                if (tintIcon) setColorFilter(0xFF202124.toInt())
            }, FrameLayout.LayoutParams(28.dp, 28.dp, Gravity.CENTER))
            addView(iconWrap, LinearLayout.LayoutParams(42.dp, 42.dp))
            addView(context.label(text, 15f, 0xFFFFFFFF.toInt(), true).apply {
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            }.shadow(), LinearLayout.LayoutParams(0, WRAP, 1f).apply { leftMargin = 12.dp })
            isClickable = true
            setOnClickListener { click() }
            if (longClick != null) setOnLongClickListener { longClick(it); true }
            favGlass += Glass(this, 0xA6, 24, soft = true, featherDp = PILL_FEATHER)
        }

    /** Merket rundt midten, og navnet fra venstre. Det mørke feltet bak står. */
    private fun growPill(pill: StillRow, hot: Float) {
        pill.getChildAt(0)?.apply { scaleX = 1 + 0.17f * hot; scaleY = scaleX }
        pill.getChildAt(1)?.apply { pivotX = 0f; pivotY = height / 2f; scaleX = 1 + 0.1f * hot; scaleY = scaleX }
    }

    /** [color] gjelder de frittstående. */
    private fun roundIcon(res: Int, sizeDp: Int, color: Long, click: () -> Unit): View = if (floating) HomeIcon(context, res, 0.51f, color.toInt()).apply {
        layer = topFaces
        setOnClickListener { click() }
        layoutParams = lp(sizeDp.dp, sizeDp.dp)
        icons += this
    } else ImageView(context).apply {
        setImageResource(res)
        val p = (sizeDp * 0.26f).toInt().dp
        setPadding(p, p, p, p)
        setOnClickListener { click() }
        layoutParams = lp(sizeDp.dp, sizeDp.dp)
        glass += Glass(this, 0x8C, sizeDp, icon = true)        // rundere enn halve knappen: rund i alle størrelser
    }

    private fun ctrl(res: Int, sizeDp: Int, click: () -> Unit): View = if (sr) HomeIcon(context, res, 0.565f, 0xFFE4EAF4.toInt(), music = true).apply {
        layer = barFaces
        setOnClickListener { click() }
        layoutParams = lp(sizeDp.dp, sizeDp.dp)
        icons += this
    } else (if (grows) StillIcon(context) else ImageView(context)).apply {
        setImageResource(res)
        setPadding(10.dp, 10.dp, 10.dp, 10.dp)
        setOnClickListener { click() }
        layoutParams = lp(sizeDp.dp, sizeDp.dp)
    }

    /**
     * En ramme som klipper. I Showroom klipper ikke linjen rundt, så ikonene kan vokse, og da tegner Android hele skjermen på nytt når noe i den
     * endres. Det som endres mens musikken spiller, ligger derfor i hver sin ramme: da tegnes bare den.
     */
    private fun framed(v: View, at: FrameLayout.LayoutParams) = FrameLayout(context).apply { addView(v, at) }

    private fun lp(w: Int, h: Int) = LinearLayout.LayoutParams(w, h)

    private fun TextView.shadow() = apply { setShadowLayer(10f, 0f, 2f, 0x99000000.toInt()) }

    companion object {
        /** Høyden på toppstripen. */
        private const val TOP_DP = 56
        /** Så tett kan to rader favoritter stå. Merket er 42. */
        private const val ROW_LEAST = 46
        val STATUS_SIZES = floatArrayOf(1f, 1.2f, 1.4f)
        /** 0 = myk mørk flate bak, 1 = tynn mørk kant rundt tegnene. */
        fun statusStyle(ctx: Context) = ctx.prefs().getInt("topStatusStyle", 0).coerceIn(0, 1)
        fun statusSize(ctx: Context) = ctx.prefs().getInt("topStatusSize", 1).coerceIn(0, STATUS_SIZES.size - 1)
        const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
        /** Hvor bred den myke fadingen rundt klokkekortet er (dp). */
        const val FEATHER = 20
        const val BAR_FEATHER = 16
        const val PILL_FEATHER = 8
    }
}

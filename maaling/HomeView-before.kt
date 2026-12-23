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
        fun openMap()
        fun openMusic()
        fun openApps()
        fun openSplit()
        fun openSettings()
        fun openRecents()
        fun openMessages()
        fun openCalls()
        fun openNotifs()
        fun screenOff()
    }

    /** En flate som skal fargelegges etter coveret. */
    private class Glass(
        val view: View, val alpha: Int, val radiusDp: Int,
        val solid: Boolean = false, val soft: Boolean = false, val featherDp: Int = FEATHER,
    )

    private val glass = mutableListOf<Glass>()
    private val favGlass = mutableListOf<Glass>()

    private val weatherTv = OutlineText(ctx, 0xFFFFFFFF.toInt())
    private val speedTv = ctx.label("", 15f, 0xFFFFFFFF.toInt(), true).shadow()
    /** Fartsskiltet (fartsgrense + farten under). Står øverst til høyre eller over favorittene. */
    private val speedSign = SpeedSignView(ctx)
    /** Første hurtigknapp i toppstripen (skiltet «over favorittene» sentreres mellom telefonstatus og denne). */
    private val quickFirst: View by lazy { roundIcon(R.drawable.ic_tune, 44) { actions.openSettings() } }
    private val signPrefs = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, k ->
        if (k?.startsWith("speed") == true) placeSign()
        if (k?.startsWith("phoneUi") == true || k == "notifShow") placePhoneButtons()
        if (k == "topStatusSize") sizeTopStatus()
        if (k == "topStatusStyle") protectTopRight(Ambient.theme.value, Ambient.topRightNeed.value)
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
    private val phoneBtn: View by lazy { roundIcon(R.drawable.ic_phone, 44) { actions.openCalls() } }
    private val smsBadge = ctx.label("", 11f, 0xFFFFFFFF.toInt(), true).apply { gravity = Gravity.CENTER; background = rounded(0xFFE53935.toInt(), 10); visibility = GONE }
    private val smsBtn: View by lazy {
        FrameLayout(context).apply {
            clipChildren = false
            addView(roundIcon(R.drawable.ic_sms, 44) { actions.openMessages() }, FrameLayout.LayoutParams(44.dp, 44.dp))
            addView(smsBadge, FrameLayout.LayoutParams(20.dp, 20.dp, Gravity.TOP or Gravity.END))
        }
    }

    private val notifBadge = ctx.label("", 11f, 0xFFFFFFFF.toInt(), true).apply { gravity = Gravity.CENTER; background = rounded(0xFFE53935.toInt(), 10); visibility = GONE }
    /** Notifikasjoner fra telefonen (eier, 13. desember): rett til høyre for meldinger. */
    private val notifBtn: View by lazy {
        FrameLayout(context).apply {
            clipChildren = false
            addView(roundIcon(R.drawable.ic_bell, 44) { actions.openNotifs() }, FrameLayout.LayoutParams(44.dp, 44.dp))
            addView(notifBadge, FrameLayout.LayoutParams(20.dp, 20.dp, Gravity.TOP or Gravity.END))
        }
    }

    /** Knappene for telefon og meldinger vises bare når de er slått på (Settings → Phone). */
    private fun placePhoneButtons() {
        phoneBtn.visibility = if (CarPhone.phoneOn(context)) VISIBLE else GONE
        smsBtn.visibility = if (CarPhone.smsOn(context)) VISIBLE else GONE
        notifBtn.visibility = if (CarNotifs.on(context)) VISIBLE else GONE
    }
    private val appsBtn: View by lazy { roundIcon(R.drawable.ic_grid, 52) { actions.openApps() } }
    private val statusDot = View(ctx)
    private val statusTv = ctx.label("", 13f, 0xE6FFFFFF.toInt(), true).shadow()

    private val clockCard = LinearLayout(ctx)
    private val timeTv = TextClock(ctx)
    private val dateTv = TextClock(ctx)
    private var favPills: List<View> = emptyList()
    private val accentLine = View(ctx)
    private val sourceTv = ctx.label("", 11f, C.ACCENT, true).apply { letterSpacing = 0.08f }

    private val navBox = LinearLayout(ctx)
    private val navIcon = ImageView(ctx)
    private val navTitle = ctx.label("", 30f, 0xFFFFFFFF.toInt(), true).shadow()
    private val navText = ctx.label("", 17f, 0xE6FFFFFF.toInt()).apply { maxLines = 3; gravity = Gravity.CENTER; maxWidth = 380.dp }
    private val navSub = ctx.label("", 14f, C.OK, true)

    private val favGrid = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    private val leftCol = LinearLayout(ctx)
    private val rightCol = FrameLayout(ctx)
    private var ultraWide = false

    private val cover = ImageView(ctx)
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
        quickFirst.addOnLayoutChangeListener { _, l, _, _, _, ol, _, _, _ -> if (l != ol) post { arrangeSign() } }
        // Midten: snarveier
        val mids = shortcuts.apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        mids.addView(quickFirst)
        mids.addView(roundIcon(R.drawable.ic_nav, 44) { actions.openMap() }, lp(44.dp, 44.dp).apply { leftMargin = 14.dp })
        // Meldinger før telefon (eier, 20. desember 2026: lettere å treffe med joystickens hakk sidelengs).
        // Ingen skillestrek mellom dem (eier, 13. desember); raden står midt på skjermen som helhet
        mids.addView(smsBtn, lp(44.dp, 44.dp).apply { leftMargin = 14.dp })
        mids.addView(phoneBtn, lp(44.dp, 44.dp).apply { leftMargin = 14.dp })
        mids.addView(notifBtn, lp(44.dp, 44.dp).apply { leftMargin = 14.dp; rightMargin = 14.dp })
        placePhoneButtons()
        mids.addView(roundIcon(R.drawable.ic_split, 44) { actions.openSplit() })
        mids.addView(roundIcon(R.drawable.ic_recent, 44) { actions.openRecents() }, lp(44.dp, 44.dp).apply { leftMargin = 14.dp })
        mids.addView(roundIcon(R.drawable.ic_power, 44) { actions.screenOff() }, lp(44.dp, 44.dp).apply { leftMargin = 14.dp })
        top.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        // Høyre: fart + vær
        top.addView(speedTv)
        top.addView(voltTv, lp(WRAP, WRAP).apply { leftMargin = 8.dp })
        top.addView(weatherTv, lp(WRAP, WRAP))
        sizeTopStatus()
        val topFrame = FrameLayout(ctx).apply { clipChildren = false }
        topFrame.addView(top, FrameLayout.LayoutParams(MATCH, MATCH))
        topFrame.addView(mids, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.START or Gravity.CENTER_VERTICAL))
        val align = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> alignTop() }
        top.addOnLayoutChangeListener(align); mids.addOnLayoutChangeListener(align)
        col.addView(topFrame, lp(MATCH, 56.dp))

        // ---------- midten
        val mid = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 10.dp, 0, 14.dp) }

        val left = leftCol.apply { orientation = LinearLayout.VERTICAL }
        clockCard.apply {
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
            setOnClickListener { actions.openSettings() }
        }
        glass += Glass(clockCard, 0xB3, 34, soft = true)
        left.addView(clockCard, lp(MATCH, WRAP).apply { setMargins(-FEATHER.dp, -FEATHER.dp, -FEATHER.dp, -FEATHER.dp) })
        left.clipChildren = false; left.clipToPadding = false
        mid.clipChildren = false; mid.clipToPadding = false
        col.clipChildren = false
        left.addView(favGrid, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { topMargin = 12.dp })
        favGrid.addOnLayoutChangeListener { _, _, t, _, b, _, ot, _, ob -> if (b - t != ob - ot) post { layoutFavGrid() } }
        mid.addView(left, LinearLayout.LayoutParams(0, MATCH, 0.44f))

        // Høyre side står åpen så coveret synes. Under navigasjon vises neste sving her.
        val right = rightCol
        navBox.apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28.dp, 22.dp, 28.dp, 22.dp)
            visibility = GONE
            addView(navIcon, LinearLayout.LayoutParams(84.dp, 84.dp))
            addView(navTitle, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = 6.dp })
            addView(navText, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = 4.dp })
            addView(navSub, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = 6.dp })
            setOnClickListener { actions.openMap() }
        }
        glass += Glass(navBox, 0xD9, 28)
        right.addView(navBox, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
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
        glass += Glass(bar, 0xBF, 40, soft = true, featherDp = BAR_FEATHER)
        bar.addView(ctrl(R.drawable.ic_prev, 46) { Hub.mediaCommand("prev") })
        playBtn.apply {
            setImageResource(R.drawable.ic_play)
            setPadding(16.dp, 16.dp, 16.dp, 16.dp)
            setOnClickListener { Hub.mediaCommand("toggle") }
        }
        glass += Glass(playBtn, 0xFF, 30, solid = true)
        bar.addView(playBtn, lp(60.dp, 60.dp).apply { leftMargin = 8.dp; rightMargin = 8.dp })
        bar.addView(ctrl(R.drawable.ic_next, 46) { Hub.mediaCommand("next") })
        cover.apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = rounded(0x33FFFFFF, 12)
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = true
            setOnClickListener { actions.openMusic() }
        }
        bar.addView(cover, lp(54.dp, 54.dp).apply { leftMargin = 20.dp })
        val txt = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14.dp, 0, 18.dp, 0)
            addView(sourceTv)
            addView(title); addView(artist)
            addView(progress, LinearLayout.LayoutParams(MATCH, 3.dp).apply { topMargin = 7.dp })
            setOnClickListener { actions.openMusic() }
        }
        bar.addView(txt, LinearLayout.LayoutParams(0, WRAP, 0.42f))
        bar.addView(viz, LinearLayout.LayoutParams(0, 46.dp, 0.58f))
        if (DebugFlags.noVisualizer) viz.visibility = View.INVISIBLE
        // Sanglinja viser selv hvor langt sangen er kommet: da trengs ikke linja under sang og artist (eier, 22. desember 2026)
        viz.onStyle = { progress.visibility = if (it == VisualizerView.Style.HILLS) View.GONE else View.VISIBLE }
        // Linjen er større enn plassen sin med fadingen, så selve flaten står der den sto
        col.addView(bar, lp(MATCH, (88 + 2 * BAR_FEATHER).dp).apply {
            setMargins(-BAR_FEATHER.dp, -BAR_FEATHER.dp, -BAR_FEATHER.dp, -BAR_FEATHER.dp)
        })

        addView(col, LayoutParams(MATCH, MATCH))
        applyTheme(Ambient.theme.value)
    }

    // ------------------------------------------------------------------ farger fra coveret

    private fun glassBg(t: Ambient.Theme, g: Glass): android.graphics.drawable.Drawable = when {
        g.solid -> rounded(t.accent, g.radiusDp)
        // Myk flate uten kant: fader ut mot sidene i stedet for å slutte brått
        g.soft -> SoftPanelDrawable(Ambient.alpha(t.dark, g.alpha), g.radiusDp.dp.toFloat(), g.featherDp.dp.toFloat())
        else -> rounded(Ambient.alpha(t.dark, g.alpha), g.radiusDp, Ambient.alpha(t.accent, 0x38))
    }

    private fun applyTheme(t: Ambient.Theme) {
        (glass + favGlass).forEach { it.view.background = glassBg(t, it) }
        accentLine.background = rounded(t.accent, 2)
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
        scope.launch {
            Ambient.nav.collect { n ->
                navBox.visibility = if (n == null) GONE else VISIBLE
                if (n != null) {
                    navIcon.setImageBitmap(n.icon); navIcon.setColorFilter(0xFFFFFFFF.toInt())
                    navIcon.visibility = if (n.icon == null) GONE else VISIBLE
                    navTitle.text = n.title
                    navText.text = n.text; navText.visibility = if (n.text.isBlank()) GONE else VISIBLE
                    navSub.text = n.sub; navSub.visibility = if (n.sub.isBlank()) GONE else VISIBLE
                }
            }
        }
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
        placeAppsButton()
        post { arrangeSign() }
        updateSign()
    }

    /** Størrelsen på batteri og vær øverst til høyre (Settings → Screen → Display). */
    private fun sizeTopStatus() {
        val f = STATUS_SIZES[statusSize(context)]
        voltTv.textSize = 15f * f
        weatherTv.textSize = 20f * f
        for (tv in arrayOf(voltTv, weatherTv)) tv.setPadding(12.dp, 6.dp, 12.dp, 6.dp)
        voltTv.compoundDrawablesRelative[0]?.let { d ->
            d.setBounds(0, 0, (d.intrinsicWidth * f).toInt(), (d.intrinsicHeight * f).toInt())
            voltTv.setCompoundDrawablesRelative(d, null, null, null)
        }
    }

    /** Snarveiene midt på skjermen, og fart, batteri og vær midt på høyden av snarveiene – uansett valgt størrelse. */
    private fun alignTop() {
        val frame = topBar.parent as? View ?: return
        if (frame.width == 0 || shortcuts.width == 0) return
        val tx = frame.width * 0.5f - shortcuts.width * 0.5f
        if (shortcuts.translationX != tx) { shortcuts.translationX = tx; post { arrangeSign() } }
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
            val p = (44 * 0.26f).toInt().dp; appsBtn.setPadding(p, p, p, p)
            shortcuts.addView(appsBtn, shortcuts.indexOfChild(quickFirst), lp(44.dp, 44.dp).apply { rightMargin = 14.dp })
        } else {
            val p = (52 * 0.26f).toInt().dp; appsBtn.setPadding(p, p, p, p)
            topBar.addView(appsBtn, 0, lp(52.dp, 52.dp))
        }
    }

    /** Mål fra kanten av hjemmeskjermen til skiltet når det står helt oppe. */
    private val signTop get() = 8.dp
    private val signSide get() = 22.dp

    /** Lag plass til skiltet der det står helt oppe, så det ikke dekker klokka, favorittene eller toppstripen. */
    private fun arrangeSign() {
        val taken = speedSign.parent === this && speedSign.visibility != GONE
        val pos = if (taken) SpeedSignView.position(context) else -1
        if (taken) speedSign.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
        val w = speedSign.measuredWidth
        val bottom = signTop + speedSign.measuredHeight

        // Der været står: været ett steg til venstre. Helt oppe til venstre: telefonstatusen til høyre.
        (weatherTv.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
            val want = if (pos == 2) w + 6.dp else 0
            if (lp.rightMargin != want) { lp.rightMargin = want; weatherTv.layoutParams = lp }
        }
        val topPad = if (pos == 3) (signSide + w + 6.dp - 28.dp).coerceAtLeast(0) else 0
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
        val clockTop = yIn(leftCol) + clockCard.top + FEATHER.dp
        val room = (leftCol.height - clockCard.bottom + FEATHER.dp).coerceAtLeast(0)
        clockCard.translationY = if (pos == 3 && ultraWide) (bottom - clockTop).coerceIn(0, room).toFloat() else 0f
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
        val rowH = 66.dp
        val rows = ((favGrid.height - favGrid.paddingTop) / rowH).coerceAtLeast(1)
        val cols = if (favGrid.height == 0) 2 else ((n + rows - 1) / rows).coerceIn(2, 3)
        favPills.forEach { (it.parent as? android.view.ViewGroup)?.removeView(it) }
        val shown = if (favGrid.height == 0) favPills else favPills.take(rows * cols)
        shown.chunked(cols).forEach { chunk ->
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            for (i in 0 until cols) {
                val v = chunk.getOrNull(i) ?: View(context)
                // Knappene overlapper litt, så fadingen ikke lager store hull mellom dem
                row.addView(v, LinearLayout.LayoutParams(0, (54 + PILL_FEATHER).dp, 1f).apply {
                    if (i > 0) leftMargin = (6 - PILL_FEATHER).dp
                    if (i < cols - 1) rightMargin = (6 - PILL_FEATHER).dp
                })
            }
            favGrid.addView(row, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = (12 - PILL_FEATHER).dp })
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
        val compact = h < 560.dp
        timeTv.textSize = if (compact) 46f else 64f
        dateTv.textSize = if (compact) 14f else 16f
        clockCard.setPadding((22 + FEATHER).dp, (if (compact) 8 else 12).dp + FEATHER.dp, (22 + FEATHER).dp, (if (compact) 10 else 16).dp + FEATHER.dp)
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
        LinearLayout(context).apply {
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

    private fun roundIcon(res: Int, sizeDp: Int, click: () -> Unit) = ImageView(context).apply {
        setImageResource(res)
        val p = (sizeDp * 0.26f).toInt().dp
        setPadding(p, p, p, p)
        setOnClickListener { click() }
        layoutParams = lp(sizeDp.dp, sizeDp.dp)
        glass += Glass(this, 0x8C, sizeDp / 2)
    }

    private fun ctrl(res: Int, sizeDp: Int, click: () -> Unit) = ImageView(context).apply {
        setImageResource(res)
        setPadding(10.dp, 10.dp, 10.dp, 10.dp)
        setOnClickListener { click() }
        layoutParams = lp(sizeDp.dp, sizeDp.dp)
    }

    private fun lp(w: Int, h: Int) = LinearLayout.LayoutParams(w, h)

    private fun TextView.shadow() = apply { setShadowLayer(10f, 0f, 2f, 0x99000000.toInt()) }

    companion object {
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

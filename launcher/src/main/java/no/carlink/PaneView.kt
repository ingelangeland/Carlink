package no.carlink

import android.content.Context
import android.view.Gravity
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

enum class PaneType(val label: String) { MAP("Map"), MUSIC("Music"), APPS("Apps") }

/** Ett panel i delt skjerm: liten velger øverst + innhold. */
class PaneView(
    ctx: Context,
    initial: PaneType,
    private val onPick: (PaneView, PaneType) -> Unit,
) : LinearLayout(ctx) {

    var type: PaneType = initial
        private set
    /** Fargen på valgt fane (fra coveret). */
    var accent: Int = C.ACCENT
        set(v) { field = v; styleChips() }
    private val content = FrameLayout(ctx)
    private val chips = mutableMapOf<PaneType, TextView>()
    /** Øverst til høyre i musikkvinduet: åpner og lukker oversikten over favorittene. Stor, så den er lett å treffe under kjøring. */
    private val favorites = big("Favorites") { it.toggleLists() }
    /** Sangene i lista som spilles. */
    private val songs = big("Songs") { it.toggleSongs() }

    private fun big(text: String, run: (NowPlayingPanel) -> Unit) = context.label(text, 18f, C.TEXT, true).apply {
        gravity = Gravity.CENTER
        setPadding(26.dp, 0, 26.dp, 0)
        setOnClickListener { (content.getChildAt(0) as? NowPlayingPanel)?.let(run) }
    }

    fun back(): Boolean = (content.getChildAt(0) as? NowPlayingPanel)?.back() == true

    /** Smal rute i delt visning: mindre knapper, så begge får plass ved siden av fanene. */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val small = w < 460.dp
        post { for (b in listOf(songs, favorites)) { b.textSize = if (small) 13f else 18f; val p = if (small) 10.dp else 26.dp; b.setPadding(p, 0, p, 0) } }
    }

    init {
        orientation = VERTICAL
        background = rounded(0xB3141821.toInt(), 22, 0x1AFFFFFF)
        outlineProvider = ViewOutlineProvider.BACKGROUND
        clipToOutline = true

        val header = LinearLayout(ctx).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(10.dp, 8.dp, 10.dp, 4.dp)
        }
        PaneType.entries.forEach { t ->
            val chip = ctx.label(t.label, 12f, C.SUB, true).apply {
                setPadding(12.dp, 5.dp, 12.dp, 5.dp)
                setOnClickListener { if (t != type) onPick(this@PaneView, t) }
            }
            chips[t] = chip
            header.addView(chip, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { rightMargin = 4.dp })
        }
        header.addView(android.view.View(ctx), LayoutParams(0, 1, 1f))
        header.addView(songs, LayoutParams(LayoutParams.WRAP_CONTENT, 54.dp).apply { rightMargin = 14.dp })
        header.addView(favorites, LayoutParams(LayoutParams.WRAP_CONTENT, 54.dp))
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        show(initial)
    }

    /** Hele hjørnet rundt knappen virker som knappen. */
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        val f = favorites
        touchDelegate = if (f.visibility != VISIBLE || f.width == 0) null else {
            val head = f.parent as android.view.View
            head.touchDelegate = android.view.TouchDelegate(android.graphics.Rect(songs.left - 20.dp, 0, songs.right + 7.dp, head.height), songs)
            android.view.TouchDelegate(android.graphics.Rect(head.left + f.left - 7.dp, 0, width, head.bottom), f)
        }
    }

    fun show(t: PaneType) {
        type = t
        content.removeAllViews()
        val v = when (t) {
            PaneType.MAP -> MapPanel(context)
            PaneType.MUSIC -> NowPlayingPanel(context).apply { onLists = { styleChips() } }
            PaneType.APPS -> AppsPanel(context)
        }
        content.addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        styleChips()
    }

    private fun styleChips() {
        val dark = androidx.core.graphics.ColorUtils.calculateLuminance(accent) > 0.5
        chips.forEach { (k, chip) ->
            chip.background = if (k == type) rounded(accent, 14) else null
            chip.setTextColor(if (k == type) (if (dark) 0xFF101418.toInt() else 0xFFFFFFFF.toInt()) else C.SUB)
        }
        val panel = content.getChildAt(0) as? NowPlayingPanel
        for ((b, open) in listOf(favorites to (panel?.listsOpen == true), songs to (panel?.songsOpen == true))) {
            b.visibility = if (type == PaneType.MUSIC) VISIBLE else GONE
            b.background = rounded(if (open) accent else C.PANEL2, 27)
            b.setTextColor(if (open && dark) 0xFF101418.toInt() else C.TEXT)
        }
    }
}

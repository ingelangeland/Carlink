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
    /** Øverst til høyre i musikkvinduet: åpner og lukker oversikten over favorittene. */
    private val favorites = ctx.label("Favorites", 12f, C.TEXT, true).apply {
        setPadding(14.dp, 5.dp, 14.dp, 5.dp)
        setOnClickListener { (content.getChildAt(0) as? NowPlayingPanel)?.toggleLists() }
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
        header.addView(favorites, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        show(initial)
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
        val open = (content.getChildAt(0) as? NowPlayingPanel)?.listsOpen == true
        favorites.visibility = if (type == PaneType.MUSIC) VISIBLE else GONE
        favorites.background = rounded(if (open) accent else C.PANEL2, 14)
        favorites.setTextColor(if (open && dark) 0xFF101418.toInt() else C.TEXT)
    }
}

package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import no.carlink.launcher.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Oversikten over favorittene i musikkvinduet. Trykk = spill, langt trykk = navn, rekkefølge og fjern. */
@SuppressLint("ViewConstructor")
class PlaylistsView(ctx: Context, private val picked: (Playlists.P) -> Unit) : ScopedFrame(ctx) {
    private var all: List<Playlists.P> = emptyList()
    private val lists get() = all.filter { it.video == videos }
    private var videos = false
    private val musicTab = tab("Music") { page(false) }
    private val videoTab = tab("Videos") { page(true) }

    private fun tab(text: String, run: () -> Unit) = context.label(text, 18f, C.TEXT, true).apply { gravity = Gravity.CENTER; setOnClickListener { run() } }

    private fun page(video: Boolean) { videos = video; style(); adapter.notifyDataSetChanged() }

    private fun style() {
        val a = Ambient.accent.value
        val dark = androidx.core.graphics.ColorUtils.calculateLuminance(a) > 0.5
        for ((v, on) in listOf(musicTab to !videos, videoTab to videos)) {
            v.background = rounded(if (on) a else C.PANEL2, 20)
            v.setTextColor(if (on && dark) 0xFF101418.toInt() else C.TEXT)
        }
    }

    /** Smal rute i delt visning: mindre faner, så listene får plass. */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val small = w < 460.dp
        post { for (t in listOf(musicTab, videoTab)) { t.textSize = if (small) 14f else 18f; t.layoutParams = t.layoutParams.apply { width = if (small) 72.dp else 124.dp } } }
    }

    /** Ett steg tilbake: fra videoene til musikken. false = ingenting å gå tilbake til her. */
    fun back(): Boolean { if (!videos) return false; page(false); return true }
    private var pictures: Map<String, Bitmap> = emptyMap()

    private val adapter = object : BaseAdapter() {
        override fun getCount() = lists.size + 1
        override fun getItem(i: Int) = i
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, convert: View?, parent: ViewGroup?): View {
            val v = (convert as? LinearLayout) ?: LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(4.dp, 6.dp, 4.dp, 6.dp)
                addView(ImageView(context).apply { outlineProvider = ViewOutlineProvider.BACKGROUND; clipToOutline = true }, LinearLayout.LayoutParams(150.dp, 150.dp))
                addView(context.label("", 18f, C.TEXT, true).apply {
                    maxLines = 2; ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER; setPadding(0, 6.dp, 0, 0)
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
            val iv = v.getChildAt(0) as ImageView; val tv = v.getChildAt(1) as TextView
            val p = lists.getOrNull(i)
            val b = p?.let { pictures[it.id] }
            iv.background = rounded(if (p?.id == "LM") Ambient.accent.value else C.PANEL2, 14)
            if (b != null) { iv.clearColorFilter(); iv.scaleType = ImageView.ScaleType.CENTER_CROP; iv.setPadding(0, 0, 0, 0); iv.setImageBitmap(b) }
            else {
                iv.setColorFilter(C.TEXT); iv.scaleType = ImageView.ScaleType.FIT_CENTER; iv.setPadding(44.dp, 44.dp, 44.dp, 44.dp)
                iv.setImageResource(if (p == null) R.drawable.ic_add else R.drawable.ic_music)
            }
            tv.text = if (p == null) "Add" else p.name.ifBlank { "Playlist" }
            return v
        }
    }

    init {
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; setPadding(16.dp, 8.dp, 16.dp, 10.dp) }
        val tabs = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        tabs.addView(musicTab, LinearLayout.LayoutParams(124.dp, 68.dp).apply { bottomMargin = 14.dp })
        tabs.addView(videoTab, LinearLayout.LayoutParams(124.dp, 68.dp))
        col.addView(tabs, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT).apply { rightMargin = 14.dp })
        style()
        col.addView(GridView(ctx).apply {
            numColumns = GridView.AUTO_FIT
            columnWidth = 172.dp
            horizontalSpacing = 14.dp
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            verticalSpacing = 12.dp
            selector = ColorDrawable(Color.TRANSPARENT)
            adapter = this@PlaylistsView.adapter
            setOnItemClickListener { _, _, i, _ -> lists.getOrNull(i)?.let(picked) ?: how() }
            setOnItemLongClickListener { _, _, i, _ -> lists.getOrNull(i)?.let { menu(it) }; true }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        addView(col, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    override fun onStart(scope: CoroutineScope) {
        Playlists.fetch(context)
        scope.launch {
            Playlists.changed.collect {
                all = Playlists.list(context); adapter.notifyDataSetChanged()
                val l = all
                pictures = withContext(Dispatchers.IO) { l.mapNotNull { p -> Playlists.picture(context, p.id)?.let { p.id to it } }.toMap() }
                adapter.notifyDataSetChanged()
            }
        }
    }

    private fun how() = CarMenu.show(context, "Add a playlist", listOf(
        (if (videos) "YouTube" to "com.google.android.youtube" else "YouTube Music" to Playlists.PKG).let { (name, pkg) ->
            CarMenu.Item("Open $name") { context.packageManager.getLaunchIntentForPackage(pkg)?.let { Launch.start(context, it) } } }),
        sub = "Open a playlist ${if (videos) "in YouTube" else "or an album in YouTube Music"}, tap Share and choose CarLink. On the phone, choose \"Send to car\".")

    private fun menu(p: Playlists.P) = CarMenu.show(context, p.name.ifBlank { "Playlist" }, listOf(
        CarMenu.Item("Play") { picked(p) },
        CarMenu.Item("Rename") { rename(p) },
        CarMenu.Item("Move to the front") { Playlists.first(context, p.id) },
        CarMenu.Item(if (p.video) "Move to Music" else "Move to Videos") { Playlists.setVideo(context, p.id, !p.video) },
        CarMenu.Item("Remove from Favorites", danger = true) { Playlists.remove(context, p.id) },
    ))

    private fun rename(p: Playlists.P) {
        val field = EditText(context).apply { setText(p.name); setSingleLine(); setSelection(text.length) }
        MapLink.owner?.keyboardForCarLink(true)     // med kartet på siden har Maps ellers tastaturet
        OpenWindows.track(android.app.AlertDialog.Builder(context).setTitle("Name").setView(field)
            .setPositiveButton("OK") { _, _ -> field.text.toString().trim().take(60).takeIf { it.isNotEmpty() }?.let { Playlists.rename(context, p.id, it) } }
            .setNegativeButton("Cancel", null).setOnDismissListener { MapLink.owner?.keyboardForCarLink(false) }.show())
    }
}

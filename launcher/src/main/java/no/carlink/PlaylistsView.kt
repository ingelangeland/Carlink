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
    private var lists: List<Playlists.P> = emptyList()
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
                addView(ImageView(context).apply { outlineProvider = ViewOutlineProvider.BACKGROUND; clipToOutline = true }, LinearLayout.LayoutParams(112.dp, 112.dp))
                addView(context.label("", 14f, C.TEXT, true).apply {
                    maxLines = 2; ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER; setPadding(0, 6.dp, 0, 0)
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
            val iv = v.getChildAt(0) as ImageView; val tv = v.getChildAt(1) as TextView
            val p = lists.getOrNull(i)
            val b = p?.let { pictures[it.id] }
            iv.background = rounded(if (p?.id == "LM") Ambient.accent.value else C.PANEL2, 14)
            if (b != null) { iv.clearColorFilter(); iv.scaleType = ImageView.ScaleType.CENTER_CROP; iv.setPadding(0, 0, 0, 0); iv.setImageBitmap(b) }
            else {
                iv.setColorFilter(C.TEXT); iv.scaleType = ImageView.ScaleType.FIT_CENTER; iv.setPadding(34.dp, 34.dp, 34.dp, 34.dp)
                iv.setImageResource(if (p == null) R.drawable.ic_add else R.drawable.ic_music)
            }
            tv.text = if (p == null) "Add" else p.name.ifBlank { "Playlist" }
            return v
        }
    }

    init {
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(16.dp, 4.dp, 16.dp, 10.dp) }
        col.addView(GridView(ctx).apply {
            numColumns = GridView.AUTO_FIT
            columnWidth = 132.dp
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            verticalSpacing = 4.dp
            selector = ColorDrawable(Color.TRANSPARENT)
            adapter = this@PlaylistsView.adapter
            setOnItemClickListener { _, _, i, _ -> lists.getOrNull(i)?.let(picked) ?: how() }
            setOnItemLongClickListener { _, _, i, _ -> lists.getOrNull(i)?.let { menu(it) }; true }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(col, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    override fun onStart(scope: CoroutineScope) {
        Playlists.fetch(context)
        scope.launch {
            Playlists.changed.collect {
                lists = Playlists.list(context); adapter.notifyDataSetChanged()
                val l = lists
                pictures = withContext(Dispatchers.IO) { l.mapNotNull { p -> Playlists.picture(context, p.id)?.let { p.id to it } }.toMap() }
                adapter.notifyDataSetChanged()
            }
        }
    }

    private fun how() = CarMenu.show(context, "Add a playlist", listOf(
        CarMenu.Item("Open YouTube Music") { context.packageManager.getLaunchIntentForPackage(Playlists.PKG)?.let { Launch.start(context, it) } }),
        sub = "Open a playlist or an album in YouTube Music, tap Share and choose CarLink. On the phone, choose \"Send to car\".")

    private fun menu(p: Playlists.P) = CarMenu.show(context, p.name.ifBlank { "Playlist" }, listOf(
        CarMenu.Item("Play") { picked(p) },
        CarMenu.Item("Rename") { rename(p) },
        CarMenu.Item("Move to the front") { Playlists.first(context, p.id) },
        CarMenu.Item("Remove from Favorites", danger = true) { Playlists.remove(context, p.id) },
    ))

    private fun rename(p: Playlists.P) {
        val field = EditText(context).apply { setText(p.name); setSingleLine(); setSelection(text.length) }
        OpenWindows.track(android.app.AlertDialog.Builder(context).setTitle("Name").setView(field)
            .setPositiveButton("OK") { _, _ -> field.text.toString().trim().take(60).takeIf { it.isNotEmpty() }?.let { Playlists.rename(context, p.id, it) } }
            .setNegativeButton("Cancel", null).show())
    }
}

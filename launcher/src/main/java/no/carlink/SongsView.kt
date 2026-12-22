package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Sangene i lista som spilles. Trykk = hopp rett til sangen. Høye rader, så de er lette å treffe under kjøring. */
@SuppressLint("ViewConstructor")
class SongsView(ctx: Context, private val picked: (Hub.Song) -> Unit) : ScopedFrame(ctx) {
    private var songs: List<Hub.Song> = emptyList()

    private val adapter = object : BaseAdapter() {
        override fun getCount() = songs.size
        override fun getItem(i: Int) = songs[i]
        override fun getItemId(i: Int) = songs[i].id
        override fun getView(i: Int, convert: View?, parent: ViewGroup?): View {
            val v = (convert as? LinearLayout) ?: LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(6.dp, 0, 20.dp, 0)
                minimumHeight = 66.dp
                addView(ImageView(context).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background = rounded(0x22FFFFFF, 10)
                    outlineProvider = ViewOutlineProvider.BACKGROUND; clipToOutline = true
                }, LinearLayout.LayoutParams(54.dp, 54.dp).apply { rightMargin = 16.dp })
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(context.label("", 18f, C.TEXT, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
                    addView(context.label("", 14f, C.SUB).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            val s = songs[i]
            SongCovers.show(v.getChildAt(0) as ImageView, s.cover)
            val texts = v.getChildAt(1) as LinearLayout
            (texts.getChildAt(0) as TextView).apply { text = s.title.ifBlank { "Unknown title" }; setTextColor(if (s.now) Ambient.accent.value else C.TEXT) }
            (texts.getChildAt(1) as TextView).apply { text = s.artist; visibility = if (s.artist.isBlank()) GONE else VISIBLE }
            v.background = rounded(if (s.now) Ambient.alpha(Ambient.accent.value, 0x33) else 0x14FFFFFF, 14)
            return v
        }
    }

    private val list = ListView(ctx).apply {
        divider = ColorDrawable(Color.TRANSPARENT); dividerHeight = 8.dp
        selector = ColorDrawable(Color.TRANSPARENT)
        setPadding(16.dp, 6.dp, 16.dp, 12.dp); clipToPadding = false
        adapter = this@SongsView.adapter
        setOnItemClickListener { _, _, i, _ -> songs.getOrNull(i)?.let(picked) }
    }
    private val empty = ctx.label("", 18f, C.SUB).apply { gravity = Gravity.CENTER; setPadding(30.dp, 0, 30.dp, 0) }

    init {
        addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(empty, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    override fun onStart(scope: CoroutineScope) {
        SongCovers.opened()
        var first = true
        scope.launch {
            // Ny kø, ny sang eller bytte mellom telefonen og skjermen
            combine(Hub.queueChanged, Ambient.media.map { (m, _) -> Triple(m?.title, m?.artist, m === Hub.localMedia.value) }.distinctUntilChanged()) { _, k -> k.third }.collect { here ->
                songs = if (here) MediaListener.songs() else emptyList()
                empty.text = if (here) "The music app does not show its songs" else "The songs are shown for music played on this screen"
                empty.visibility = if (songs.isEmpty()) VISIBLE else GONE
                adapter.notifyDataSetChanged()
                if (first && songs.isNotEmpty()) { first = false; list.setSelection((songs.indexOfFirst { it.now } - 1).coerceAtLeast(0)) }
            }
        }
    }
}

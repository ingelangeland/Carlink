package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewOutlineProvider
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import androidx.palette.graphics.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.min

/** «Spilles nå» med coverbilde, fremdrift og knapper. Tilpasser seg panelets størrelse. */
@SuppressLint("ViewConstructor")
class NowPlayingPanel(ctx: Context) : ScopedFrame(ctx) {

    private val box = LinearLayout(ctx).apply { gravity = Gravity.CENTER; setPadding(20.dp, 12.dp, 20.dp, 16.dp) }
    private val cover = ImageView(ctx).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        background = rounded(C.PANEL2, 18)
        outlineProvider = ViewOutlineProvider.BACKGROUND
        clipToOutline = true
        elevation = 8.dp.toFloat()
    }
    private val info = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
    private val title = ctx.label("", 22f, C.TEXT, true).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER }
    private val artist = ctx.label("", 16f, C.SUB).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER }
    private val source = ctx.label("", 12f, C.ACCENT, true).apply { gravity = Gravity.CENTER }
    private val knob = GradientDrawable().apply { shape = GradientDrawable.OVAL; setSize(22.dp, 22.dp); setColor(C.ACCENT) }
    /** Dra eller trykk for å spole. Sangen hopper først når du slipper. */
    private val progress = SeekBar(ctx).apply {
        max = 1000
        progressDrawable = LayerDrawable(arrayOf(rounded(0xFFFFFFFF.toInt(), 4), ClipDrawable(rounded(0xFFFFFFFF.toInt(), 4), Gravity.START, ClipDrawable.HORIZONTAL))).apply {
            setId(0, android.R.id.background); setId(1, android.R.id.progress)
            for (i in 0..1) { setLayerHeight(i, 8.dp); setLayerGravity(i, Gravity.CENTER_VERTICAL or Gravity.FILL_HORIZONTAL) }
        }
        thumb = knob
        splitTrack = false
        isFocusable = false
        contentDescription = "Position in the song"
        progressTintList = ColorStateList.valueOf(C.ACCENT)
        progressBackgroundTintList = ColorStateList.valueOf(C.DIV)
    }
    private val time = ctx.label("", 12f, C.SUB).apply { gravity = Gravity.CENTER }
    private val playBtn: ImageButton
    private var dragging: Hub.Media? = null      // sangen du spoler i
    private var seekMs = 0L
    private var seekAt = -1_000_000L             // sist spolt: vis stedet du valgte til musikkappen har svart
    private var media: Hub.Media? = null
    private var lastArtId = Int.MIN_VALUE

    // ---- Favoritter
    private var over: ScopedFrame? = null        // oversikten som ligger over musikken nå
    val listsOpen get() = over is PlaylistsView
    val songsOpen get() = over is SongsView
    /** Kalles når en oversikt åpnes eller lukkes. */
    var onLists: (() -> Unit)? = null
    private var starting: String? = null

    fun toggleLists() {
        from = null
        cover(if (listsOpen) null else PlaylistsView(context) { p -> cover(null); start(p) })
    }

    fun toggleSongs() {
        val before = over as? PlaylistsView
        cover(if (songsOpen) null else SongsView(context) { s -> cover(null); MediaListener.playSong(s.id) })
        from = before
    }

    /** Oversikten sangene ble åpnet fra: «tilbake» går dit igjen. */
    private var from: PlaylistsView? = null

    /** Ett steg tilbake i musikkvinduet. false = ingen oversikt er åpen. */
    fun back(): Boolean {
        val v = over ?: return false
        if (v is PlaylistsView && v.back()) return true
        val to = from; from = null
        cover(if (v is SongsView) to else null)
        return true
    }

    private fun cover(v: ScopedFrame?) {
        over?.let { removeView(it) }
        over = v
        box.visibility = if (v == null) VISIBLE else INVISIBLE
        if (v != null) addView(v, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        onLists?.invoke()
    }

    private fun start(p: Playlists.P) {
        val text = "STARTING ${p.name.ifBlank { "PLAYLIST" }.uppercase()} …"
        starting = text; source.text = text
        Playlists.play(context, p) { ok ->
            if (starting != text) return@play
            starting = null
            render(media, if (ok) media?.app?.uppercase().orEmpty() else "COULD NOT START THE PLAYLIST")
        }
    }

    private val seeker = object : SeekBar.OnSeekBarChangeListener {
        override fun onStartTrackingTouch(s: SeekBar) { dragging = media }
        override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
            val m = dragging ?: return
            if (fromUser) time.text = "${fmt(p * m.durationMs / 1000)} / ${fmt(m.durationMs)}"
        }
        override fun onStopTrackingTouch(s: SeekBar) {
            val m = dragging; dragging = null
            // Byttet sangen mens du dro, gjelder ikke valget lenger
            if (m != null && m.durationMs > 0 && m.title == media?.title && m.artist == media?.artist) {
                seekMs = s.progress * m.durationMs / 1000; seekAt = SystemClock.elapsedRealtime()
                Hub.mediaCommand(MediaCommand.seek(seekMs))
            }
            tick()
        }
    }

    init {
        info.addView(source)
        info.addView(title, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 4.dp })
        info.addView(artist, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 2.dp })
        info.addView(progress, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 40.dp).apply { topMargin = 4.dp })
        progress.setOnSeekBarChangeListener(seeker)
        info.addView(time, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val controls = LinearLayout(ctx).apply { gravity = Gravity.CENTER }
        controls.addView(ctrl(android.R.drawable.ic_media_previous, 52, "prev"))
        playBtn = ctrl(android.R.drawable.ic_media_play, 68, "toggle").apply { background = rounded(C.ACCENT, 34) }
        controls.addView(playBtn, LinearLayout.LayoutParams(68.dp, 68.dp).apply { setMargins(18.dp, 0, 18.dp, 0) })
        controls.addView(ctrl(android.R.drawable.ic_media_next, 52, "next"))
        info.addView(controls, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 12.dp })

        box.addView(cover); box.addView(info)
        addView(box, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        render(null, "")
    }

    private fun ctrl(icon: Int, sizeDp: Int, action: String) = ImageButton(context).apply {
        setImageResource(icon)
        setColorFilter(C.TEXT)
        scaleType = ImageView.ScaleType.FIT_CENTER
        setPadding(12.dp, 12.dp, 12.dp, 12.dp)
        background = rounded(C.PANEL2, sizeDp / 2)
        layoutParams = LinearLayout.LayoutParams(sizeDp.dp, sizeDp.dp)
        setOnClickListener { Hub.mediaCommand(action) }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        post { relayout(w, h) }
    }

    private fun relayout(w: Int, h: Int) {
        val horiz = w > h * 1.15f
        box.orientation = if (horiz) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        val size = if (horiz) min(h - 40.dp, (w * 0.42f).toInt()) else min(w - 48.dp, h - 260.dp)
        cover.visibility = if (size < 56.dp) GONE else VISIBLE
        cover.layoutParams = LinearLayout.LayoutParams(size.coerceAtLeast(1), size.coerceAtLeast(1)).apply {
            if (horiz) rightMargin = 24.dp else bottomMargin = 14.dp
        }
        info.layoutParams = if (horiz) LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        else LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        box.requestLayout()
    }

    override fun onStart(scope: CoroutineScope) {
        scope.launch {
            Ambient.media.collect { (m, src) -> render(m, src) }
        }
        scope.launch { while (isActive) { tick(); delay(1000) } }
        scope.launch {
            Ambient.accent.collect { a ->
                progress.progressTintList = ColorStateList.valueOf(a)
                knob.setColor(a)
                source.setTextColor(a)
                playBtn.background = rounded(a, 34)
                playBtn.setColorFilter(if (androidx.core.graphics.ColorUtils.calculateLuminance(a) > 0.5) 0xFF101418.toInt() else C.TEXT)
            }
        }
    }

    private fun render(m: Hub.Media?, src: String) {
        if (m?.title != media?.title || m?.artist != media?.artist) seekAt = -1_000_000L
        media = m
        if (m == null) {
            source.text = ""
            title.text = "No music playing"
            artist.text = if (Hub.connected.value) "Start music on the phone" else "Connect the phone, or allow notification access for local music"
            playBtn.setImageResource(android.R.drawable.ic_media_play)
            setArt(null, Int.MIN_VALUE + 1)
            tick(); return
        }
        source.text = starting ?: src
        title.text = m.title.ifBlank { "Unknown title" }
        artist.text = listOf(m.artist, m.album).filter { it.isNotBlank() }.joinToString(" · ")
        playBtn.setImageResource(if (m.playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
        setArt(m.art, m.artId)
        tick()
    }

    private fun setArt(art: android.graphics.Bitmap?, id: Int) {
        if (id == lastArtId) return
        lastArtId = id
        if (art == null) {
            cover.scaleType = ImageView.ScaleType.CENTER
            cover.setImageResource(android.R.drawable.ic_media_play)
            cover.setColorFilter(C.SUB)
            return
        }
        cover.clearColorFilter()
        cover.scaleType = ImageView.ScaleType.CENTER_CROP
        cover.setImageBitmap(art)

    }

    private fun tick() {
        val m = media
        val can = m != null && m.durationMs > 0
        progress.isEnabled = can
        knob.alpha = if (can) 255 else 0
        if (dragging != null) return
        if (m == null || !can) { progress.progress = 0; time.text = ""; return }
        val since = SystemClock.elapsedRealtime() - seekAt
        val pos = if (since < SEEK_SHOW_MS) seekMs else m.currentPosition()
        progress.progress = (pos * 1000 / m.durationMs).toInt()
        time.text = "${fmt(pos)} / ${fmt(m.durationMs)}"
    }

    private companion object { const val SEEK_SHOW_MS = 1500L }

    private fun fmt(ms: Long): String { val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60) }
}

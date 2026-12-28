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
import no.carlink.launcher.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.min

/**
 * «Spilles nå» med coverbilde, fremdrift og knapper. Tilpasser seg panelets størrelse.
 * [page]: musikksiden ([MusicCard]) legger ut de samme delene selv, etter tegningen; alt om musikken er felles.
 */
@SuppressLint("ViewConstructor")
open class NowPlayingPanel(ctx: Context, private val page: Boolean = false) : ScopedFrame(ctx) {

    private val box = LinearLayout(ctx).apply { gravity = Gravity.CENTER; setPadding(20.dp, 12.dp, 20.dp, 16.dp) }
    protected val cover = ImageView(ctx).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        background = rounded(C.PANEL2, 18)
        outlineProvider = ViewOutlineProvider.BACKGROUND
        clipToOutline = true
        if (!page) elevation = 8.dp.toFloat()
    }
    private val info = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
    protected val title = ctx.label("", 22f, C.TEXT, true).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER }
    protected val artist = ctx.label("", 16f, C.SUB).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER }
    protected val source = ctx.label("", 12f, C.ACCENT, true).apply { gravity = Gravity.CENTER }
    private val knob = GradientDrawable().apply { shape = GradientDrawable.OVAL; setSize(22.dp, 22.dp); setColor(C.ACCENT) }
    /** Dra eller trykk for å spole. Sangen hopper først når du slipper. */
    protected val progress = SeekBar(ctx).apply {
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
    protected val time = ctx.label("", 12f, C.SUB).apply { gravity = Gravity.CENTER }
    /** Bare på musikksiden: lengden står for seg selv til høyre. */
    protected val length = ctx.label("", 12f, C.SUB)
    protected val prevBtn: ImageButton
    protected val playBtn: ImageButton
    protected val nextBtn: ImageButton
    /** Det en oversikt (Songs, Favorites) skjuler, hvor langt ned den begynner, og hvor mye som er fritt under den. */
    protected var under: android.view.View = box
    protected var overTop = 0
    protected var overEnd = 0
    private var dragging: Hub.Media? = null      // sangen du spoler i
    private var seekMs = 0L
    private var seekAt = -1_000_000L             // sist spolt: vis stedet du valgte til musikkappen har svart
    private var media: Hub.Media? = null
    private var lastArtId = Int.MIN_VALUE

    // ---- Favoritter
    protected var over: ScopedFrame? = null; private set        // oversikten som ligger over musikken nå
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
        under.visibility = if (v == null) VISIBLE else INVISIBLE
        if (v != null) addView(v, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply { topMargin = overTop; bottomMargin = overEnd })
        onLists?.invoke()
    }

    private fun start(p: Playlists.P) {
        val text = "STARTING ${p.name.ifBlank { "PLAYLIST" }.uppercase()} …"
        starting = text; note(text)
        Playlists.play(context, p) { ok ->
            if (starting != text) return@play
            starting = null
            render(media, if (ok) media?.app?.uppercase().orEmpty() else NO_START)
        }
    }

    private val seeker = object : SeekBar.OnSeekBarChangeListener {
        override fun onStartTrackingTouch(s: SeekBar) { dragging = media }
        override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
            val m = dragging ?: return
            if (fromUser) showTime(p * m.durationMs / 1000, m.durationMs)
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
        progress.setOnSeekBarChangeListener(seeker)
        prevBtn = ctrl(if (page) R.drawable.ic_page_prev else android.R.drawable.ic_media_previous, 52, "prev")
        playBtn = ctrl(play(false), 68, "toggle").apply { background = rounded(C.ACCENT, if (page) 200 else 34) }
        nextBtn = ctrl(if (page) R.drawable.ic_page_next else android.R.drawable.ic_media_next, 52, "next")
        if (!page) ownLayout()
        render(null, "")
    }

    private fun ownLayout() {
        info.addView(source)
        info.addView(title, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 4.dp })
        info.addView(artist, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 2.dp })
        info.addView(progress, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 40.dp).apply { topMargin = 4.dp })
        info.addView(time, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val controls = LinearLayout(context).apply { gravity = Gravity.CENTER }
        controls.addView(prevBtn)
        controls.addView(playBtn, LinearLayout.LayoutParams(68.dp, 68.dp).apply { setMargins(18.dp, 0, 18.dp, 0) })
        controls.addView(nextBtn)
        info.addView(controls, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 12.dp })

        box.addView(cover); box.addView(info)
        addView(box, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun play(playing: Boolean) = when {
        page -> if (playing) R.drawable.ic_page_pause else R.drawable.ic_play
        playing -> android.R.drawable.ic_media_pause
        else -> android.R.drawable.ic_media_play
    }
    /** Hvor musikken kommer fra, eller en beskjed. Musikksiden viser bare beskjedene. */
    private fun note(text: String, message: Boolean = true) {
        if (!page) { source.text = text; return }
        val list = if (message) null else listName
        source.text = if (message) text else list.orEmpty()
        source.visibility = if (source.text.isEmpty()) GONE else VISIBLE
        listShown(list != null)
    }
    /** Musikksiden: navnet på spillelista som spilles, der beskjedene ellers står (PLAN 2.69). */
    private var listName: String? = null
    protected open fun listShown(on: Boolean) {}
    private fun showTime(pos: Long, all: Long) { if (page) { time.text = fmt(pos); length.text = fmt(all) } else time.text = "${fmt(pos)} / ${fmt(all)}" }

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
        if (!page) post { relayout(w, h) }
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
        if (page) scope.launch {
            combine(PlayingList.id, Playlists.changed, Ambient.media) { id, n, (m, _) -> (if (m?.pkg == Playlists.PKG) id else null) to n }.distinctUntilChanged()
                .collect { (id, _) ->
                    val name = id?.let { i -> Playlists.list(context).firstOrNull { it.id == i }?.name?.takeIf { it.isNotBlank() } }
                    if (name != listName) { listName = name; render(media, if (source.text == NO_START) NO_START else "") }
                }
        }
        scope.launch { while (isActive) { tick(); delay(1000) } }
        scope.launch {
            Ambient.accent.collect { a ->
                progress.progressTintList = ColorStateList.valueOf(a)
                knob.setColor(a)
                source.setTextColor(a)
                playBtn.background = rounded(a, if (page) 200 else 34)
                playBtn.setColorFilter(if (androidx.core.graphics.ColorUtils.calculateLuminance(a) > 0.5) 0xFF101418.toInt() else C.TEXT)
            }
        }
    }

    private fun render(m: Hub.Media?, src: String) {
        if (m?.title != media?.title || m?.artist != media?.artist) seekAt = -1_000_000L
        media = m
        if (m == null) {
            note("", false)
            title.text = "No music playing"
            artist.text = if (Hub.connected.value) "Start music on the phone" else "Connect the phone, or allow notification access for local music"
            playBtn.setImageResource(play(false))
            setArt(null, Int.MIN_VALUE + 1)
            tick(); return
        }
        note(starting ?: src, starting != null || src == NO_START)
        title.text = m.title.ifBlank { "Unknown title" }
        artist.text = (if (page) listOf(m.artist) else listOf(m.artist, m.album)).filter { it.isNotBlank() }.joinToString(" · ")
        playBtn.setImageResource(play(m.playing))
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
        knob.alpha = if (can && !page) 255 else 0
        if (dragging != null) return
        if (m == null || !can) { progress.progress = 0; time.text = ""; length.text = ""; return }
        val since = SystemClock.elapsedRealtime() - seekAt
        val pos = if (since < SEEK_SHOW_MS) seekMs else m.currentPosition()
        progress.progress = (pos * 1000 / m.durationMs).toInt()
        showTime(pos, m.durationMs)
    }

    private companion object { const val SEEK_SHOW_MS = 1500L; const val NO_START = "COULD NOT START THE PLAYLIST" }

    private fun fmt(ms: Long): String { val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60) }
}

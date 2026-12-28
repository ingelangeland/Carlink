package no.carlink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject

/** Home: er bilen tilkoblet, det som mangler, ny versjon, musikken og ruten. */
class HomePage(act: PhoneActivity) : Page(act) {
    private var link = PhoneAppRules.Link.OFF
    override val sky get() = if (act.missing.isNotEmpty()) Ink.ORANGE else if (link == PhoneAppRules.Link.CONNECTED) Ink.GREEN else Ink.CALM

    private val state = act.h1("Not connected")
    private val beam = Beam()
    private val line = act.sub("")
    private val disconnect = WordButton(act, "Disconnect", Ink.GREY) { act.disconnect() }
    private val connect = LitButton(act, "Connect", Ink.GREEN) { act.connect() }
    private val status = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }

    private val fixText = act.name(""); private val fixWhy = act.sub("")
    private val fix = GlowBox(act, Ink.ORANGE).apply {
        addView(fixText); addView(fixWhy, lp(top = 3, bottom = 12))
        addView(LitButton(act, "Fix it", Ink.ORANGE) { act.missing.firstOrNull()?.go?.invoke() })
    }
    private val newText = act.name("")
    private val update = GlowBox(act, Ink.BLUE).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding(18.dp, 8.dp, 10.dp, 8.dp)
        addView(newText, LinearLayout.LayoutParams(0, WRAP, 1f)); addView(WordButton(act, "Update", Ink.BLUE) { act.update() })
    }

    private val cover = Cover()
    private val song = act.name("Nothing playing").apply { maxLines = 3; ellipsize = TextUtils.TruncateAt.END }
    private val artist = act.sub("").apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }
    private val source = act.sub("").apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
    private val play = PlayButton()

    private val spring = act.spring()
    private val rule = Rule()
    private val field = EditText(act).apply {
        hint = "Address or place"; setHintTextColor(0xFFAEB5BF.toInt()); setTextColor(Ink.WHITE); typeface = Ink.plain
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f); isSingleLine = true; minHeight = 54.dp; setPadding(16.dp, 8.dp, 16.dp, 8.dp)
        setOnFocusChangeListener { _, _ -> dressField() }
    }
    private val start = LitButton(act, "Start navigation in the car", Accent.TURQUOISE) { send() }
    private val tip = act.sub(strong("In Google Maps: tap Share, then Send to car.", "Share", "Send to car"))

    private val music: LinearLayout
    private var accent = Accent.TURQUOISE
    private var typing = false
    private var media: Hub.Media? = null

    init {
        val head = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            addView(state); addView(beam, LinearLayout.LayoutParams(190.dp, 14.dp).apply { topMargin = 1.dp; marginStart = (-16).dp }); addView(line, lp(top = 2))
        }
        status.addView(Beside(act, head, disconnect), lp(top = 4))
        status.addView(connect, lp(top = 12))
        view.addView(status)
        view.addView(update, lp(top = 14)); view.addView(fix, lp(top = 14))
        music = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
            addView(cover, LinearLayout.LayoutParams(64.dp, 64.dp).apply { marginEnd = 16.dp })
            addView(LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; addView(song); addView(artist, lp(top = 2)); addView(source, lp(top = 4)) }, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        view.addView(music, lp(top = 20))
        view.addView(LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER
            addView(act.iconButton(Glyph.PREV, 32, 56, "Previous") { MediaListener.control("prev") })
            addView(play, LinearLayout.LayoutParams(66.dp, 66.dp).apply { marginStart = 26.dp; marginEnd = 26.dp })
            addView(act.iconButton(Glyph.NEXT, 32, 56, "Next") { MediaListener.control("next") })
        }, lp(top = 10))
        view.addView(spring, lp(h = 0, weight = 1f))
        view.addView(rule, lp(h = 1, top = 12, bottom = 12))
        view.addView(act.h2("Send a route to the car"))
        view.addView(field, lp(top = 9)); view.addView(start, lp(top = 12)); view.addView(tip, lp(top = 9))
        dressField(); refresh(); media(null)
    }

    override fun refresh() {
        link = PhoneAppRules.link(LinkService.senderOn.value, Hub.connected.value)
        state.put(when (link) { PhoneAppRules.Link.CONNECTED -> "Connected"; PhoneAppRules.Link.LOOKING -> "Looking for the car"; PhoneAppRules.Link.OFF -> "Not connected" })
        line.put(PhoneAppRules.line(link, Hub.status.value, ConnTimeline.last.value, act.startsItself()))
        connect.shown(link == PhoneAppRules.Link.OFF)
        disconnect.shown(link != PhoneAppRules.Link.OFF); disconnect.put(if (link == PhoneAppRules.Link.LOOKING) "Stop" else "Disconnect")
        beam.color(sky)
        val m = act.missing.firstOrNull()
        if (m != null) { fixText.put(m.sub.title); fixWhy.put(m.sub.why) }
        fix.shown(m != null && !typing)
        val n = Updater.available.value
        if (n != null) newText.put("New version ${n.versionName}")
        update.shown(n != null && !typing)
        cover.size()
    }

    override fun tint(accent: Int) { this.accent = accent; start.tint(accent); play.tint(accent); source.setTextColor(Ink.mix(accent, 0.67f, Ink.WHITE)); cover.glow(accent); dressField() }

    /** Tastaturet er fremme: bare musikken, feltet og knappen, så ingenting av det dekkes. */
    override fun typing(on: Boolean) {
        if (typing == on) return
        typing = on
        status.shown(!on); spring.shown(!on); tip.shown(!on)
        music.layoutParams = lp(top = if (on) 0 else 20)
        if (!on) field.clearFocus()          // ellers blinker markøren videre i ro
        refresh()
        if (on) start.post { start.requestRectangleOnScreen(android.graphics.Rect(0, 0, start.width, start.height + 8.dp), true) }
    }

    fun media(m: Hub.Media?) {
        media = m
        song.put(if (m == null) "Nothing playing" else m.title.ifBlank { "Unknown title" })
        artist.put(m?.artist ?: ""); artist.shown(!m?.artist.isNullOrBlank())
        source.put(m?.app ?: ""); source.shown(!m?.app.isNullOrBlank())
        cover.show(m?.art); cover.size()
        play.playing(m?.playing == true)
    }

    private fun send() {
        val q = field.text.toString().trim()
        if (q.isEmpty()) return
        if (Hub.send(JSONObject().put("t", "nav").put("q", q))) act.toast("Sent to the car") else act.toast("Not connected")
    }

    private fun dressField() {
        val on = field.isFocused
        val body = GradientDrawable().apply { setColor(if (on) 0x1FFFFFFF else 0x14FFFFFF); cornerRadius = 16.dp.toFloat() }
        val under = GradientDrawable().apply { setColor(if (on) accent else 0); cornerRadius = 16.dp.toFloat() }
        // Streken under: den fargede flaten stikker 2 dp ut under den mørke
        field.background = if (!on) body else android.graphics.drawable.LayerDrawable(arrayOf(under, GradientDrawable().apply { setColor(0xFF22262B.toInt()); cornerRadius = 16.dp.toFloat() })).apply { setLayerInset(1, 0, 0, 0, 2.dp) }
        field.setPadding(16.dp, 8.dp, 16.dp, 8.dp)
        field.textCursorDrawable = GradientDrawable().apply { setColor(accent); setSize(2.dp, 24.dp) }
    }

    /** Coveret, eller en note når det ikke finnes. */
    private inner class Cover : androidx.appcompat.widget.AppCompatImageView(act), Lit {
        private var art: Bitmap? = null; private var glow = Accent.TURQUOISE; private var side = 0
        init { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO; outlineProvider = ViewOutlineProvider.BACKGROUND; clipToOutline = true; bare() }
        private fun bare() {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF4E565F.toInt(), 0xFF2B2F35.toInt())).apply { cornerRadius = 14.dp.toFloat() }
            scaleType = ScaleType.CENTER; setImageDrawable(GlyphIcon(Glyph.NOTE, 30, Ink.WHITE))
        }
        fun show(b: Bitmap?) {
            if (b === art) return
            art = b
            if (b == null) bare() else { background = GradientDrawable().apply { setColor(0xFF14181D.toInt()); cornerRadius = 16.dp.toFloat() }; scaleType = ScaleType.CENTER_CROP; setImageBitmap(b) }
            again()
        }
        fun glow(k: Int) { glow = k; again() }
        private fun again() { var p = parent; while (p != null && p !is Lane) p = p.parent; (p as? Lane)?.invalidate() }
        /** Stort når det er god plass: tilkoblet, vanlig skrift og ingen beskjeder. */
        fun size() {
            val roomy = !typing && resources.configuration.fontScale < 1.2f && media != null
            val to = if (!roomy) 64 else if (link == PhoneAppRules.Link.CONNECTED && act.missing.isEmpty() && Updater.available.value == null) 148 else 84
            if (to == side) return
            side = to
            layoutParams = (layoutParams ?: return).apply { width = to.dp; height = to.dp }
            song.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (to == 148) 25f else 19f)
        }
        override fun halo(c: Canvas, x: Float, y: Float) { if (art != null) Ink.halo(c, x, y, x + width, y + height, 16.dp.toFloat(), 34.dp.toFloat(), Ink.mix(glow, 0.72f, Ink.BLACK), 0.25f) }
    }

    /** Den runde knappen i fargen fra coveret. */
    private inner class PlayButton : View(act), Lit {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG); private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
        private var color = Accent.TURQUOISE; private var on = false
        init { contentDescription = "Play"; press(33.dp.toFloat()); setOnClickListener { MediaListener.control("toggle") } }
        fun tint(k: Int) { if (k == color) return; color = k; shade(); invalidate() }
        fun playing(p: Boolean) { if (p == on) return; on = p; contentDescription = if (p) "Pause" else "Play"; invalidate() }
        private fun shade() {
            fill.shader = Ink.oval(width / 2f, height * 0.08f, width * 1.05f, width * 1.05f, intArrayOf(Ink.mix(color, 0.65f, Ink.WHITE), Ink.mix(color, 0.72f, Ink.BLACK), Ink.mix(color, 0.54f, Ink.BLACK)), floatArrayOf(0f, 0.62f, 1f))
            ink.color = if (androidx.core.graphics.ColorUtils.calculateLuminance(Ink.mix(color, 0.78f, Ink.BLACK)) > 0.17) 0xFF04110E.toInt() else Ink.WHITE
        }
        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = shade()
        override fun onDraw(c: Canvas) {
            c.drawCircle(width / 2f, height / 2f, width / 2f, fill)
            val s = 34 * Ui.density; (if (on) Glyph.PAUSE else Glyph.PLAY).draw(c, (width - s) / 2, (height - s) / 2, s, ink)
        }
        override fun halo(c: Canvas, x: Float, y: Float) = Ink.halo(c, x, y, x + width, y + height, width / 2f, 26.dp.toFloat(), color, 0.4f)
        override fun getAccessibilityClassName(): CharSequence = android.widget.Button::class.java.name
    }

    /** Lysstreken under navnet på tilstanden. */
    private inner class Beam : View(act) {
        private val glow = Paint(); private val core = Paint(); private var k = 0
        fun color(c: Int) { if (c == k) return; k = c; shade(); invalidate() }
        private fun shade() {
            glow.shader = Ink.oval(width / 2f, height / 2f, width / 2f, height / 2f, intArrayOf(Ink.alpha(k, 0.75f), Ink.alpha(k, 0f)))
            core.shader = Ink.oval(width / 2f, height / 2f, width * 0.38f, 1.5f * Ui.density, intArrayOf(Ink.WHITE, 0x00FFFFFF))
        }
        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = shade()
        override fun onDraw(c: Canvas) { c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), glow); c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), core) }
    }

    private inner class Rule : View(act) {
        private val p = Paint()
        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { p.shader = Ink.fade(0f, w.toFloat()) }
        override fun onDraw(c: Canvas) = c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
    }
}

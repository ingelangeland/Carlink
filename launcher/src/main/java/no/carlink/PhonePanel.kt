package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.View

/** Meldinger, og favoritter/siste samtaler, som et kort midt på skjermen. Skjermen bak blir bare mørkere. */
@SuppressLint("ViewConstructor")
class PhonePanel(ctx: Context, blurTarget: View) : GlassOverlay(ctx, blurTarget, dimOnly = true) {
    private val card = PhoneCard(ctx) { close() }
    override val body: View get() = card
    private var mode = PhoneCard.Mode.CALLS

    /** Mørkt felt bak kortet, større enn kortet og tonet ut mot skjermen (samme stil som dørvarselet). */
    private val behind = PanelBehind(ctx, card, 100.dp, SoftPanel(100.dp.toFloat(), peak = 240, glowX = 0.35f, glow = 45))

    init {
        addView(behind, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(card, LayoutParams(0, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        post { size() }
    }

    private fun size() {
        if (width <= 0) return
        val w = card.fit(width, height)
        val h = if (card.full) LayoutParams.MATCH_PARENT else LayoutParams.WRAP_CONTENT
        val lp = card.layoutParams
        if (lp.width != w || lp.height != h) { lp.width = w; lp.height = h; card.requestLayout() }
    }

    /** [conv] = samtalen som skal stå åpen (fra meldingskortet). */
    fun show(m: PhoneCard.Mode, conv: String? = null) { mode = m; openAt = conv; if (isOpen) onOpening() else open() }
    private var openAt: String? = null

    /** Simuleringen: kontaktene med [t9] tastet. */
    fun contacts(t9: String) { show(PhoneCard.Mode.CALLS); card.demoContacts(t9) }

    /** Rattknappen: åpne, eller lukk hvis den alt er åpen. */
    fun toggle(m: PhoneCard.Mode) { if (isOpen && mode == m) close() else show(m) }

    override fun onOpening() { card.show(mode, openAt); behind.visibility = if (card.full) GONE else VISIBLE; size() }
    override fun onClosing() { card.disarm(); card.active = false }
    override fun onProgress(p: Float) { behind.alpha = p }
}

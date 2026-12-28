package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.View

/** Meldinger, og favoritter/siste samtaler, som et kort midt på skjermen. Skjermen bak blir bare mørkere. */
@SuppressLint("ViewConstructor")
class PhonePanel(ctx: Context, blurTarget: View) : GlassOverlay(ctx, blurTarget, dimOnly = true, shade = if (PhoneSkin.on(ctx)) 0 else SoftPanel.DIM) {
    private val card = PhoneCard(ctx) { close() }
    override val body: View get() = card
    private var mode = PhoneCard.Mode.CALLS

    /** Mørkt felt bak kortet, større enn kortet og tonet ut mot skjermen (samme stil som dørvarselet). */
    private val behind: View = if (PhoneSkin.on(ctx)) PhoneBehind(ctx, card) else SoftPanel.behindPhone(ctx, card)
    override val coversAll get() = card.full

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
        val h = card.tall()
        val lp = card.layoutParams
        if (lp.width != w || lp.height != h) { lp.width = w; lp.height = h; card.requestLayout() }
    }

    /** [conv] = samtalen som skal stå åpen (fra meldingskortet). */
    fun show(m: PhoneCard.Mode, conv: String? = null) { mode = m; openAt = conv; if (isOpen) onOpening() else open() }
    private var openAt: String? = null
    /** Det som vises, eller null når den er lukket. */
    val showing: PhoneCard.Mode? get() = if (isOpen) card.mode else null

    /** Simuleringen: kontaktene med [t9] tastet. */
    fun contacts(t9: String) { show(PhoneCard.Mode.CALLS); card.demoContacts(t9) }

    override fun onOpening() {
        card.show(mode, openAt); size()
        (behind as? PhoneBehind)?.open() ?: run { behind.visibility = if (card.full) GONE else VISIBLE }
    }
    override fun onClosed() { (behind as? PhoneBehind)?.closed() }
    override fun onClosing() { card.disarm(); card.active = false }
    override fun onProgress(p: Float) {
        behind.alpha = p
        // Pilboksen ligger under vinduet, og skjules helt så ingenting stikker fram ved siden av
        if (behind is PhoneBehind) HomeSpots.hideArrow(p)
    }
}

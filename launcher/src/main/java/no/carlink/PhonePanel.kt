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

    init { addView(card, LayoutParams(0, LayoutParams.WRAP_CONTENT, Gravity.CENTER)) }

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

    fun show(m: PhoneCard.Mode) { mode = m; if (isOpen) onOpening() else open() }

    /** Rattknappen: åpne, eller lukk hvis den alt er åpen. */
    fun toggle(m: PhoneCard.Mode) { if (isOpen && mode == m) close() else show(m) }

    override fun onOpening() { card.show(mode); size() }
    override fun onClosing() { card.active = false }
}

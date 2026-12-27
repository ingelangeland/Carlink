package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout

/*
 * Hjemmeskjermen i Classic med den nye menyen: det som vokser under musa, som i Showroom. Knappen selv står stille og tegnes ikke på nytt. Den ligger
 * på flater som ikke klipper, så da ville hele skjermen blitt tegnet. Bare delene inni forstørres, og de klippes til plassen sin.
 */

/** Klokka og favorittene. [put] forstørrer delene, og får hvor langt veksten er kommet (0–1). */
@SuppressLint("ViewConstructor")
class StillRow(ctx: Context, put: (StillRow, Float) -> Unit) : LinearLayout(ctx), Hover.Target {
    private val growth = Growth(this) { put(this, it) }
    init { clipToPadding = false }
    override var under by growth::under
    override fun setPressed(p: Boolean) { val was = isPressed; super.setPressed(p); if (was != p) growth.wake() }
    override fun onHoverChanged(h: Boolean) { super.onHoverChanged(h); growth.hovered(h) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); growth.attached() }
    override fun onDetachedFromWindow() { growth.detached(); super.onDetachedFromWindow() }
    override fun onWindowVisibilityChanged(v: Int) { super.onWindowVisibilityChanged(v); if (v != VISIBLE) Hover.gone(this) }
}

/** Trykkflaten til spill/pause. Bildet av knappen ligger under, og er det som vokser. */
@SuppressLint("ViewConstructor")
class StillTap(ctx: Context, put: (Float) -> Unit) : View(ctx), Hover.Target {
    private val growth = Growth(this, put = put)
    override var under by growth::under
    override fun setPressed(p: Boolean) { val was = isPressed; super.setPressed(p); if (was != p) growth.wake() }
    override fun onHoverChanged(h: Boolean) { super.onHoverChanged(h); growth.hovered(h) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); growth.attached() }
    override fun onDetachedFromWindow() { growth.detached(); super.onDetachedFromWindow() }
    override fun onWindowVisibilityChanged(v: Int) { super.onWindowVisibilityChanged(v); if (v != VISIBLE) Hover.gone(this) }
}

/** Forrige og neste: ikonet har plass til å vokse inni knappen. */
@SuppressLint("ViewConstructor", "AppCompatCustomView")
class StillIcon(ctx: Context) : ImageView(ctx), Hover.Target {
    private val growth = Growth(this, 0.25f)
    override var under by growth::under
    /**
     * Android husker ikonet i den største størrelsen det er tegnet i, og krymper det siden. Det som vokser er derfor et ikon for seg, så det som
     * står i ro alltid er like skarpt som før.
     */
    private val large by lazy { drawable?.constantState?.newDrawable(resources)?.mutate() }
    override fun onDraw(c: Canvas) {
        val big = (if (growth.hot > 0f) large else null) ?: return super.onDraw(c)
        growth.draw(c) { c.translate(paddingLeft.toFloat(), paddingTop.toFloat()); c.concat(imageMatrix); big.bounds = drawable.bounds; big.draw(c) }
    }
    override fun setPressed(p: Boolean) { val was = isPressed; super.setPressed(p); if (was != p) growth.wake() }
    override fun onHoverChanged(h: Boolean) { super.onHoverChanged(h); growth.hovered(h) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); growth.attached() }
    override fun onDetachedFromWindow() { growth.detached(); super.onDetachedFromWindow() }
    override fun onWindowVisibilityChanged(v: Int) { super.onWindowVisibilityChanged(v); if (v != VISIBLE) Hover.gone(this) }
}

/**
 * Sangen og artisten i musikklinjen i Showroom. [text] vokser fra venstre og har [air] over og under seg til skyggene. Trykkflaten [tap] er bare det som
 * står i den, og står stille.
 */
@SuppressLint("ViewConstructor")
class StillText(ctx: Context, private val text: View, private val air: Int) : FrameLayout(ctx) {
    val tap = StillTap(ctx) { hot -> text.pivotX = 0f; text.pivotY = text.height / 2f; text.scaleX = 1 + 0.05f * hot; text.scaleY = text.scaleX }
    init {
        addView(text, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL).apply { topMargin = -air; bottomMargin = -air })
        addView(tap, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) { super.onLayout(changed, l, t, r, b); tap.layout(text.left, text.top + air, text.right, text.bottom - air) }
}

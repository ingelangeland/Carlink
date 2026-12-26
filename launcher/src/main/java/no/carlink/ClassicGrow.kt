package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.View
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

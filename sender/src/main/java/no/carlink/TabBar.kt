package no.carlink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import kotlin.math.min

/** Fanelinja nederst. Rekkefølgen er tallene «tab» 0–3 betyr. */
enum class Tab(val label: String, val icon: Glyph) { HOME("Home", Glyph.HOME), SHARING("Sharing", Glyph.SHARE), LOGS("Logs", Glyph.LOG), SETTINGS("Settings", Glyph.TUNE) }

@SuppressLint("ViewConstructor")
class TabBar(ctx: Context, pick: (Int) -> Unit) : LinearLayout(ctx) {
    private val tabs = Tab.entries.map { t -> One(ctx, t).also { v -> v.setOnClickListener { pick(t.ordinal) }; addView(v, LayoutParams(0, MATCH, 1f)) } }
    fun select(i: Int) = tabs.forEachIndexed { k, v -> if (v.isSelected != (k == i)) v.isSelected = k == i }
    fun tint(k: Int) = tabs.forEach { it.tint(k) }

    private class One(ctx: Context, private val tab: Tab) : View(ctx) {
        private val u = Ui.density
        private val text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = Ink.narrow; textAlign = Paint.Align.CENTER; textSize = 14 * u * min(1.25f, resources.configuration.fontScale) }
        private val ink = Paint(Paint.ANTI_ALIAS_FLAG); private val spot = Paint(); private val floor = Paint()
        private var color = Accent.TURQUOISE
        init { contentDescription = tab.label; press(20 * u) }

        fun tint(k: Int) { if (k == color) return; color = k; shade(); if (isSelected) invalidate() }
        private fun top() = (height - 27 * u - 4 * u - text.textSize * 1.2f) / 2
        private fun shade() {
            if (width == 0) return
            spot.shader = Ink.oval(width / 2f, top() + 13.5f * u, 27 * u, 27 * u, intArrayOf(Ink.alpha(color, 0.32f), Ink.alpha(color, 0f)))
            floor.shader = Ink.oval(width / 2f, height - 4.5f * u, width * 0.36f, 4.5f * u, intArrayOf(Ink.WHITE, color, Ink.alpha(color, 0f)), floatArrayOf(0f, 0.22f, 1f))
        }
        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = shade()
        override fun onDraw(c: Canvas) {
            val x = width / 2f; val t = top()
            if (isSelected) { c.drawRect(x - 27 * u, t - 13.5f * u, x + 27 * u, t + 40.5f * u, spot); c.drawRect(0f, height - 9 * u, width.toFloat(), height.toFloat(), floor) }
            ink.color = if (isSelected) color else GREY; tab.icon.draw(c, x - 13.5f * u, t, 27 * u, ink)
            text.color = if (isSelected) Ink.WHITE else GREY; c.drawText(tab.label, x, t + 31 * u + text.textSize, text)
        }
        override fun setSelected(s: Boolean) { super.setSelected(s); invalidate() }
        override fun onInitializeAccessibilityNodeInfo(i: AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(i); i.className = "android.widget.TabWidget"; i.isSelected = isSelected }
    }
    private companion object { const val GREY = 0xFFA9B0BA.toInt() }
}

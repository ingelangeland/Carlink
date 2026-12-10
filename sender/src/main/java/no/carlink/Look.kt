package no.carlink

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.graphics.ColorUtils

/**
 * Samme uttrykk som på bilskjermen: uskarpt cover i bakgrunnen, og farger hentet fra det.
 * [accent] = lys farge til knapper og brytere, [dark] = mørk tone bak kortene.
 */
data class Look(val accent: Int, val dark: Int) {
    /** Tekst og ikoner oppå en flate med [accent]. */
    val onAccent get() = if (ColorUtils.calculateLuminance(accent) > 0.5) 0xFF101418.toInt() else 0xFFFFFFFF.toInt()

    companion object {
        val DEFAULT = Look(C.ACCENT, 0xFF121722.toInt())
        fun alpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a shl 24)

        /** Farger fra coveret: den mest fargerike tonen til knapper, gjennomsnittet (gjort mørkt) til bakgrunnen. */
        fun from(cover: Bitmap): Look {
            val b = runCatching { Bitmap.createScaledBitmap(if (cover.config == Bitmap.Config.HARDWARE) cover.copy(Bitmap.Config.ARGB_8888, false) else cover, 24, 24, true) }.getOrNull() ?: return DEFAULT
            var r = 0L; var g = 0L; var bl = 0L
            var best = C.ACCENT; var bestScore = -1f
            val hsv = FloatArray(3)
            for (y in 0 until 24) for (x in 0 until 24) {
                val c = b.getPixel(x, y)
                r += Color.red(c); g += Color.green(c); bl += Color.blue(c)
                Color.colorToHSV(c, hsv)
                val score = hsv[1] * (0.35f + hsv[2])
                if (score > bestScore) { bestScore = score; best = c }
            }
            val n = 24 * 24
            var accent = best or 0xFF000000.toInt()
            if (ColorUtils.calculateLuminance(accent) < 0.22) accent = ColorUtils.blendARGB(accent, Color.WHITE, 0.35f)
            var dark = Color.rgb((r / n).toInt(), (g / n).toInt(), (bl / n).toInt())
            var i = 0
            while (ColorUtils.calculateLuminance(dark) > 0.06 && i < 8) { dark = ColorUtils.blendARGB(dark, Color.BLACK, 0.3f); i++ }
            return Look(accent, dark)
        }
    }
}

/** Bakgrunnen: coveret, veldig uskarpt, med en mørk toning så teksten alltid er lett å lese. */
class LookBackground(ctx: Context) : FrameLayout(ctx) {
    private val art = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP; alpha = 0f }
    private val shade = View(ctx)

    init {
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF1B2440.toInt(), 0xFF0B0E14.toInt(), 0xFF2A1638.toInt()))
        addView(art, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(shade, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        set(null, Look.DEFAULT)
    }

    fun set(cover: Bitmap?, look: Look) {
        // Et bilde på 12 × 12 punkter strukket over hele skjermen blir mykt av seg selv
        val small = cover?.let { c -> runCatching { Bitmap.createScaledBitmap(if (c.config == Bitmap.Config.HARDWARE) c.copy(Bitmap.Config.ARGB_8888, false) else c, 12, 12, true) }.getOrNull() }
        if (small != null) { art.setImageBitmap(small); art.animate().alpha(1f).setDuration(600).start() }
        else art.animate().alpha(0f).setDuration(600).start()
        shade.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Look.alpha(look.dark, 0x99), Look.alpha(look.dark, 0xB3), Look.alpha(look.dark, 0xE6)))
    }
}

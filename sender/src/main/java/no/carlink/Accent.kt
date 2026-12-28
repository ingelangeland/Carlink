package no.carlink

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.ColorUtils

/** Fargen på spillknappen, bryterne, fanen og «Start navigation»: hentet fra coveret som spilles, som på bilskjermen. Ellers turkis. */
object Accent {
    const val TURQUOISE = 0xFF3FD9C2.toInt()

    /** Den mest fargerike tonen i coveret, lys nok til å synes på mørk bunn. Et cover uten farger gir turkis. */
    fun from(cover: Bitmap): Int {
        val b = runCatching { Bitmap.createScaledBitmap(if (cover.config == Bitmap.Config.HARDWARE) cover.copy(Bitmap.Config.ARGB_8888, false) else cover, 24, 24, true) }.getOrNull() ?: return TURQUOISE
        var best = TURQUOISE; var bestScore = 0.12f
        val hsv = FloatArray(3)
        for (y in 0 until 24) for (x in 0 until 24) {
            val c = b.getPixel(x, y)
            Color.colorToHSV(c, hsv)
            val score = hsv[1] * (0.35f + hsv[2]) * if (hsv[2] < 0.12f) 0f else 1f      // nesten svart har ingen farge å hente
            if (score > bestScore) { bestScore = score; best = c }
        }
        return bright(best)
    }

    fun bright(color: Int): Int {
        var c = color or 0xFF000000.toInt()
        for (i in 0 until 12) { if (ColorUtils.calculateLuminance(c) >= 0.30) break; c = ColorUtils.blendARGB(c, Color.WHITE, 0.15f) }
        return c
    }
}

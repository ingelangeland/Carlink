package no.carlink

import android.graphics.Color
import androidx.core.graphics.ColorUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/** Felles «stemning» for launcheren: hvilken musikk som vises, og fargene hentet fra coveret. */
object Ambient {
    /** accent = lys, mettet farge (streker, fremdrift, lydbølger). dark = mørk tone til glass og toning. */
    /** second/third = to andre farger fra coveret (til bakkene i lydbølgen); uten slike: lysere utgaver av accent. */
    data class Theme(val accent: Int, val dark: Int, val second: Int = ColorUtils.blendARGB(accent, Color.WHITE, 0.45f),
        val third: Int = ColorUtils.blendARGB(accent, Color.WHITE, 0.8f))

    /** Inntil to farger fra coveret som skiller seg tydelig fra [accent] og hverandre, de vanligste først. */
    fun others(accent: Int, found: List<Int>): List<Int> {
        val out = mutableListOf<Int>()
        for (c0 in found) {
            val c = readable(c0)
            if ((out + accent).all { far(it, c) }) out += c
            if (out.size == 2) break
        }
        return out
    }
    private fun far(a: Int, b: Int): Boolean {
        val r = Color.red(a) - Color.red(b); val g = Color.green(a) - Color.green(b); val bl = Color.blue(a) - Color.blue(b)
        return r * r + g * g + bl * bl > 60 * 60
    }

    val DEFAULT = Theme(C.ACCENT, 0xFF121722.toInt())
    val theme = MutableStateFlow(DEFAULT)
    val accent = MutableStateFlow(C.ACCENT)
    /** Fargen [accent] er på vei til. Endres én gang per cover, med en gang (musepekeren). */
    val accentTo = MutableStateFlow(C.ACCENT)

    /**
     * Hvor mye hjelp teksten øverst til høyre (fart og vær) trenger for å være lesbar, 0–1.
     * Måles fra coveret akkurat der teksten står: lys og urolig bakgrunn gir høy verdi.
     */
    val topRightNeed = MutableStateFlow(0f)

    /** Hvor lyst coveret er rundt på hjemmeskjermen (null = ikke noe cover; måles bare når noen bruker det), og i Showroom hvor mye av gulvet med logoen som vises (0–1). */
    val coverLight = MutableStateFlow<CoverLight?>(null)
    val floor = MutableStateFlow(0f)
    /** Det lille, uskarpe bildet av coveret som ligger bak på hjemmeskjermen, til telefonvinduene og kortene. null = ikke noe cover. */
    val blurred = MutableStateFlow<android.graphics.Bitmap?>(null)

    /**
     * Navigasjon som vises i kortet og i kartet: Google Maps på bilenheten hvis den navigerer
     * (uansett hvordan ruten ble startet), ellers Google Maps på telefonen.
     */
    val nav: kotlinx.coroutines.flow.Flow<Hub.NavInfo?> =
        kotlinx.coroutines.flow.combine(Hub.localNav, Hub.remoteNav) { car, phone -> car ?: phone }

    /** App-oversikten dekker skjermen: animasjoner bak (lydbølgen) kan hvile. */
    @Volatile var overlayOpen = false

    /** Musikk fra telefonen hvis den spiller, ellers musikk som spilles på skjermen selv (f.eks. Tidal i bilen). */
    val media: Flow<Pair<Hub.Media?, String>> =
        combine(Hub.connected, Hub.remoteMedia, Hub.localMedia, Hub.audioStreaming) { c, r, l, a ->
            val sound = if (a) " · AUDIO ON SCREEN" else ""
            if (Hub.useRemote(c, r, l)) r!! to "FROM PHONE · ${r.app.uppercase()}$sound"
            else l to (l?.app?.uppercase() ?: "")
        }

    /** Gjør en farge lys og mettet nok til å synes på mørk bakgrunn. */
    fun readable(color: Int): Int {
        var c = color or 0xFF000000.toInt()
        if (ColorUtils.calculateLuminance(c) < 0.22) c = ColorUtils.blendARGB(c, Color.WHITE, 0.35f)
        return c
    }

    /** Gjør en farge mørk nok til at hvit tekst alltid kan leses oppå. */
    fun deep(color: Int): Int {
        var c = color or 0xFF000000.toInt()
        var i = 0
        while (ColorUtils.calculateLuminance(c) > 0.06 && i < 8) { c = ColorUtils.blendARGB(c, Color.BLACK, 0.3f); i++ }
        return c
    }

    fun alpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a shl 24)

    fun blend(a: Theme, b: Theme, f: Float) =
        Theme(ColorUtils.blendARGB(a.accent, b.accent, f), ColorUtils.blendARGB(a.dark, b.dark, f),
            ColorUtils.blendARGB(a.second, b.second, f), ColorUtils.blendARGB(a.third, b.third, f))
}

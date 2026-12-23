package no.carlink

import android.content.Context
import android.content.res.Configuration
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Natt-signalet fra bilen og solens høyde, til den automatiske lysstyrken. */
object DayNight {
    /** Natt-signal fra bilen (Android sitt nattmodus-flagg, som skjermen setter når lyset slås på). */
    var systemNight: Boolean? = null; private set

    /** Kalles ved oppstart og når Android bytter dag/natt. */
    fun onSystem(cfg: Configuration) {
        systemNight = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    /** Husker siste posisjon, så solen kan regnes ut også uten GPS. */
    fun savePosition(ctx: Context) {
        Hub.loc.value?.let { ctx.prefs().edit().putFloat("lastLat", it.lat.toFloat()).putFloat("lastLon", it.lon.toFloat()).apply() }
    }

    /** Solens høyde over horisonten i grader (forenklet astronomisk formel, nøyaktig nok til dag/natt). */
    fun sunElevation(lat: Double, lon: Double, timeMs: Long): Double {
        val d = timeMs / 86_400_000.0 + 2440587.5 - 2451545.0
        val rad = Math.PI / 180
        val g = (357.529 + 0.98560028 * d) * rad
        val q = 280.459 + 0.98564736 * d
        val l = (q + 1.915 * sin(g) + 0.020 * sin(2 * g)) * rad
        val e = (23.439 - 0.00000036 * d) * rad
        val ra = atan2(cos(e) * sin(l), cos(l))
        val dec = asin(sin(e) * sin(l))
        val gmst = (18.697374558 + 24.06570982441908 * d) % 24
        val ha = (gmst * 15 + lon) * rad - ra
        return asin(sin(lat * rad) * sin(dec) + cos(lat * rad) * cos(dec) * cos(ha)) / rad
    }
}

package no.carlink

/**
 * Restene av den smarte magneten (Glide og Nearest), som eieren avviste i bilen 25. desember 2026. Musa bruker den ikke, og et lagret valg er av.
 * Bare det den skjulte delen av SettingsPanel trenger for å bygge; begge fjernes når valget «lys, ikke dra» ([LightMagnet]) får plassen.
 */
object MagnetPointer {
    data class Choice(val way: SmartMagnet.Way?, val strength: Int) { val on get() = way != null }
    const val WAY = "joyMagnet"
    const val STRENGTH = "joyMagnetStrength"
    const val STRENGTH_DEFAULT = 25
    const val STRENGTH_MAX = 50
    const val STRENGTH_STEP = 5
    val trial get() = false
    @Suppress("UNUSED_PARAMETER") fun inUse(way: Int, strength: Int) = Choice(null, STRENGTH_DEFAULT)
}
class SmartMagnet { enum class Way { NEAREST, NEXT } }

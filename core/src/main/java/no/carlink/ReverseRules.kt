package no.carlink

/**
 * Hva CarLink gjør når bilen er ute av revers – uten Android, testet i ReverseRulesTest på ekte tider fra bilen.
 * Kameraprogrammet (com.spd.dvr) bestemmer fortsatt når det rygges: det kommer 0,4–1,1 s etter bilens eget reverssignal (målt 6 ganger),
 * og går bilen rett i revers igjen i mellomtiden, har kameraet aldri vært borte.
 */
object ReverseRules {
    enum class After {
        /** La bildet være. */ STAY,
        /** Hjem ble trykket mens det ble rygget: CarLinks hjemmeskjerm. */ HOME,
        /** Tilbake til det som var fremme før. */ BACK
    }

    /**
     * [carInFront] bilens eget bilde vises, [homeAsked] Hjem ble trykket under ryggingen, [carBefore] bilens system sto fremme fra før,
     * [askedForCar] du ba nettopp om bilens system, [callInCar] en samtale tas i bilens system.
     */
    fun after(carInFront: Boolean, homeAsked: Boolean, carBefore: Boolean, askedForCar: Boolean, callInCar: Boolean): After = when {
        !carInFront || callInCar -> After.STAY
        homeAsked -> After.HOME
        carBefore || askedForCar -> After.STAY
        else -> After.BACK
    }

    /**
     * Sto bilens eget system fremme før ryggingen (da skal det stå etterpå også)? Ikke når CarLink nettopp ([sinceBackMs]) er bedt om å
     * komme tilbake: rygges det igjen før det rakk å vises, er det forrige ryggebilde som står der.
     */
    fun carBefore(carInFront: Boolean, justStarted: Boolean, carForMs: Long, sinceBackMs: Long): Boolean =
        carInFront && !justStarted && carForMs > 4000 && sinceBackMs > 3000
}

/** Bilens girspak og reverssignal ved siden av kameraprogrammet, til loggen: viser hvem som var sen. Bare på skjermtråden. */
class ReverseTrace {
    private var gear = 0
    private var gearAt = 0L
    private var signal: Boolean? = null
    private var signalAt = 0L

    /** Ny stilling på girspaken. Gir teksten til loggen når revers er med, ellers null. */
    fun gear(g: Int, at: Long): String? {
        if (g == gear) return null
        val from = gear; gear = g; gearAt = at
        return if (from == CarFrames.GEAR_R || g == CarFrames.GEAR_R) "gear ${CarFrames.gearName(from)} → ${CarFrames.gearName(g)}" else null
    }

    /** Bilens reverssignal. Den første meldingen etter start skrives bare når den er «på». */
    fun signal(on: Boolean, at: Long): String? {
        if (on == signal) return null
        val first = signal == null; signal = on; signalAt = at
        return if (first && !on) null else "the car's reverse signal ${if (on) "on" else "off"}"
    }

    /** Kameraprogrammet sier «ute av revers». */
    fun cameraOut(at: Long): String {
        fun ago(t: Long) = "%.1f s before".format(java.util.Locale.US, (at - t) / 1000.0)
        val g = when (gear) { 0 -> "gear not seen"; CarFrames.GEAR_R -> "gear still R"; else -> "gear ${CarFrames.gearName(gear)} ${ago(gearAt)}" }
        val s = when (signal) { null -> "car's signal not seen"; true -> "car's signal still on"; else -> "car's signal off ${ago(signalAt)}" }
        return "$g, $s"
    }
}

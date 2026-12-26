package no.carlink

/**
 * Hva CarLink gjør når bilen er ute av revers – uten Android, testet i ReverseRulesTest på ekte tider fra bilen.
 * Når det rygges og når det er slutt, avgjøres av [ReverseFlow].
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

    /** Så mange skjermpunkter øverst i ryggebildet er støy (px, målt på 1920×720). */
    const val NOISE_PX = 6

    /** Den svarte stripen over støyen: bare over ryggekameraet, bare i revers og bare på skjermen den er målt på. */
    fun coverNoise(reversing: Boolean, cameraInFront: Boolean, width: Int, height: Int): Boolean =
        reversing && cameraInFront && width == 1920 && height == 720

    /**
     * Sto bilens eget system fremme før ryggingen (da skal det stå etterpå også)? Ikke når CarLink nettopp ([sinceBackMs]) er bedt om å
     * komme tilbake: rygges det igjen før det rakk å vises, er det forrige ryggebilde som står der.
     */
    fun carBefore(carInFront: Boolean, justStarted: Boolean, carForMs: Long, sinceBackMs: Long): Boolean =
        carInFront && !justStarted && carForMs > 4000 && sinceBackMs > 3000
}

/**
 * Når ryggekameraet skal stå (PLAN 2.39). Tre kilder: kameraprogrammet (com.spd.dvr), girspaken og bilens reverssignal. Kameraprogrammet sier
 * «ute» 0,4–1,1 s etter reverssignalet, og sier trolig ikke fra på nytt om bilen er i R igjen før det. Derfor:
 *  - inn i revers: kameraprogrammet, som før
 *  - ut: når både giret er ute av R og signalet er av, og begge er sett «på» i denne ryggingen. Ellers når kameraprogrammet sier det
 *  - tilbake i R (gir eller signal) før kameraprogrammet har sagt «ute»: kameraet åpnes med en gang
 *  - kameraprogrammet sier «ute» mens giret eller signalet sier R: kameraet står
 * Uten Android og uten tider: bare rekkefølgen teller. Bare på skjermtråden.
 */
class ReverseFlow {
    enum class Do {
        NOTHING,
        /** Kameraprogrammet melder revers: det viser kameraet selv. */ BEGIN,
        /** Ute av revers, begge bilens signaler sier det: tilbake uten å vente på kameraprogrammet. */ BACK_EARLY,
        /** Ute av revers fordi kameraprogrammet sier det (eller bilen ble stille). */ BACK,
        /** I R igjen etter en tidlig retur: kameraet må åpnes av CarLink. */ REOPEN,
        /** Kameraprogrammet sier «ute», men bilen står i R: kameraet må bli stående. */ KEEP
    }

    /** Kameraet skal stå nå. */
    var active = false; private set
    /** CarLink kom tilbake før kameraprogrammet, som ennå ikke har sagt «ute». */
    var early = false; private set
    private var camera = false
    private var gear = 0
    private var signal: Boolean? = null
    private var sawR = false
    private var sawOn = false

    /** Bilen selv sier R (minst én av kildene). */
    val carSaysR get() = gear == CarFrames.GEAR_R || signal == true
    /** Kameraet står bare fordi bilen selv sier R (kameraprogrammet sier noe annet). */
    val held get() = active && !camera

    fun camera(on: Boolean): Do {
        camera = on
        if (on) {
            early = false
            if (active) return Do.NOTHING
            active = true; seen()
            return Do.BEGIN
        }
        if (early) { early = false; return Do.NOTHING }          // vi er alt tilbake: ikke et bytte til
        if (!active) return Do.NOTHING
        if (carSaysR) return Do.KEEP
        active = false
        return Do.BACK
    }

    /** Girspaken. 0 = ukjent (en stilling som kom for sent til å stole på). */
    fun gear(g: Int): Do { gear = g; return car() }

    /** Bilens reverssignal. null = ukjent. */
    fun signal(on: Boolean?): Do { signal = on; return car() }

    /** Ingen meldinger fra bilen lenger: girspaken og signalet kan ikke stoles på, og kameraprogrammet bestemmer alene. */
    fun carSilent(): Do {
        gear = 0; signal = null
        if (!held) return Do.NOTHING
        active = false
        return Do.BACK
    }

    private fun seen() { sawR = gear == CarFrames.GEAR_R; sawOn = signal == true }

    private fun car(): Do {
        if (active) {
            if (gear == CarFrames.GEAR_R) sawR = true
            if (signal == true) sawOn = true
            if (carSaysR) return Do.NOTHING
            // Kameraprogrammet har alt sagt «ute», og nå sier bilen heller ikke R lenger
            if (held) { active = false; return Do.BACK }
            if (gear == 0 || signal != false || !sawR || !sawOn) return Do.NOTHING     // mangler eller usikkert: vent på kameraprogrammet
            active = false; early = true
            return Do.BACK_EARLY
        }
        if (!early || !carSaysR) return Do.NOTHING
        early = false; active = true; seen()
        return Do.REOPEN
    }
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

    /** Hvor lenge siden giret og signalet endret seg, i ms (til loggen når CarLink ber om skjermen, og når den vises). */
    fun since(at: Long): String =
        (if (gear == 0) "gear not seen" else "${at - gearAt} ms after gear ${CarFrames.gearName(gear)}") + ", " +
            (if (signal == null) "signal not seen" else "${at - signalAt} ms after the reverse signal went ${if (signal == true) "on" else "off"}")

    /** Kameraprogrammet sier «ute av revers». */
    fun cameraOut(at: Long): String {
        fun ago(t: Long) = "%.1f s before".format(java.util.Locale.US, (at - t) / 1000.0)
        val g = when (gear) { 0 -> "gear not seen"; CarFrames.GEAR_R -> "gear still R"; else -> "gear ${CarFrames.gearName(gear)} ${ago(gearAt)}" }
        val s = when (signal) { null -> "car's signal not seen"; true -> "car's signal still on"; else -> "car's signal off ${ago(signalAt)}" }
        return "$g, $s"
    }
}

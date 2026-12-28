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

    /**
     * Står kameraet fremme, eller er det på vei? Et raskt skift kan være ute av R 0,2 s etter at kameraet ble bedt om (26. desember 16:53:59 og
     * 16:54:16), før vinduet har meldt seg: da må CarLink også be om skjermen. [sinceOpened]: ms siden kameraprogrammet eller CarLink åpnet det.
     */
    fun cameraThere(carInFront: Boolean, wasReversing: Boolean, sinceOpened: Long): Boolean = carInFront || wasReversing && sinceOpened < 1500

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
 *  - ut: med en gang giret er ute av R (eier, 26. desember 2026, PLAN 2.41), når begge er sett «på» i denne ryggingen og signalet er kjent –
 *    uten det finnes ingen sikring. Ellers når kameraprogrammet sier det
 *  - sikring mot en feil eller tapt girmelding: kan bilen være i R mens signalet er på ([overdue], [ReverseBeat]), eller går signalet av og på,
 *    vises kameraet igjen. Høyst én gang per tur ut av R. Så går CarLink tilbake når signalet er av eller giret sier ute av R en gang til
 *  - tilbake i R (gir eller signal) før kameraprogrammet har sagt «ute»: kameraet åpnes med en gang
 *  - kameraprogrammet sier «ute» mens giret eller signalet sier R: kameraet står
 * Uten Android og uten tider ([overdue] kalles utenfra): bare rekkefølgen teller. Bare på skjermtråden.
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
    /** Tilbake på girets ord mens signalet ennå sier R: [overdue] skal spørres om [RESCUE_MS]. */
    var watch = false; private set
    /** Giret har sagt «ute av R» to ganger etter hverandre. Bilen sender giret på nytt når bremsen endrer seg: da er den første bekreftet. */
    var sure = false; private set
    /** Sikringen er brukt siden giret sist sa R. */
    private var rescued = false
    /** Kameraet står fordi sikringen hentet det: da trengs giret meldt en gang til (også uendret), eller signalet av. */
    val rescue get() = active && rescued
    /** Giret sier R, eller signalet gjør det før giret er sett (CarLink startet i R). Til Meny-knappen, også når ryggingen ikke er meldt. */
    val inR get() = gear == CarFrames.GEAR_R || gear == 0 && signal == true

    /** Bilen selv sier R (minst én av kildene). */
    val carSaysR get() = gear == CarFrames.GEAR_R || signal == true
    /** Kameraet står bare fordi bilen selv sier R (kameraprogrammet sier noe annet). */
    val held get() = active && !camera

    fun camera(on: Boolean): Do {
        camera = on
        if (on) {
            early = false; watch = false
            if (active) return Do.NOTHING
            active = true; rescued = false; seen()
            return Do.BEGIN
        }
        if (early) { early = false; return Do.NOTHING }          // vi er alt tilbake: ikke et bytte til
        if (!active) return Do.NOTHING
        if (carSaysR) return Do.KEEP
        active = false
        return Do.BACK
    }

    /** Girspaken. 0 = ukjent (en stilling som kom for sent til å stole på). */
    fun gear(g: Int): Do {
        gear = g
        if (g == CarFrames.GEAR_R) rescued = false
        else if (g != 0 && rescue) return back()                  // ute av R, meldt for andre gang
        else if (g != 0 && !active && watch) sure = true
        return car(false)
    }

    /** Bilens reverssignal. null = ukjent. */
    fun signal(on: Boolean?): Do {
        val turnedOn = on == true && signal != true
        signal = on
        return car(turnedOn)
    }

    /**
     * Minst [RESCUE_MS] er gått siden CarLink kom tilbake på girets ord, og signalet er fortsatt på. Det kan henge (inntil 4,8 s): med foten på
     * bremsen ([brake] true) venter vi til [LONGEST_MS]. Slippes den, sender bilen giret på nytt – R henter kameraet, noe annet er [sure].
     */
    fun overdue(brake: Boolean?, since: Long): Do =
        if (!active && watch && signal == true && !sure && (brake != true || since >= LONGEST_MS)) reopen(true) else Do.NOTHING

    /** [ReverseSteering] sier at bilen sender som i R. Gjelder også når giret er [sure], da med strengere krav: en ny R-melding kan ha falt bort siden. */
    fun beats(): Do = if (!active && watch && signal == true) reopen(true) else Do.NOTHING

    /** Ingen meldinger fra bilen lenger: girspaken og signalet kan ikke stoles på, og kameraprogrammet bestemmer alene. */
    fun carSilent(): Do {
        gear = 0; signal = null; watch = false
        if (!held) return Do.NOTHING
        active = false
        return Do.BACK
    }

    private fun seen() { sawR = gear == CarFrames.GEAR_R; sawOn = signal == true }

    /** Tilbake til CarLink. Har kameraprogrammet ikke sagt «ute» ennå, er vi tidlig ute. */
    private fun back(): Do {
        active = false; early = camera; watch = signal == true && !rescued; sure = false
        return if (early) Do.BACK_EARLY else Do.BACK
    }

    private fun reopen(byRescue: Boolean): Do {
        early = false; watch = false; active = true; rescued = byRescue; seen()
        return Do.REOPEN
    }

    /** [turnedOn]: signalet gikk nettopp på. Er det bare fortsatt på etter turen tilbake, er det etterslep (0,2–1,1 s), ikke revers. */
    private fun car(turnedOn: Boolean): Do {
        if (active) {
            if (gear == CarFrames.GEAR_R) sawR = true
            if (signal == true) sawOn = true
            if (gear == CarFrames.GEAR_R) return Do.NOTHING
            if (rescued) return if (signal == false || held && !carSaysR) back() else Do.NOTHING
            if (gear != 0 && signal != null && sawR && sawOn) return back()
            // Mangler eller usikkert: kameraprogrammet bestemmer, men har det alt sagt «ute», venter vi bare på bilen
            return if (held && !carSaysR) back() else Do.NOTHING
        }
        if (watch && signal != true) { watch = false; if (!early) return Do.NOTHING }
        if (!early && !watch) return Do.NOTHING
        if (gear == CarFrames.GEAR_R) return reopen(false)
        return if (turnedOn && !rescued) reopen(true) else Do.NOTHING
    }

    companion object {
        /** Signalet går vanligvis av 0,2–1,5 s etter giret. */
        const val RESCUE_MS = 1500L
        /** Signalet har hengt inntil 4,8 s med bilen i P (27. desember 2026 11:49:34). Mer enn 8 s er ukjent: da er kameraet tryggest. */
        const val LONGEST_MS = 8000L
        /** Så ofte spørres [overdue] etter [RESCUE_MS]. */
        const val AGAIN_MS = 500L
    }
}

/**
 * Er bilen i R selv om giret sier noe annet? I R sender den rattvinkelen minst hvert 2,14 s, også når rattet står stille; ellers bare når rattet
 * flyttes og hvert 17. s. Etter turen ut av R kom det høyst to til, innen 0,44 s, og siden ingen rekke (45 av 45 skift, også når signalet hang).
 */
class ReverseBeat {
    private var leftAt = 0L
    private var from = -1L
    private var last = -1L
    fun left(now: Long) { leftAt = now; from = -1L }
    /** En melding om rattvinkelen. true når det er en rekke av dem: minst [SPAN_MS] uten opphold. */
    fun beat(now: Long): Boolean {
        if (now - leftAt < SETTLE_MS) return false
        if (from < 0 || now - last > GAP_MS) from = now
        last = now
        return now - from >= SPAN_MS
    }
    companion object {
        const val SETTLE_MS = 500L
        const val GAP_MS = 2300L
        const val SPAN_MS = 1000L
    }
}

/**
 * Rattmeldingene, delt etter hvor sikkert giret er (PLAN 2.79). Dreies rattet, sender bilen vinkelen også i D: 28. desember 2026 22:24:20 kom kameraet derfor
 * igjen i D. Bare i R gjentas samme vinkel tett når rattet står stille. Er giret [ReverseFlow.sure] på at bilen er ute av R, teller derfor bare meldinger med
 * uendret vinkel, regnet fra siste gang giret sa det ([confirmed]). Målt i opptakene: 0 av 104 tidsvinduer i D, mot 71 med alle meldinger.
 */
class ReverseSteering {
    private class Run {
        private val beat = ReverseBeat()
        private var last = 0L
        private var leftAt = 0L
        /** Så mange meldinger rekken består av nå. */
        var n = 0; private set
        fun left(now: Long) { beat.left(now); leftAt = now; n = 0 }
        fun beat(now: Long): Boolean {
            if (now - leftAt >= ReverseBeat.SETTLE_MS) { n = if (n == 0 || now - last > ReverseBeat.GAP_MS) 1 else n + 1; last = now }
            return beat.beat(now)
        }
    }
    private val all = Run()
    private val still = Run()

    /** CarLink er tilbake, ute av R. */
    fun left(now: Long) { all.left(now); still.left(now) }
    /** Giret sier ute av R en gang til. Står bilen i R igjen etter dette, begynner rekken der. */
    fun confirmed(now: Long) = still.left(now)
    /** En melding om rattvinkelen. [same]: samme vinkel som i forrige melding. true: bilen sender som i R. */
    fun message(now: Long, same: Boolean, sure: Boolean): Boolean {
        val a = all.beat(now); val s = same && still.beat(now)
        return if (sure) s else a
    }
    /** Til loggen: hva det bygget på. */
    fun why(sure: Boolean): String = "the steering messages the car sends in R: " +
        if (sure) "${still.n} with the same angle, the gear was confirmed" else "${all.n}, ${still.n} of them with the same angle"
}

/**
 * Er ryggekameraet framme når CarLink selv har åpnet det ([ReverseFlow.Do.REOPEN] og KEEP)? Vanligvis sier en vindushendelse det. Men Android samler
 * hendelser som kommer tett (joymouse.xml, 200 ms) og gir bare den siste: 27. desember 2026 23:39:22 kom aldri den om kameraet fram, CarLink trodde
 * at kartsiden sto der, og bilens bilde ble stående 1,6 s etter R. Kontrollen 0,5 s etter åpningen ([found]) gjelder derfor like mye. Åpnet
 * kameraprogrammet det selv, ses det etter [UNSEEN_MS] etter at ryggingen begynte, bare når hendelsen uteble ([missing]). Bare på skjermtråden.
 */
class CameraSeen {
    private var opened = false
    private var up = false
    private var reported = false
    /** Ny rygging der kameraprogrammet åpner kameraet, eller ferdig med å rygge: bare hendelsene teller. */
    fun forget() { opened = false; up = false; reported = false }
    /** Hendelsen om bilens vindu kom. */
    fun reported() { reported = true; found() }
    /** Kom den aldri i denne ryggingen? [current]: den siste hendelsen gjaldt bilens vindu (det sto der fra før). */
    fun missing(current: Boolean): Boolean = !reported && !current
    /** Sett øverst i en vanlig rygging uten at hendelsen kom: fra nå gjelder det samme som når CarLink åpnet det. */
    fun foundUnseen() { opened = true; up = true }
    /** CarLink åpner kameraet nå. */
    fun opened() { opened = true; up = false }
    /** Noe annet meldte et vindu. true: det kan ligge under kameraet, så se etter hva som er øverst – til da regnes kameraet som framme. */
    fun other(): Boolean = opened && up
    /** Kameraet er sett øverst, ved en hendelse eller i kontrollen. true første gang i denne åpningen. */
    fun found(): Boolean = (opened && !up).also { if (opened) up = true }
    /** Noe annet er øverst. */
    fun covered() { up = false }
    /** [reported]: siste hendelse gjaldt bilens vindu. */
    fun inFront(reported: Boolean): Boolean = reported || opened && up

    companion object {
        /** Hendelsen kommer 0,37–0,57 s etter reverssignalet i vanlige turer (27. desember 2026). */
        const val UNSEEN_MS = 800L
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
        val lag = if (!on && gear != 0 && gear != CarFrames.GEAR_R) ", ${at - gearAt} ms after gear ${CarFrames.gearName(gear)}" else ""
        return if (first && !on) null else "the car's reverse signal ${if (on) "on" else "off"}$lag"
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

/**
 * Den svarte flaten mellom ryggekameraet og CarLink (eier, 26. desember 2026, PLAN 2.41): når den får vises, og når den må bort. Kalles fra
 * flere tråder: lesetråden sier R direkte, så flaten er borte selv om skjermtråden er opptatt med å tegne CarLink.
 */
class ReverseBlack {
    enum class State { OFF, READY, BLACK, FADING }
    @get:Synchronized var state = State.OFF; private set
    private var inR = false
    private var shownAt = 0L

    /** Bilen sier R. Gir true når flaten dekker noe nå og må bort straks. */
    @Synchronized fun reverse(): Boolean { inR = true; return away() }
    /** Siste ord fra bilen er «ute av R». */
    @Synchronized fun out() { inR = false }
    /** Vinduet er laget, usynlig. */
    @Synchronized fun ready() { if (state == State.OFF) state = State.READY }
    /** CarLink ber om skjermen nå. false: ikke klar, eller R er alt meldt igjen. */
    @Synchronized fun show(now: Long): Boolean {
        if (state != State.READY || inR) return false
        state = State.BLACK; shownAt = now
        return true
    }
    /** CarLink er tegnet: ton bort. */
    @Synchronized fun drawn(): Boolean { if (state != State.BLACK) return false; state = State.FADING; return true }
    /** Tidsgrensen, uansett hva som ellers skjer. */
    @Synchronized fun expired(now: Long): Boolean = now - shownAt >= MAX_MS && away()
    /** Bort nå. Gir true når den dekket noe. */
    @Synchronized fun away(): Boolean { if (!covers) return false; state = State.OFF; return true }
    /** Vinduet er tatt ned uten å ha vært i bruk. */
    @Synchronized fun dropped() { state = State.OFF }
    private val covers get() = state == State.BLACK || state == State.FADING

    companion object {
        const val MAX_MS = 1000L
        const val FADE_MS = 200L
    }
}

/**
 * Den svarte flaten på vei INN i revers (eier, 26. desember 2026): dekker glimtet av fabrikkens hjemmeskjerm og bilens system til ryggekameraet er
 * framme. Bare mens bilen holdes på bremsen, og aldri lenger enn [LIMIT_MS]. Lesetråden sier fra om bremsen, giret og signalet direkte ([car]),
 * så flaten kan tas bort selv om skjermtråden er opptatt.
 */
class CameraBlack {
    @get:Synchronized var black = false; private set
    private var shownAt = 0L
    private var brakeOn: Boolean? = null
    private var brakeAt = 0L
    private var signal: Boolean? = null
    private var gear = 0
    /** Signalet gikk fra av til på, og er ikke brukt ennå. */
    private var onAt = -1L
    /** Forrige gang meldte kameraet seg aldri: ingen ny flate før det er sett, eller [PAUSE_MS] er gått. */
    private var missedAt = -1L

    /**
     * En melding fra bilen (lesetråden). [gear] 0, [on] null, [brake] null = står ikke i meldingen. [late]: for gammel til å stole på.
     * Gir grunnen når flaten dekker noe nå og må bort straks, ellers null.
     */
    @Synchronized fun car(gear: Int, on: Boolean?, brake: Boolean?, late: Boolean, now: Long): String? {
        if (brake != null) { brakeOn = if (late) null else brake; brakeAt = now }
        if (on != null) {
            onAt = if (on && signal == false && !late) now else if (!on) -1L else onAt
            signal = if (late) null else on
        }
        if (gear != 0) this.gear = gear
        val why = when {
            brake != null && brakeOn != true -> "the brake being released"
            gear != 0 && gear != CarFrames.GEAR_R -> "the gear not being in R"
            on == false -> "the reverse signal going off"
            else -> return null
        }
        return if (away()) why else null
    }

    /** Til loggen. */
    @Synchronized fun brake(now: Long): String = when {
        brakeOn == null -> "unknown"
        now - brakeAt > BRAKE_MS -> "too old (${(now - brakeAt) / 1000} s)"
        else -> "${if (brakeOn == true) "on" else "off"} (${now - brakeAt} ms old)"
    }

    /**
     * Skjermtråden: vis flaten nå? [opening]: CarLink åpner kameraet selv i dette øyeblikket. Ellers må signalet nettopp ha gått på: er skjermtråden
     * sen, er kameraet snart framme uansett.
     */
    @Synchronized fun show(opening: Boolean, now: Long): Boolean {
        val fresh = onAt >= 0 && now - onAt <= FRESH_MS
        if (!opening) onAt = -1L
        if (black || !opening && !fresh) return false
        if (gear != CarFrames.GEAR_R && signal != true) return false      // bilen er alt ute av R igjen: skjermtråden var sen
        if (brakeOn != true || now - brakeAt > BRAKE_MS) return false
        if (missedAt >= 0 && now - missedAt < PAUSE_MS) return false
        black = true; shownAt = now
        return true
    }

    /** Bilens vindu er meldt. Gir true når flaten skal bort om [SETTLE_MS]. */
    @Synchronized fun camera(): Boolean { missedAt = -1L; return black }
    /** Tidsgrensen, uansett hva som ellers skjer. */
    @Synchronized fun expired(now: Long): Boolean {
        if (!black || now - shownAt < LIMIT_MS) return false
        black = false; missedAt = now
        return true
    }
    /** Bort nå. Gir true når den dekket noe. */
    @Synchronized fun away(): Boolean = black.also { black = false }

    companion object {
        /** Flaten tas ned da: det siste bildet er borte før 0,8 s, som er grensen eieren har fått. */
        const val LIMIT_MS = 750L
        /** Bilens oppstartsbilde toner bort 4–56 ms etter at vinduet er meldt (33 av 36 åpninger 22.–26. desember 2026). */
        const val SETTLE_MS = 40L
        /** 51 sendes ved hver endring og gjentas hvert 17. sekund (lengst 17,05 s av 481): eldre enn dette mangler det en melding. */
        const val BRAKE_MS = 18_000L
        const val FRESH_MS = 150L
        const val PAUSE_MS = 5000L
    }
}

/**
 * Vaktens siste ord om revers (StartGuard). Vakten lever nå videre mens bilen er av: slås bilen av i R, og kameraprogrammet aldri sier «ute», må ordet glemmes.
 * Ellers regnes bilen som i R ved neste start, og neste ekte R blir borte.
 */
class GuardReverse {
    var on = false; private set
    private var at = 0L
    /** Kameraprogrammet sier inn i eller ut av revers. true = skal meldes videre. «Ute» meldes alltid: vakten kan ha startet mens bilen alt sto i R. */
    fun say(value: Boolean, now: Long): Boolean {
        at = now
        if (value && on) return false
        on = value
        return true
    }
    /** Bilen ble slått av senest [offAt]. Meldingen kan komme sent: en R etter det er en ny bilstart og beholdes. true = ordet ble glemt. */
    fun carOff(offAt: Long): Boolean {
        if (!on || at > offAt) return false
        on = false
        return true
    }
}

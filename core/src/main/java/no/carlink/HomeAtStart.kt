package no.carlink

/**
 * Lå bilskjermens egne innstillinger, Google Maps eller en annen vanlig app foran da bilen ble slått på? Da skal CarLink hentes fram, én gang
 * (PLAN 2.23 og 2.26 d). Hva CarLink da viser, er bestemt da bilen ble slått av ([AtStart]).
 * Uten Android, testet i HomeAtStartTest på bilstarten 23. desember 2026.
 *
 * En bilstart er første vindu på tent skjerm etter at bilen var av ([carOff]). Vinduet må være der straks: åpnes innstillingene senere,
 * er det eieren som gjorde det. Skjermen kan tennes uten at bilen er på (natt til 12. desember 03:43), så [signal] må også komme:
 * den første ferske meldingen fra bilen etter starten. Alt kalles på skjermtråden, tidene er elapsedRealtime.
 */
class HomeAtStart(private val screenSettings: String = SETTINGS) {
    enum class Seen { /** Ingen bilstart, eller ikke avgjort ennå. */ NOTHING, /** Tent, men appen er ikke kjent ennå: se én gang til om [LOOK_MS]. */ LOOK_AGAIN, SETTINGS, /** En vanlig app lå foran, f.eks. Google Maps, som skjermen selv kan starte. */ APP, /** CarLink eller bilens egne bilder lå foran. */ OTHER }

    /** Bilen har vært av, og ingen start er sett siden. */
    var carWasOff = false; private set
    /** Noe annet lå først foran. Skjermen starter Google Maps selv 0,1 s etter CarLink (22. desember 2026 12:46:08): se etter det til [FRONT_MS]. */
    var watching = false; private set
    /** Appen CarLink skal hentes fram over. */
    var over: String = screenSettings; private set
    /** Innstillingene eller en app lå foran: venter på bilens første melding. Leses også fra lesetråden. */
    @Volatile var waiting = false; private set
    /** Når starten ble sett. */
    var startAt = 0L; private set
    private var litAt = NEVER

    fun carOff() { carWasOff = true; waiting = false; watching = false; litAt = NEVER }

    /**
     * Skjermen ble mørk. Det alene betyr ikke at bilen er av (skjermen kan slukkes under kjøring). Men ble den tent uten at bilen
     * meldte seg, var det ingen bilstart: da gjelder neste gang den tennes.
     */
    fun dark() { litAt = NEVER; watching = false; if (waiting) { waiting = false; carWasOff = true } }

    /**
     * Appen [pkg] ligger foran (se [under]), null = ikke kjent.
     * [ordinary]: en vanlig app ([ordinary]). Gir SETTINGS eller APP høyst én gang per bilstart, LOOK_AGAIN høyst én gang hver gang skjermen tennes.
     */
    fun seen(pkg: String?, lit: Boolean, now: Long, ordinary: Boolean = false): Seen {
        if (watching) {
            if (now - litAt > FRONT_MS) watching = false
            else if (lit && pkg == MAPS) { watching = false; return replace(pkg, Seen.APP) }
            return Seen.NOTHING
        }
        if (!carWasOff) return Seen.NOTHING
        if (!lit) { litAt = NEVER; return Seen.NOTHING }
        val first = litAt == NEVER
        if (first) litAt = now
        // Låseskjerm, statuslinje, skjermsparer og CarLinks egne lag kan melde seg før appen som ligger der
        if (!known(pkg)) return if (first) Seen.LOOK_AGAIN else Seen.NOTHING
        carWasOff = false; startAt = litAt
        if (now - litAt > FRONT_MS) return Seen.NOTHING
        if (pkg == screenSettings) return replace(pkg, Seen.SETTINGS)
        if (ordinary) { watching = pkg != MAPS; return replace(pkg!!, Seen.APP) }     // Maps kan komme over den også
        watching = true
        return Seen.OTHER
    }
    private fun replace(pkg: String, what: Seen): Seen { over = pkg; waiting = true; return what }

    /** Fersk melding fra bilen: den er på. true = hent hjemmeskjermen nå, hvis [leave] ikke sier noe annet. Bare én gang per start. */
    fun signal(now: Long): Boolean {
        if (!waiting) return false
        waiting = false
        return now - startAt <= SIGNAL_MS
    }

    /** Hvorfor skjermen skal være i fred, eller null. [front] er appen som ligger foran akkurat nå, null = ikke kjent. Rygging er ikke med: der ventes det (Reversing.whenNot).
     *  [music]: spilleren CarLink selv har åpnet for å få i gang musikken. Bare den får stå, ikke noe som har lagt seg over den. */
    fun leave(front: String?, lit: Boolean, parked: Boolean, call: Boolean, carPicture: Boolean, askedForCar: Boolean, allowed: Boolean, usedAt: Long, music: String? = null): String? = when {
        !allowed -> "turned off in the settings"
        parked || !lit -> "the car is off"
        front == null -> "not known which app is in front"
        front != over -> "$front is in front now"
        music != null && front == music -> "CarLink itself opened it to start the music"
        call -> "a call is going on"
        carPicture -> "the car's start picture is showing"
        askedForCar -> "the car's own system was asked for"
        usedAt > 0 && usedAt >= startAt - USED_BEFORE_MS -> "the joystick or a button was used"
        else -> null
    }

    /** Hva nå, etter bilens første melding? [why]: grunnen når skjermen skal være i fred. */
    class Answer(val what: What, val why: String? = null)
    enum class What { SHOW, WAIT, LEAVE }

    /**
     * Som [leave], men en ukjent app er aldri en grunn til å gi opp: 27. desember 18:18:14 visste ikke Android hva som lå foran mens Google Maps startet,
     * CarLink ga opp for godt, og Maps ble stående uten musikk og telefon. [front]: appen Android sier ligger foran, [last]: den siste som meldte et vindu,
     * [waited]: ms siden bilens melding.
     */
    fun decide(front: String?, last: String?, waited: Long, leave: (String?) -> String?): Answer {
        val app = if (known(front)) front else if (front == null && waited >= LAST_MS && known(last)) last else null
        val why = leave(app)
        if (why == null) return Answer(What.SHOW)
        val other = if (app == null) leave(over) else why           // gjelder noe annet uansett hvilken app det er?
        return if (other != null) Answer(What.LEAVE, other) else if (waited < UNKNOWN_MS) Answer(What.WAIT) else Answer(What.LEAVE, why)
    }

    companion object {
        /** Fortsatt ukjent: spør igjen så ofte, stol på det siste vinduet etter [LAST_MS], og slutt etter [UNKNOWN_MS]. */
        const val AGAIN_MS = 300L
        const val LAST_MS = 1_500L
        const val UNKNOWN_MS = 10_000L

        /**
         * CarLinks prosess starter: skal CarLink be om skjermen selv, uten å vente på noe? [pending]: bilen har vært av, og starten er ikke avgjort.
         * [lit]: skjermen er tent. [asked]: Android har alt bedt om hjemskjermen. Mens bilen er av, starter lytteren prosessen på mørk skjerm uten det.
         */
        fun showAtProcessStart(pending: Boolean, lit: Boolean, asked: Boolean, allowed: Boolean) = pending && lit && asked && allowed

        /** Bilskjermens egne innstillinger. */
        const val SETTINGS = "com.spd.spdsettings"
        private val ANDROID = setOf("com.android.phone", "com.android.server.telecom", "com.android.packageinstaller", "com.google.android.packageinstaller")
        private const val MAPS = "com.google.android.apps.maps"
        /** En vanlig app: ikke bilskjermens egne (com.spd.*), ikke CarLink, ikke en annen hjemmeskjerm ([homes]) eller Android selv. */
        fun ordinary(pkg: String?, carlink: String, homes: Set<String>): Boolean = known(pkg) && !pkg!!.startsWith("com.spd.") && !pkg.startsWith(carlink) &&
            pkg !in homes && pkg != "android" && pkg !in ANDROID && "inputmethod" !in pkg
        /**
         * Et vindu fra [pkg] meldte seg: hvilken app ligger foran? CarLinks egne lag (pekeren, varsler) ligger oppå alt og sier det ikke
         * selv ([ownLayer]): da gjelder [top], appen under, eller null når Android ikke vet det ennå.
         */
        fun under(pkg: String, ownLayer: Boolean, top: String?): String? = if (ownLayer) top else pkg

        /** En app som ligger foran – ikke ukjent, statuslinja/låseskjermen eller skjermspareren. */
        fun known(pkg: String?) = pkg != null && pkg != SYSTEM_UI && pkg != SCREEN_SAVER

        private const val SCREEN_SAVER = "com.spd.screen.saver"
        private const val SYSTEM_UI = "com.android.systemui"
        private const val NEVER = -1L
        /** Appen som lå der, viser seg 2,2 s etter at skjermen våkner (23. desember). */
        const val FRONT_MS = 10_000L
        const val LOOK_MS = 4_000L
        /** Bilen sender flere meldinger i sekundet når den er på. */
        const val SIGNAL_MS = 30_000L
        /** Trykk like før vinduet meldte seg, regnes også. */
        const val USED_BEFORE_MS = 3_000L
    }
}

/**
 * Bilskjermen starter Google Maps selv idet bilen slås på (27. desember 2026 17:19:00.219), og eieren så vanlig Maps i 5,6 s. Vakten (StartGuard) stopper den
 * starten før den vises, fra bilen er slått av til [AFTER_MS] etter at bilstarten er avgjort. Ellers slipper alt igjennom.
 */
class MapsAtStart {
    @Volatile private var on = false
    @Volatile private var until = Long.MIN_VALUE
    fun pending(value: Boolean, now: Long) { if (on && !value) until = now + AFTER_MS; on = value }

    /**
     * [app]: appen som startes. [plain]: vanlig oppstart av appen (MAIN + LAUNCHER). [named]: appen er også satt som pakke, slik bilskjermen gjør det.
     * Hjelperen for kartfeltet gjør ikke det. [byUser]: CarLink starter den selv. Steder, ruter og varsler er aldri [plain].
     */
    fun stops(app: String?, plain: Boolean, named: Boolean, byUser: Boolean, now: Long): Boolean =
        (on || now < until) && app == "com.google.android.apps.maps" && plain && named && !byUser

    companion object {
        const val AFTER_MS = 10_000L
        /** Slapp Maps likevel fram: se etter den tidlig, ikke først etter [HomeAtStart.LOOK_MS]. */
        val EARLY_LOOKS_MS = longArrayOf(300, 600, 1000, 1500, 2200, 3000)
    }
}

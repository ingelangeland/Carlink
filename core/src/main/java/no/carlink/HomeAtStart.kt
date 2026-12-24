package no.carlink

/**
 * Lå bilskjermens egne innstillinger foran da bilen ble slått på? Da skal CarLinks hjemmeskjerm hentes fram, én gang (PLAN 2.23).
 * Uten Android, testet i HomeAtStartTest på bilstarten 23. desember 2026.
 *
 * En bilstart er første vindu på tent skjerm etter at bilen var av ([carOff]). Vinduet må være der straks: åpnes innstillingene senere,
 * er det eieren som gjorde det. Skjermen kan tennes uten at bilen er på (natt til 12. desember 03:43), så [signal] må også komme:
 * den første ferske meldingen fra bilen etter starten. Alt kalles på skjermtråden, tidene er elapsedRealtime.
 */
class HomeAtStart(private val screenSettings: String = SETTINGS) {
    enum class Seen { /** Ingen bilstart, eller ikke avgjort ennå. */ NOTHING, SETTINGS, /** En annen app lå foran. */ OTHER }

    /** Bilen har vært av, og ingen start er sett siden. */
    var carWasOff = false; private set
    /** Innstillingene lå foran: venter på bilens første melding. Leses også fra lesetråden. */
    @Volatile var waiting = false; private set
    /** Når starten ble sett. */
    var startAt = 0L; private set
    private var litAt = NEVER

    fun carOff() { carWasOff = true; waiting = false; litAt = NEVER }

    /** Vinduet [pkg] er fremme (aldri skjermspareren). Gir SETTINGS eller OTHER høyst én gang per bilstart. */
    fun seen(pkg: String, lit: Boolean, now: Long): Seen {
        if (!carWasOff) return Seen.NOTHING
        if (!lit) { litAt = NEVER; return Seen.NOTHING }
        if (litAt == NEVER) litAt = now
        if (pkg == SYSTEM_UI) return Seen.NOTHING           // låseskjerm og statuslinje kommer før appen som ligger der
        carWasOff = false; startAt = litAt
        if (now - litAt > FRONT_MS) return Seen.NOTHING
        if (pkg != screenSettings) return Seen.OTHER
        waiting = true
        return Seen.SETTINGS
    }

    /** Fersk melding fra bilen: den er på. true = hent hjemmeskjermen nå, hvis [leave] ikke sier noe annet. Bare én gang per start. */
    fun signal(now: Long): Boolean {
        if (!waiting) return false
        waiting = false
        return now - startAt <= SIGNAL_MS
    }

    /** Hvorfor skjermen skal være i fred, eller null. Rygging er ikke med: der ventes det (Reversing.whenNot). */
    fun leave(front: String?, lit: Boolean, parked: Boolean, call: Boolean, carPicture: Boolean, askedForCar: Boolean, allowed: Boolean, usedAt: Long): String? = when {
        !allowed -> "turned off in the settings"
        parked || !lit -> "the car is off"
        front != screenSettings -> "${front ?: "something else"} is in front now"
        call -> "a call is going on"
        carPicture -> "the car's start picture is showing"
        askedForCar -> "the car's own system was asked for"
        usedAt > 0 && usedAt >= startAt - USED_BEFORE_MS -> "the joystick or a button was used"
        else -> null
    }

    companion object {
        /** Bilskjermens egne innstillinger. */
        const val SETTINGS = "com.spd.spdsettings"
        private const val SYSTEM_UI = "com.android.systemui"
        private const val NEVER = -1L
        /** Appen som lå der, viser seg 2,2 s etter at skjermen våkner (23. desember). */
        const val FRONT_MS = 10_000L
        /** Bilen sender flere meldinger i sekundet når den er på. */
        const val SIGNAL_MS = 30_000L
        /** Trykk like før vinduet meldte seg, regnes også. */
        const val USED_BEFORE_MS = 3_000L
    }
}

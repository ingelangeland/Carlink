package no.carlink

/**
 * Regler for å få musa tilbake når Android ikke kobler den til, uten Android – testet i MouseRulesTest.
 *
 * Stoppes CarLink akkurat idet Android kobler til musetjenesten, blir en død kobling liggende, og Android prøver aldri den tjenesten
 * igjen før skjermen startes på nytt (mus-økta 23. desember 2026, gjenskapt på Android 9). Av og på, ny installasjon og omstart av appen
 * hjelper ikke. Den samme musa under et annet tjenestenavn ([BACKUP]) kobles til med en gang.
 */
object MouseRules {
    const val MAIN = "no.carlink.launcher/no.carlink.JoyMouseService"
    const val BACKUP = "no.carlink.launcher/no.carlink.BackupMouse"

    /**
     * Androids liste over tjenester som er på, der CarLinks egne linjer er byttet ut med [want] (null = ingen). Andres linjer beholdes
     * i samme rekkefølge. Gir null hvis lista har tegn som ikke hører hjemme der – da røres den ikke.
     */
    fun list(current: String?, want: String?): String? {
        val others = current.orEmpty().takeIf { it != "null" }.orEmpty().split(':').map { it.trim() }.filter { it.isNotEmpty() && it != MAIN && it != BACKUP }
        if (others.any { !NAME.matches(it) }) return null
        return (others + listOfNotNull(want)).joinToString(":")
    }
    private val NAME = Regex("[A-Za-z0-9_.$]+/[A-Za-z0-9_.$]+")

    enum class Step { PUT_BACK, OFF_ON, SWITCH, GIVE_UP }

    /** Et steg, og når det tas (ms våken tid etter at CarLink begynte å se etter musa). */
    data class Stage(val step: Step, val atMs: Long)

    /**
     * Første steg er som før 1.14: 1,5 s. Neste kommer først etter 10 s: i 91 starter 12.–22. desember kom musa senest 5 s våken tid
     * etter start (3,0 s etter at den ble satt på), unntatt én der skjermen selv sto fast (22. desember 00:25, 74 s).
     * [backup]: den vanlige er alt funnet låst siden skjermen startet – da brukes reserven med en gang.
     */
    fun stages(backup: Boolean): List<Stage> =
        if (backup) listOf(Stage(Step.PUT_BACK, 1_500), Stage(Step.OFF_ON, 10_000), Stage(Step.GIVE_UP, 20_000))
        else listOf(Stage(Step.PUT_BACK, 1_500), Stage(Step.OFF_ON, 10_000), Stage(Step.SWITCH, 20_000), Stage(Step.GIVE_UP, 32_000))

    /** Den vanlige er låst til skjermen startes på nytt: gjelder bare samme oppstart ([boot] = Androids teller, -1 = ukjent). */
    fun lockedNow(lockedBoot: Int, boot: Int): Boolean = boot >= 0 && lockedBoot == boot

    /** Er bilen av (skjermen mørk, eller skjermspareren fremme)? Da prøves ingenting; det sjekkes sjeldnere og sjeldnere. */
    fun carOff(interactive: Boolean, front: String?): Boolean = !interactive || front?.contains("com.spd.screen.saver") == true
    /** Bilen er slått på igjen (skjermen lyser): så lenge til neste steg. Hvileskjermen er borte ~3 s etter (bilen 22. desember 12:50:27–30). */
    const val CAR_ON_MS = 5_000L
    fun waitMs(postponed: Int): Long = when { postponed <= 1 -> 10_000L; postponed <= 3 -> 30_000L; else -> 60_000L }
}

/**
 * Går det et løp for å få musa tilbake, og kan det startes et nytt? CarLink lever ofte videre når bilen slås av (natt til 23. desember:
 * 14 t 27 min), så «ga opp» må ikke vare til neste start av appen: hver gang bilen slås på, gis ett nytt løp – ikke flere.
 */
class MouseRun {
    var busy = false; private set
    var gaveUp = false; private set
    /** Venter løpet fordi bilen er av (eller root ikke svarte)? */
    var waiting = false

    fun begin(): Boolean { if (busy || gaveUp) return false; busy = true; waiting = false; return true }
    fun end(gaveUp: Boolean) { busy = false; waiting = false; this.gaveUp = gaveUp }
    fun connected() { gaveUp = false }

    enum class CarOn { NOTHING, SOONER, NEW_RUN }
    fun carOn(): CarOn = when {
        busy -> if (waiting) CarOn.SOONER else CarOn.NOTHING     // teller den alt ned, fortsetter den bare
        gaveUp -> { gaveUp = false; CarOn.NEW_RUN }
        else -> CarOn.NOTHING
    }
}

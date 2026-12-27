package no.carlink

import java.util.Locale

/**
 * «Noe er feil» (PLAN 2.13): to raske trykk på Legg på, uten samtale, lagrer tidspunktet og åpner et vindu med ferdige valg.
 * Reglene, valgene og logglinjene står her, uten Android, så de kan testes. Vinduet er MarkWindow i launcher.
 */
object MarkRules {
    /** Lengste avstand mellom to trykk som regnes som «to raske». Startverdi – riktig tall finnes i bilen (linjene «hang-up pair»). */
    const val DOUBLE_MS = 600L
    /** Avstander under dette skrives i loggen, også når vinduet ikke åpnes. */
    const val PAIR_LOG_MS = 2000L
    /** Et tredje, utilsiktet trykk rett etter at vinduet åpnet, skal ikke lukke det. */
    const val IGNORE_MS = 500L
    /** Vinduet lukker seg selv etter så lang tid uten trykk eller musebevegelse. */
    const val IDLE_MS = 12_000L
    const val CONFIRM_MS = 1500L

    /** Vinduet er åpent og Legg på trykkes: skal det lukkes? Begge tidene er tatt når trykket kom fra bilen. */
    fun hangUpCloses(openedBy: Long, at: Long) = at - openedBy >= IGNORE_MS

    val limits = listOf(30, 40, 50, 60, 70, 80, 90, 100, 110)

    // Valgene i steg 2
    private val ELSE = MarkOption("Something else", MarkIcon.DOTS)
    private fun options(vararg o: Pair<String, MarkIcon>) = o.map { MarkOption(it.first, it.second) } + ELSE

    /** Den ene listen over funksjoner og valg. Rekkefølgen er plassen på skjermen (4 × 2) og skal ikke skifte. */
    val functions = listOf(
        MarkFunction("speed", "Speed sign", 0, 0xFFFF8F87.toInt(), MarkIcon.SPEED,
            limits.map { MarkOption(it.toString(), null) } + MarkOption("Other", MarkIcon.DOTS), title = "What is the right limit?"),
        MarkFunction("music", "Music", 0xFFA81A66.toInt(), 0xFFFF8FC4.toInt(), MarkIcon.MUSIC,
            options("Didn’t start" to MarkIcon.PLAY, "Stopped" to MarkIcon.PAUSE, "Skip failed" to MarkIcon.NEXT, "Wrong cover" to MarkIcon.COVER)),
        MarkFunction("mouse", "Mouse", 0xFF2691F0.toInt(), 0xFF7CC0FF.toInt(), MarkIcon.MOUSE,
            options("No response" to MarkIcon.NONE, "Slow" to MarkIcon.CLOCK, "Missed button" to MarkIcon.MISS, "Menu / Home" to MarkIcon.HOME)),
        MarkFunction("link", "Connection", 0xFF0A6C7E.toInt(), 0xFF5FD6EA.toInt(), MarkIcon.LINK,
            options("No phone" to MarkIcon.NONE, "Took too long" to MarkIcon.CLOCK, "Dropped out" to MarkIcon.DROP, "No internet" to MarkIcon.GLOBE)),
        MarkFunction("phone", "Phone", 0xFF14661A.toInt(), 0xFF7FDC92.toInt(), MarkIcon.PHONE,
            options("No message" to MarkIcon.SMS, "Late message" to MarkIcon.CLOCK, "No call window" to MarkIcon.WINDOW, "Call sound" to MarkIcon.SOUND)),
        MarkFunction("nav", "Navigation", 0xFFCB7A16.toInt(), 0xFFFFB859.toInt(), MarkIcon.NAV,
            options("No arrow" to MarkIcon.NO_TURN, "Wrong arrow" to MarkIcon.TURN, "Wrong position" to MarkIcon.PIN, "Map stuck" to MarkIcon.STUCK)),
        MarkFunction("screen", "Screen", 0xFF5A22E6.toInt(), 0xFFB9A3FF.toInt(), MarkIcon.SCREEN,
            options("Too dark" to MarkIcon.MOON, "Too bright" to MarkIcon.SUN, "Froze" to MarkIcon.STUCK, "Wrong app" to MarkIcon.JUMP)),
        MarkFunction("other", "Other", 0xFF858A92.toInt(), 0xFFC9CED6.toInt(), MarkIcon.OTHER,
            options("Slow start" to MarkIcon.STUCK, "Wrong clock" to MarkIcon.CLOCK, "Door warning" to MarkIcon.DOOR, "Camera" to MarkIcon.CAMERA)),
    )
}

enum class MarkIcon {
    SPEED, MUSIC, MOUSE, LINK, PHONE, NAV, SCREEN, OTHER, SMS, PLAY, PAUSE, NEXT, HOME, DOTS, COVER, NONE, CLOCK, MISS, DROP, GLOBE,
    WINDOW, SOUND, TURN, NO_TURN, PIN, STUCK, MOON, SUN, JUMP, DOOR, CAMERA, CHECK
}

/** Ett ferdig valg. Uten ikon = en fartsgrense, som tegnes som skilt. */
data class MarkOption(val text: String, val icon: MarkIcon?)

/** [disc] = fargen på den runde skiven, [color] = tittelen og tidslinjen i steg 2. */
data class MarkFunction(val id: String, val name: String, val disc: Int, val color: Int, val icon: MarkIcon,
    val options: List<MarkOption>, val title: String = name)

/** Avstanden mellom trykkene på Legg på. Tidene er tatt når trykket kom fra bilen, ikke når skjermen rakk å behandle det. */
class HangUpPairs {
    data class Press(/** Avstand til forrige trykk, bare når den er under 2 s. */ val gapMs: Long?, val double: Boolean)

    private var last: Long? = null

    /**
     * Et trykk som fikk virke. To raske brukes opp: et tredje trykk begynner på nytt. Like etter en samtale ([justAfterCall]) teller det
     * ikke, for da legger man gjerne på flere ganger.
     */
    fun press(at: Long, justAfterCall: Boolean = false): Press {
        if (justAfterCall) { last = null; return Press(null, false) }
        val gap = last?.let { at - it }?.takeIf { it in 0 until MarkRules.PAIR_LOG_MS }
        val double = gap != null && gap <= MarkRules.DOUBLE_MS
        last = if (double) null else at
        return Press(gap, double)
    }

    /** Et trykk som ble stoppet (samtale, rygging, bil av) – eller som lukket vinduet – er ikke det første av to. */
    fun forget() { last = null }
}

/**
 * Hva et trykk på Legg på gjør uten samtale (eier, 25. desember: telefonmenyen kom fram et øyeblikk før «Noe er feil»). Åpningen venter litt, så
 * to raske trykk rekker å bli to trykk (standard: «Noe er feil»). Alt annet virker med en gang.
 */
object HangUpMenu {
    /** Raske par i bilen: 119–222 ms. */
    const val WAIT_MS = 250L

    enum class Do { NOTHING, TWO, TOGGLE, OPEN_LATER }

    /** [stopped] = samtale, ringing, rett etter, rygging eller bil av. [afterCall] = bilen meldte nettopp at samtalen var slutt. */
    fun next(stopped: Boolean, double: Boolean, menuOpen: Boolean, afterCall: Boolean) = when {
        stopped -> Do.NOTHING
        double -> Do.TWO
        menuOpen || afterCall -> Do.TOGGLE
        else -> Do.OPEN_LATER
    }

    /** Hvor lenge det er igjen å vente når trykket kom fra bilen ved [at]: sto skjermen fast, er tiden kanskje alt gått. */
    fun left(at: Long, now: Long) = (WAIT_MS - (now - at)).coerceIn(0, WAIT_MS)

    /** Ventetiden er ute: skal menyen fortsatt åpnes? Ikke når det har begynt å ringe, eller når noe annet alt har åpnet den. */
    fun stillOpens(stopped: Boolean, menuOpen: Boolean, markOpen: Boolean) = !stopped && !menuOpen && !markOpen
}

/** Slik var det da det andre trykket kom. Musikken er bare app, spiller/ikke og hvor langt – aldri tittel eller artist. */
data class MarkFacts(
    val clock: String, val at: Long, val showing: String?, val limit: Int?, val sure: Boolean, val connected: Boolean,
    val loc: Hub.Loc?, val locAt: Long, val musicApp: String?, val musicPlaying: Boolean, val musicPos: Long,
) {
    /** «14:32:07», til skjermen. */
    val time get() = clock.substringBefore('.')
}

/** Ett merke, fra de to trykkene til et valg er gjort eller vinduet er borte. Gir logglinjene; hver avslutning skrives bare én gang. */
class MarkSession(val facts: MarkFacts, gapMs: Long, private val how: String = "gap $gapMs ms") {
    enum class End(val text: String) {
        ITSELF("by itself"), CLOSE("Close"), HANG_UP("hang up"), BACK("Back"), HOME("Home"), REVERSING("reversing"), CALL("call"),
        DOOR("door"), CAR_OFF("car off"), STOPPED("CarLink stopped"), FAILED("the window could not be shown")
    }

    var function: MarkFunction? = null; private set
    var option: MarkOption? = null; private set
    var ended = false; private set

    fun pick(f: MarkFunction) { if (!ended) function = f }

    /** Tilbake fra steg 2 til steg 1. Gir false i steg 1 (da skal vinduet lukkes). */
    fun back(): Boolean { if (ended || function == null) return false; function = null; return true }

    /** Første linje, skrevet med en gang, før noe er valgt. Posisjonen står ikke her, bare hvor gammel den var. */
    fun first(): String = facts.run {
        val sign = if (limit == null) "sign unknown" else "sign $limit (${if (sure) "sure" else "not sure"})"
        val speed = loc?.let { "${Math.round(it.speed * 3.6f)} km/h" } ?: "speed unknown"
        val age = when { loc == null -> "no position"; locAt < 0 || at < locAt -> "position age unknown"; else -> "position ${sec(at - locAt)} s old" }
        "something is wrong at $clock · showing ${showing ?: "?"} · $sign · $speed · phone ${if (connected) "connected" else "not connected"}, $age · $how"
    }

    /** Et valg er gjort: linjen til loggen. Stedet (slik det var ved trykket) skrives bare for fartsskiltet. */
    fun choose(o: MarkOption, now: Long): String? {
        val f = function ?: return null
        if (ended) return null
        ended = true; option = o
        val more = when (f.id) {
            "speed" -> " · " + (facts.loc?.let { l ->
                "position %.6f, %.6f%s, ±%d m".format(Locale.US, l.lat, l.lon, if (l.hasBearing) ", heading ${Math.round(l.bearing)}°" else "", Math.round(l.accuracy))
            } ?: "no position")
            "music" -> facts.musicApp?.let { " · $it ${if (facts.musicPlaying) "playing" else "not playing"} at ${facts.musicPos / 1000} s" } ?: " · no music app"
            else -> ""
        }
        return "${facts.clock} ${f.id} → ${o.text} (chosen after ${sec(now - facts.at)} s)$more"
    }

    /** Lukket uten valg. Tiden er alt lagret; gir null når merket alt er avsluttet. */
    fun end(why: End): String? {
        if (ended) return null
        ended = true
        val how = if (why == End.ITSELF) "closed by itself" else if (why == End.FAILED) why.text else "closed: ${why.text}"
        return "${facts.clock} ${function?.let { "${it.id} → " } ?: ""}not chosen ($how)"
    }

    /** Linje 2 i bekreftelsen. */
    fun summary(): String = function?.let { f -> f.name + (option?.let { " · ${it.text}" } ?: "") } ?: "Not chosen"

    private fun sec(ms: Long) = "%.1f".format(Locale.US, ms / 1000.0)
}

/** De siste hendelsene fra musa og knappene, bare i minnet. Skrives i loggen når noe meldes som feil, ellers aldri. */
class RecentEvents(private val size: Int = 20) {
    private val at = LongArray(size)
    private val what = arrayOfNulls<String>(size)
    private var next = 0

    fun add(now: Long, text: String) { at[next] = now; what[next] = text; next = (next + 1) % size }

    /** Eldst først: «4.2 s before: Menu | 1.0 s before: …», eller null når det ikke har skjedd noe. */
    fun text(now: Long): String? = (0 until size).map { (next + it) % size }.filter { what[it] != null && at[it] <= now }
        .sortedBy { at[it] }   // et klikk kan komme inn litt etter en knapp som ble trykket senere
        .joinToString(" | ") { "%.1f s before: %s".format(Locale.US, (now - at[it]) / 1000.0, what[it]) }.ifEmpty { null }
}

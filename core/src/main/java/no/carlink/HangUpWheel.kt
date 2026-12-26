package no.carlink

/**
 * Legg på-knappen på rattet utenom samtale (PLAN 2.45): ett trykk (telefonmenyen, fast), to trykk og hold inne (valgt av eieren).
 * All tolkning av det bilen sender (21 02 05 XX) er her, så den kan rettes på ett sted.
 *
 * IKKE BEKREFTET (27. desember 2026): hva bilen sender mens knappen holdes. De 20 trykkene i opptakene er alle 1 og så 0, høyst 254 ms.
 * Derfor utføres hold først når knappen slippes, og bare når slippet kom. Er hold ikke valgt, er et trykk nøyaktig som før.
 * Bare på skjermtråden; tidene er tatt da meldingen kom fra bilen.
 */
class HangUpWheel(private val host: Host) {
    interface Host {
        fun now(): Long
        /** Har to trykk og hold en funksjon? */
        fun twoSet(): Boolean
        fun holdSet(): Boolean
        /** Samtale, ringing, rett etter, rygging eller bil av: knappen gjør bare det bilen alltid har gjort. */
        fun stopped(): Boolean
        /** Bilen meldte nettopp at samtalen var slutt. */
        fun afterCall(at: Long): Boolean
        fun menuOpen(): Boolean
        fun markOpen(): Boolean
        /** Et trykk mens «Noe er feil» er åpent. */
        fun closeMark(at: Long)
        fun phoneOn(): Boolean
        fun toggleMenu()
        /** Kall [menuTimer] om [ms]. */
        fun menuIn(ms: Long)
        fun cancelMenu()
        /** Kall [limitTimer] om [ms]. */
        fun limitIn(ms: Long)
        fun cancelLimit()
        fun two(f: MarkFacts, gapMs: Long)
        fun hold(f: MarkFacts, heldMs: Long)
        fun log(text: String)
    }

    companion object {
        /** Samme tid som for Meny og Hjem uten eget signal. */
        const val HOLD_MS = 650L
        /** Så lenge ventes det på slippet. Så lenge er også et nytt «1» uten slipp det samme trykket, regnet fra forrige melding. */
        const val LIMIT_MS = 3000L
        private const val RAW_MAX = 12
    }

    private val pairs = HangUpPairs()
    private var facts: MarkFacts? = null
    private var down = false
    private var downAt = 0L
    private var downCar: Long? = null
    private var lastAt = 0L
    /** Var hold valgt da knappen ble trykket ned? */
    private var holdOn = false
    /** Hvorfor dette trykket ikke kan bli et hold. */
    private var noHold: String? = null
    /** De 250 ms er gått mens knappen fortsatt er nede: menyen åpnes ved slipp. */
    private var menuDue = false
    private val raw = ArrayList<String>()
    private var rawMore = 0
    private var strays = 0

    /** Én melding fra bilen. [value]: 1 = ned, 0 = sluppet, annet er ikke sett ennå. [carAt] = bilens egen tid for meldingen, om den er kjent. */
    fun message(value: Int, f: MarkFacts?, at: Long, carAt: Long?) {
        val same = down && at - lastAt in 0..LIMIT_MS
        if (value == 1 && f != null) {
            if (!same) begin(f, at, carAt)
            note(value, at)
            if (!same || !holdOn) press(f)
            return
        }
        if (!down) {
            if (strays++ < 40) host.log("hang-up: raw $value without a press")
            return
        }
        note(value, at)
        if (value == 0) release(at, carAt)       // 2 (som Hjem sender) og ukjente verdier: knappen er fortsatt nede
    }

    private fun begin(f: MarkFacts, at: Long, carAt: Long?) {
        if (down) host.log("hang-up: no release came (${rawText()}) – thrown away, this is a new press")
        down = true; facts = f; downAt = at; downCar = carAt
        holdOn = host.holdSet(); noHold = null; menuDue = false
        raw.clear(); rawMore = 0
        host.cancelLimit(); host.limitIn(LIMIT_MS)
    }

    private fun note(value: Int, at: Long) {
        lastAt = at
        if (raw.size < RAW_MAX || value == 0) raw += "$value at ${at - downAt}" else rawMore++
    }

    private fun rawText() = "raw " + raw.joinToString() + " ms" + if (rawMore > 0) ", $rawMore more" else ""

    private fun press(f: MarkFacts) {
        if (host.markOpen()) {
            host.closeMark(f.at); pairs.forget(); noHold = "the press was for «What is wrong?»"
            host.log("hang-up: press while «What is wrong?» is open"); return
        }
        host.cancelMenu()
        if (host.stopped()) {
            pairs.forget(); noHold = "call, reversing or car off"
            host.log("hang-up: press left to the car (call, reversing or car off)"); return
        }
        val after = host.afterCall(f.at)
        if (after) noHold = "right after a call"
        val p = pairs.press(f.at, justAfterCall = after)
        p.gapMs?.let { host.log("hang-up pair: $it ms") }
        val open = host.menuOpen()
        when (HangUpMenu.next(false, p.double && host.twoSet(), open, after)) {
            HangUpMenu.Do.TWO -> { noHold = "it was two presses"; host.log("hang-up: two presses"); host.two(f, p.gapMs ?: 0) }
            HangUpMenu.Do.TOGGLE -> { host.log("hang-up: one press, at once"); host.toggleMenu() }
            HangUpMenu.Do.OPEN_LATER -> { host.log("hang-up: one press"); if (host.phoneOn()) host.menuIn(HangUpMenu.left(f.at, host.now())) }
            HangUpMenu.Do.NOTHING -> Unit
        }
    }

    /** Ventetiden for ett trykk er ute. */
    fun menuTimer() { if (holdOn && down) menuDue = true else openMenu() }

    private fun openMenu() { if (HangUpMenu.stillOpens(host.stopped(), host.menuOpen(), host.markOpen())) host.toggleMenu() }

    /**
     * Hvor lenge knappen var nede. Den korteste av de to klokkene teller for hold: kom slippet sent fram (opptil 0,7 s godtas), er bilens tid
     * riktig, og ble klokken stilt imens, er CarLinks tid riktig. Et vanlig trykk blir derfor aldri et hold.
     */
    private fun release(at: Long, carAt: Long?) {
        down = false; host.cancelLimit()
        val here = at - downAt
        val car = downCar?.let { d -> carAt?.minus(d) }
        val held = minOf(here, car ?: here)
        val told = "hang-up: released after $here ms" + (car?.let { ", by the car's log $it ms" } ?: "") + " (${rawText()})"
        val f = facts; facts = null
        if (!holdOn || f == null) { host.log(told); return }
        val why = noHold
        when {
            maxOf(here, car ?: here) > LIMIT_MS -> { host.cancelMenu(); host.log("$told – thrown away, over ${LIMIT_MS / 1000} s") }
            held < HOLD_MS -> { host.log(told); if (menuDue) openMenu() }
            why != null -> host.log("$told – hold thrown away: $why")
            host.stopped() -> { host.cancelMenu(); host.log("$told – hold thrown away: call, reversing or car off") }
            else -> { host.cancelMenu(); pairs.forget(); host.log("$told – hold"); host.hold(f, held) }
        }
        menuDue = false
    }

    /** Ingen slipp innen [LIMIT_MS]. Ingenting utføres; bare loggen. */
    fun limitTimer() { if (down) host.log("hang-up: no release after ${LIMIT_MS / 1000} s (${rawText()}) – nothing more is done") }

    /** Det rygges, eller bilen ble slått av: ingenting fra trykket henger igjen. */
    fun forget() { pairs.forget(); menuDue = false; noHold = "reversing or car off" }

    /** Hjem eller Meny ble trykket: det siste du ba om gjelder. */
    fun otherButton() { host.cancelMenu(); menuDue = false; noHold = "another button was pressed" }
}

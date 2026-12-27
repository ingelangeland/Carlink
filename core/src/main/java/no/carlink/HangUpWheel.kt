package no.carlink

/**
 * Legg på-knappen på rattet utenom samtale (PLAN 2.45): ett trykk (telefonmenyen, fast), to trykk og hold inne (valgt av eieren).
 * All tolkning av det bilen sender (21 02 05 XX) er her, så den kan rettes på ett sted.
 *
 * Mens knappen holdes, sender bilen ingenting: bare 1 ved trykket og 0 ved slippet (opptak 27. desember 2026, fem hold på 3,3–4,9 s; alle
 * trykk i opptakene har hatt slipp). Hold utføres derfor av seg selv [HOLD_MS] etter trykket hvis slippet ikke er kommet (eier, samme dag).
 *
 * En sen skjermtråd gjør aldri et kort trykk til hold: slippet legges i samme kø som tidtakeren da det kom, altså foran den.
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
        /** Uten hold valgt: så lenge ventes det på slippet før det står i loggen at det uteble. */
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
    /** De 250 ms er gått mens knappen fortsatt er nede: menyen åpnes ved slipp, om det ikke blir hold. */
    private var menuDue = false
    private val raw = ArrayList<String>()
    private var rawMore = 0
    private var strays = 0

    /** Én melding fra bilen. [value]: 1 = ned, 0 = sluppet, annet er ikke sett ennå. [carAt] = bilens egen tid for meldingen, om den er kjent. */
    fun message(value: Int, f: MarkFacts?, at: Long, carAt: Long?) {
        val same = down && !holdOn && at - lastAt in 0..LIMIT_MS       // bare for loggen: hver 1 er et trykk
        if (value == 1 && f != null) {
            if (!same) begin(f, at, carAt)
            note(value, at)
            press(f)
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
        host.cancelLimit()
        host.limitIn(if (holdOn) (HOLD_MS - (host.now() - at)).coerceIn(0, HOLD_MS) else LIMIT_MS)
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

    private fun release(at: Long, carAt: Long?) {
        down = false; host.cancelLimit(); facts = null
        val car = downCar?.let { d -> carAt?.minus(d) }
        host.log("hang-up: released after ${at - downAt} ms" + (car?.let { ", by the car's log $it ms" } ?: "") + " (${rawText()})")
        if (menuDue) { menuDue = false; openMenu() }        // litt langt trykk, men ikke hold
    }

    /** Tidtakeren fra trykket: hold skal utføres nå, eller – uten hold valgt – slippet er uteblitt (bare loggen). */
    fun limitTimer() {
        if (!down) return
        if (!holdOn) { host.log("hang-up: no release after ${LIMIT_MS / 1000} s (${rawText()}) – nothing more is done"); return }
        val f = facts ?: return
        facts = null; menuDue = false; host.cancelMenu()     // høyst ett hold per trykk, og slippet gjør ingenting etterpå
        val now = host.now()
        val why = noHold ?: if (host.stopped()) "call, reversing or car off" else if (host.afterCall(now)) "right after a call"
            else if (host.markOpen()) "«What is wrong?» is open" else null
        if (why != null) { host.log("hang-up: hold thrown away: $why"); return }
        pairs.forget(); host.log("hang-up: hold"); host.hold(f, now - downAt)
    }

    /** Det rygges, eller bilen ble slått av: ingenting fra trykket henger igjen. */
    fun forget() { pairs.forget(); menuDue = false; noHold = "reversing or car off" }

    /** Hjem eller Meny ble trykket: det siste du ba om gjelder. */
    fun otherButton() { host.cancelMenu(); menuDue = false; noHold = "another button was pressed" }
}

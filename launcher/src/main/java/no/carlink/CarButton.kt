package no.carlink

import android.content.Context
import android.os.Handler
import android.os.SystemClock

/**
 * Meny- og Hjem-knappen ved joysticken: ett trykk, to trykk og hold – hva hver gjør, velges i Settings → Joystick → Car buttons.
 * Flyttet ut av JoyMouseService i 3.3.3 (oppdeling R2c), uendret: samme tider (450 ms for to trykk, 650 ms for hold uten eget
 * signal), samme loggtekst. Avspillingstesten på GitHub sammenligner hver reaksjon med fasiten fra før flyttingen.
 * Bare på skjermtråden.
 */
internal class CarButton(private val host: Host, val name: String, val short: MenuButton.Press, val dbl: MenuButton.Press,
                         val long: MenuButton.Press, val backOutsideHome: Boolean = false) {
    /** Det knappen trenger fra musetjenesten. */
    interface Host {
        val ctx: Context
        val main: Handler
        /** Appen som er fremme da knappen ble trykket. */
        fun front(): String?
        fun menuIsBack(pkg: String?): Boolean
        fun menuBackNow(from: String?)
        /** Husk hvor knappen ble trykket (bilens system frem og tilbake). */
        fun pressedIn(pkg: String?)
        /** Gjør det valgte (MenuButton.run). */
        fun run(v: String)
        /** Ett trykk på Hjem som bilen selv skal utføre (den gjør det ikke mens det rygges). */
        fun homeLeftToCar()
        /** Bilen står i R med ryggekameraet på skjermen (PLAN 2.42). */
        fun cameraStays(): Boolean
        /** Ligger et av CarLinks egne vinduer over? Meny lukker det også i R. */
        fun windowOpen(): Boolean
    }
    private val inReverse = MenuInReverse()
    private val main get() = host.main

    private var downAt = 0L
    /** Meny: dette trykket er Tilbake (bestemt da knappen ble trykket ned, ut fra hva som var fremme da). */
    private var asBack = false
    /** Når Meny sist var Tilbake (slippet). Et nytt trykk like etter er også Tilbake (ButtonRules.backAgain). */
    private var lastBackAt = 0L
    private var longFired = false
    private var holdSeen = false
    private var upAt = 0L
    private var heldMs = 0L
    private var fromPkg: String? = null
    private val shortRun = Runnable { upAt = 0L; fire(short, "one press") }

    private fun fire(p: MenuButton.Press, how: String) {
        val svc = host.ctx
        val v = MenuButton.get(svc, p)
        AppLog.i("joystick", "$name button: $how (held ${heldMs} ms, hold signal ${if (holdSeen) "yes" else "no"}) → ${MenuButton.label(svc, v)}")
        if (backOutsideHome && inReverse.blocks(host.cameraStays())) { AppLog.i("joystick", "$name button: pressed in reverse – the camera stays, nothing is opened"); return }
        host.pressedIn(fromPkg)
        // Hjem med ett trykk = «Home screen» og vakten stopper ikke bilens eget Hjem: bilen har allerede
        // gjort det (som før) – CarLink gjør ingenting ekstra (viktig i bilens eget system)
        if (p == MenuButton.Press.HOME_SHORT && v == "home" && !MenuButton.homeBlockWanted(svc)) { host.homeLeftToCar(); return }
        host.run(v)
    }

    fun on(state: Int) {
        val now = SystemClock.elapsedRealtime()
        when (state) {
            1 -> {
                if (backOutsideHome) inReverse.press(upAt == 0L, host.cameraStays())
                downAt = now; longFired = false; holdSeen = false; if (upAt == 0L) fromPkg = host.front()
                asBack = backOutsideHome && upAt == 0L && (ButtonRules.backAgain(lastBackAt, now) || host.menuIsBack(fromPkg))
            }
            2 -> { holdSeen = true; heldMs = if (downAt > 0) now - downAt else 0; if (!longFired) { longFired = true; main.post { fire(long, "hold") } } }
            0 -> {
                heldMs = if (downAt > 0) now - downAt else 0
                if (longFired) return
                if (downAt > 0 && heldMs > 650) { main.post { fire(long, "hold") }; return }   // holdt inne uten eget signal
                // Utenfor hjemmeskjermen: Tilbake med en gang – ingen venting på et trykk til (hold virker som før)
                if (asBack) { asBack = false; lastBackAt = now; val from = fromPkg; main.post {
                    if (host.cameraStays() && !host.windowOpen()) AppLog.i("joystick", "$name button: pressed in reverse – the camera stays, no Back") else host.menuBackNow(from)
                }; return }
                if (upAt > 0 && now - upAt < 450) {
                    main.removeCallbacks(shortRun); upAt = 0L
                    main.post { fire(dbl, "two presses") }
                } else if (MenuButton.get(host.ctx, dbl) == "none") {
                    main.post(shortRun)                                       // ingen dobbelt: ingen venting
                } else {
                    upAt = now
                    main.postDelayed(shortRun, 450)
                }
            }
        }
    }
}

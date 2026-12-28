package no.carlink

import java.util.Locale

/**
 * Hvem som gir posisjon til Google Maps, bilprogrammet og de andre appene på skjermen: telefonen eller skjermens egen GPS (PLAN 2.70 del 2).
 * Android 9 slår av den egne GPS-en når telefonens legges inn. Kommer det rett etter at den ble slått på, når stoppen aldri selve GPS-brikken, og appene får
 * begge om hverandre (3 av 23 raske bytter i bilen 22.–28. desember 2026). Derfor kommer to bytter aldri tett, og uten telefon er skjermens egen alltid inne.
 * Uten Android. Tidene er elapsedRealtime; null = har ikke skjedd (klokken er nær 0 rett etter en omstart av skjermen).
 */
class GpsHandover(private val os: Os, private val clock: () -> Long, private val say: (String) -> Unit = {}) {
    interface Os {
        /** Ta bort telefonens GPS, så skjermens egen er inne. false = det var ingen å ta bort. Alt annet som går galt, kastes. */
        fun free(): Boolean
        /** Legg inn telefonens GPS i stedet for skjermens egen. */
        fun take()
        /** Android sier at CarLink ikke er valgt som app for simulert posisjon. */
        fun denied()
        fun failed(e: Exception)
    }

    private var ours = false
    /** Skjermens egen har vært inne siden da. null = ikke vellykket ennå: prøves igjen. */
    private var ownSince: Long? = null
    private var lastAt: Long? = null
    private var steadySince = 0L
    private var retryAt: Long? = null
    private var deniedBefore = false

    /** CarLink har startet: en stoppet CarLink kan ha latt telefonens GPS ligge igjen, og da står skjermen uten GPS. Også når innstillingen er av. */
    @Synchronized fun start(wanted: Boolean) { if (!ours && ownSince == null) look(wanted) }

    /** Telefonen har sendt en posisjon. [push] gir den videre til appene. */
    @Synchronized fun phone(wanted: Boolean, push: () -> Unit) {
        if (!wanted) { release(OFF); return }
        val now = clock()
        if (lastAt.let { it == null || now - it > STEADY_GAP_MS }) steadySince = now
        lastAt = now
        if (!ours) {
            if (retryAt.let { it != null && now < it }) return
            val own = ownSince ?: run { look(true); return }
            if (now - own < OWN_MIN_MS || now - steadySince < STEADY_MS) return
            try { os.take() } catch (e: Exception) { broken(e); return }
            ours = true
            say("$WHO the phone's – the screen's own was in use for ${sec(now - own)}")
        }
        try { push() } catch (e: Exception) { broken(e) }
    }

    /** Kalles jevnlig av noe som går likevel: uten posisjoner er det ingen annen som sier fra. */
    @Synchronized fun check(wanted: Boolean) {
        val now = clock()
        if (ours) {
            val quiet = now - (lastAt ?: now)
            if (!wanted) release(OFF) else if (quiet >= LOST_MS) release("no position from the phone for ${sec(quiet)}")
        } else if (ownSince == null && retryAt.let { it == null || now >= it }) look(wanted)
    }

    /** Telefonen er koblet fra, CarLink stopper eller bilen er slått av. */
    @Synchronized fun release(why: String) {
        lastAt = null
        if (!ours) return
        ours = false
        free(true)
        say(if (ownSince != null) "$WHO the screen's own – $why" else "$WHO the screen's own could not be let in yet – $why")
    }

    private fun look(tell: Boolean) { if (free(tell)) say("$WHO the screen's own – what was left from before is removed") }

    /** Android nektet eller feilet midt i: skjermens egen inn igjen, og ikke et nytt forsøk hvert sekund. */
    private fun broken(e: Exception) {
        val had = ours
        ours = false
        free(false)
        report(e)
        if (had) say("$WHO the screen's own – Android refused the phone's")
    }

    /** @return true hvis telefonens faktisk lå inne. [tell]: meld fra om en feil. */
    private fun free(tell: Boolean): Boolean {
        ownSince = null
        // Ett forsøk til med en gang: ved avslutning er det ikke sikkert det kommer flere
        for (last in listOf(false, true)) try {
            val removed = os.free()
            ownSince = clock()
            return removed
        } catch (e: Exception) {
            if (e is SecurityException || last) { if (tell) report(e) else wait(e); return false }
        }
        return false
    }

    private fun report(e: Exception) { wait(e); if (e is SecurityException) { deniedBefore = true; os.denied() } else os.failed(e) }

    /** Første nei: [Os.denied] ber om lov, så det kan gå bra straks. Ellers en stund. */
    private fun wait(e: Exception) { retryAt = clock() + if (e is SecurityException && !deniedBefore) OWN_MIN_MS else RETRY_MS }

    companion object {
        /**
         * Så lenge må skjermens egen ha vært inne før telefonen tar over. Målt i bilen: Android brukte høyst 0,92 s på å slå GPS-en på (35 ganger), og alle 13
         * stopp etter 3,3 s eller mer nådde brikken. 0,92 + 3,3 = 4,2 s, rundet opp. Få målinger: kommer skjermens egne posisjoner etter et bytte, skal tallet økes.
         * Lengre er ikke gratis: kommer telefonen ut av en tunnel rett etter et slipp, kan appene stå uten posisjon så lenge.
         */
        const val OWN_MIN_MS = 5_000L
        /** Så lenge uten posisjon før skjermens egen slippes inn. Telefonen sender hvert sekund; 954 av 1003 opphold i bilen var kortere. */
        const val LOST_MS = 10_000L
        /** Fersk = de kommer jevnt. Ved tilkobling sender telefonen først den siste den husker, og den kan være gammel. */
        const val STEADY_MS = 500L
        const val STEADY_GAP_MS = 5_000L
        const val RETRY_MS = 60_000L
        private const val WHO = "GPS for the other apps:"
        private const val OFF = "turned off in Settings"
        private fun sec(ms: Long) = String.format(Locale.US, "%.1f s", ms / 1000.0)
    }
}

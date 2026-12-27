package no.carlink

/**
 * Musikksiden med Google Maps ved siden av (eier, 23. desember 2026, PLAN 2.26; tegningen er musikk-knapper-6). «Map» gir mer kart, «Music» mer musikk,
 * ett steg per trykk. Uten Android, testet i MapPageRulesTest.
 */
enum class MusicView(/** Kartets bredde på en 1920 bred skjerm, helt fra venstre kant. 0 = ikke noe kart. */ val map: Int) {
    MAP(PageShape.WIDE), BIG_MAP(1256), EQUAL(952), MUSIC(0);

    val hasMap get() = map > 0
    fun moreMap(): MusicView = if (this == MAP) MAP else entries[ordinal - 1]
    fun moreMusic(): MusicView = if (this == MUSIC) MUSIC else entries[ordinal + 1]

    companion object {
        const val KEY = "musicView"
        /** Uten et lagret valg: kartet stort og musikken ved siden av. */
        fun read(saved: String?): MusicView = entries.firstOrNull { it.name == saved } ?: BIG_MAP
        /** Det som vises. Kan ikke kartet vises, er det bare musikk, som før. Valget til eieren endres ikke av det. */
        fun shown(chosen: MusicView, mapWorks: Boolean): MusicView = if (mapWorks) chosen else MUSIC
    }
}

/** Målene på siden, på 1920 × 720. Kartet og musikken går helt ut til skjermkanten (eier, 27. desember 2026, PLAN 2.64), med en stripe mellom seg. */
object PageShape {
    const val WIDE = 1920
    const val TALL = 720
    /** Stripen mellom kartet og musikken. */
    const val STRIPE = 16
    /** Så langt fra skjermkanten begynner det som står i musikken: der flaten sluttet før den gikk helt ut, så ingenting har flyttet seg. */
    const val EDGE = 16

    /** Der musikken begynner. */
    fun card(v: MusicView) = if (v.hasMap) v.map + STRIPE else 0
    /** Der innholdet i musikken begynner. */
    fun inside(v: MusicView) = if (v.hasMap) card(v) else EDGE
}

/** Hva som hører til CarLink mens Google Maps står i feltet på musikksiden. */
object MapField {
    const val MAPS = "com.google.android.apps.maps"

    /**
     * Hvilken app er framme når [pkg] melder et vindu? Maps i feltet ([inField]: feltet har Maps og siden vises) er en del av CarLinks side.
     * Før ble Maps husket som appen som sto der, og etter rygging kom vanlig Maps i hele skjermen (27. desember 2026 15:41:38).
     */
    fun front(pkg: String?, inField: Boolean, carlink: String): String? = if (inField && pkg == MAPS) carlink else pkg

    /**
     * Målet kartets skjerm opprettes med: aldri mindre enn hele skjermen, også når feltet er smalt. Android 9 lager lagene som alt tegnes i, med
     * `max(bredde, høyde) * 2` da skjermen opprettes, og endrer dem aldri (DisplayContent.mSurfaceSize). Åpnet med 952 punkter ble alt kuttet
     * ved 1904 når kartet siden fylte 1920 (27. desember 2026 23:35). Etterpå settes skjermen til feltets mål, før Maps startes.
     */
    fun createdSize(w: Int, h: Int, screenW: Int, screenH: Int): Pair<Int, Int> = maxOf(w, screenW) to maxOf(h, screenH)

    /** Så lenge har Maps tastene etter at Tilbake er sendt. */
    const val BACK_MS = 600L
    /**
     * Skal CarLinks tastevindu på kartets skjerm ha tastene nå? Bilen sender Tab og Enter ved siden av musa, og i feltet trykket de på knapper i Maps (27. desember 17:13:39).
     * Hele tiden mens kartet vises, ikke bare mens stikka rører seg: ellers kan Enter komme fram før vinduet har rukket å ta fokus.
     * [own]: CarLink skriver selv i et tekstfelt. [sinceBack]: ms siden Tilbake ble sendt til Maps.
     */
    fun holdsKeys(inField: Boolean, own: Boolean, sinceBack: Long): Boolean = inField && !own && sinceBack !in 0 until BACK_MS
}

/**
 * Hva CarLink skal vise når bilen slås på (eier, 27. desember 2026): kartvisningen som sto framme da bilen ble slått av, ellers hjemmeskjermen.
 * null = hjemmeskjermen.
 */
object AtStart {
    /** Dette står framme nå. [front]: appen, [page]: kartsidens visning når den er åpen i CarLink. Vanlig Google Maps blir «bare kart». */
    fun shown(front: String?, page: MusicView?, carlink: String): MusicView? = when (front) {
        carlink -> page?.takeIf { it.hasMap }
        MapField.MAPS -> MusicView.MAP
        else -> null
    }
    /** Skal det huskes? Ikke mens bilen er av eller starten ikke er avgjort ([pending]), og ikke mens det rygges: da er kameraet framme. */
    fun remember(front: String?, pending: Boolean, reversing: Boolean): Boolean = HomeAtStart.known(front) && !pending && !reversing
    const val HOME = "HOME"
    fun write(v: MusicView?) = v?.name ?: HOME
    fun read(s: String?): MusicView? = MusicView.entries.firstOrNull { it.name == s && it.hasMap }
}

/**
 * Et sted fra telefonen. Mens bilen er av, eller starten ikke er avgjort, åpnes ingenting: CarLink over skjermspareren ville sett ut som en bilstart.
 * Det siste stedet huskes (bare i minnet) og åpnes én gang når bilen er på. Tidene er elapsedRealtime.
 */
class PhonePlace<T : Any> {
    private var kept: T? = null
    private var at = 0L
    /** Et sted kom. Gir det tilbake når det skal åpnes nå, null = tatt vare på. */
    fun came(place: T, off: Boolean, now: Long): T? { kept = place; at = now; return due(off, now) }
    /** Bilen er på: stedet som venter, bare én gang. Eldre enn [MAX_MS] kastes. */
    fun due(off: Boolean, now: Long): T? {
        if (off) return null
        val p = kept; kept = null
        return p?.takeIf { now - at <= MAX_MS }
    }
    companion object { const val MAX_MS = 600_000L }
}

/** Alt i CarLink som åpner Google Maps, åpner kartsiden (eier, 27. desember 2026: «slippe å se den originale maps»). */
object MapDoor {
    /** Kartsiden, eller vanlig Google Maps? [supported]: skjermen kan vise Maps i et felt. [failedAgoMs]: siden kartet sist ikke kom i gang, null = aldri. */
    fun page(supported: Boolean, failedAgoMs: Long?): Boolean = supported && (failedAgoMs == null || failedAgoMs >= RETRY_MS)
    /** Hvilken visning? Et sted fra telefonen kommer i den som står framme, hvis den har kart. Ellers bare kart. */
    fun view(standing: MusicView?, link: Boolean): MusicView = if (link && standing?.hasMap == true) standing else MusicView.MAP
    /** Kom ikke kartet i gang: skal vanlig Maps åpnes? Bare når det var kartet du ba om ([asked], ikke coveret eller bilstarten), CarLink vises, og siden fortsatt er den som står framme ([current]). */
    fun normalInstead(asked: Boolean, showing: Boolean, current: Boolean): Boolean = asked && showing && current
    const val RETRY_MS = 60_000L
}

/** Bare ett felt om gangen styrer hjelperen. Et felt som er byttet ut, får ikke sende noe: 27. desember 17:07:03 stengte den gamle siden kartet til den nye. */
class FieldOwner<T : Any> {
    var now: T? = null; private set
    /** [field] tar over. Gir det forrige, som må slutte. */
    fun claim(field: T): T? { val before = now; now = field; return before?.takeIf { it !== field } }
    fun may(field: T) = now === field
    fun release(field: T) { if (now === field) now = null }
}

/**
 * Hvor lenge hjelperen (eget program med Maps' skjerm) skal leve, og hvilken side som gjelder etterpå. Alt på skjermtråden, tidene er elapsedRealtime.
 */
class MapLife {
    enum class Do { NOTHING, /** Start hjelperen, eller vis Maps igjen hvis den alt går. */ OPEN, /** Slutt: Maps legges bak, og hjelperen avsluttes. */ CLOSE }

    private var wanted = false          // siden er åpen med et kart
    private var visible = false         // CarLink vises (ikke bak kameraet eller en annen app)
    private var hiddenAt = 0L
    var running = false; private set
    private var failedAt = NEVER
    private var carOff = false

    /** Kartet kan ikke vises nå. Et nytt trykk på Map prøver igjen ([retry]). */
    val failed get() = failedAt != NEVER

    fun page(map: Boolean, now: Long): Do { wanted = map; return next(now) }
    fun visible(on: Boolean, now: Long): Do { if (visible && !on) hiddenAt = now; visible = on; return next(now) }
    fun retry() { failedAt = NEVER }
    fun failed(now: Long) { failedAt = now; running = false }
    /** Hjelperen er borte av seg selv. */
    fun ended() { running = false }

    /** Bilen slås av: slutt med en gang, og ikke start igjen før bilen er på ([carOn]). Visningen er den samme etterpå. */
    fun carOff(now: Long): Do { carOff = true; return next(now) }
    fun carOn(now: Long): Do { carOff = false; return next(now) }

    /** Skjult lenge ([HIDDEN_MS]): slutt, men ikke mens det rygges ([reversing]) – da skal ingenting flyttes bak kameraet. */
    fun tooLong(reversing: Boolean, now: Long): Do =
        if (running && !visible && !reversing && now - hiddenAt >= HIDDEN_MS) stop() else Do.NOTHING

    fun next(now: Long): Do = when {
        !wanted || carOff -> if (running) stop() else Do.NOTHING
        !visible || failed || running -> Do.NOTHING
        else -> { running = true; startedAt = now; Do.OPEN }
    }
    private fun stop(): Do { running = false; return Do.CLOSE }

    private var startedAt = 0L
    /** Hjelperen har ikke fått Maps fram i tide ([shows] = Maps står i feltet): vis musikken som før. */
    fun giveUp(shows: Boolean, now: Long): Boolean = running && visible && !shows && now - startedAt >= START_MS

    companion object {
        private const val NEVER = -1L
        const val HIDDEN_MS = 120_000L
        /** I bilen var kartet framme etter 1,1–1,4 s (25. og 27. desember 2026). */
        const val START_MS = 12_000L
    }
}

/**
 * Rett før ryggekameraet åpnes, må CarLink ha fokus igjen. Har Maps i feltet det, står CarLink på pause, og Android 9 stopper CarLink 98–137 ms etter at
 * kameraet er bedt om i stedet for når kameraet er framme (27. desember 2026 17:17:18 og 17:17:30). Da vises bakgrunnsbildet, og kameraet lages 130–170 ms senere.
 *
 * Kameraet skal aldri dekkes: fokuset flyttes bare rett etter bilens melding. Kameraprogrammet åpner kameraet tidligst 119 ms etter reverssignalet (3 målinger).
 */
object CameraFocus {
    const val MAX_AGE_MS = 50L
    /** Så lenge lar hjelperen CarLink beholde fokuset hvis kameraet ikke kommer. */
    const val HOLD_MS = 3_000L
    /** [age]: ms siden bilen sendte meldingen. Negativ = klokka er stilt imens, og alderen er ikke til å stole på. */
    fun mayMove(age: Long): Boolean = age in 0..MAX_AGE_MS

    /**
     * Kom noe over CarLink idet fokuset ble flyttet? [before] og [after]: det som ligger på hovedskjermen, øverst først. Gir det som må fram igjen, ellers null.
     */
    fun covered(before: List<Int>, after: List<Int>): Int? = after.getOrNull(1)?.takeIf { after[0] == before.firstOrNull() && it != before.getOrNull(1) }
}

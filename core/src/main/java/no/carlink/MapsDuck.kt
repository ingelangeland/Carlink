package no.carlink

/**
 * Musikken går mykt ned når Google Maps snakker, ligger jevnt mellom setningene og går mykt opp igjen (PLAN 2.72).
 * Bilskjermens egen demping slapp musikken opp 0,2–0,3 s mellom hver setning. Den er av når «Music drop ratio while Navigation» står på 100;
 * da gjør CarLink jobben. Står den lavere, demper skjermen, og CarLink lar være.
 *
 * Tre ledd: [MapsVoice] (i CarLink) ser i systemloggen når Maps tar og slipper lyden, vakten med root ([StartGuard]) har [Ducker],
 * og Android selv kjører [DuckCurve]. Kurven ender alltid på full lyd av seg selv, også om CarLink og vakten er borte.
 * Tallene er prøvd i bilen 28. desember 2026 (12 dB: «helt perfekt»).
 */
class DuckCurve private constructor(val ms: Long, atMs: LongArray, val volumes: FloatArray) {
    /** Tidspunktene fra 0 til 1, slik Android vil ha dem. */
    val times = FloatArray(atMs.size) { if (it == atMs.size - 1) 1f else atMs[it] / ms.toFloat() }

    /** Lyden (0–1) så lenge etter at kurven ble lagt på. */
    fun at(afterMs: Long): Float {
        val x = (afterMs / ms.toFloat()).coerceIn(0f, 1f)
        for (i in 1 until times.size) if (x <= times[i]) return volumes[i - 1] + (volumes[i] - volumes[i - 1]) * (x - times[i - 1]) / (times[i] - times[i - 1])
        return 1f
    }

    companion object {
        const val DOWN_MS = 300L; const val UP_MS = 500L
        /** Så lenge holdes musikken nede uten et nytt ord fra Maps. Lengste setning i loggene er 4 s. */
        const val LONGEST_MS = 15_000L
        /** 12 dB ned. */
        const val LOW = 0.2512f

        fun down(from: Float) = (DOWN_MS + LONGEST_MS).let { DuckCurve(it + UP_MS, longArrayOf(0, DOWN_MS, it, it + UP_MS), floatArrayOf(from, LOW, LOW, 1f)) }
        fun up(from: Float) = DuckCurve(UP_MS, longArrayOf(0, UP_MS), floatArrayOf(from, 1f))
    }
}

/** Avspillerne til YouTube Music. Den ekte ligger i vakten, prøvene bruker en falsk. */
interface DuckPlayers {
    /** Avspillerne som spiller nå. */
    fun playing(uid: Int): List<Int>
    /** Legg kurven på denne avspilleren, i stedet for den forrige. */
    fun shape(player: Int, curve: DuckCurve)
}

/** Regelen: ned når Maps tar lyden, opp [HOLD_MS] etter at Maps slapp den sist. Alle kall kommer fra én tråd. */
class Ducker(private val players: DuckPlayers, private val say: (String) -> Unit) {
    private var curve: DuckCurve? = null
    private var laidAt = 0L
    private var speaking = false
    private var releasedAt = 0L
    private var uid = -1
    private val has = HashSet<Int>()

    /** Er musikken nede? Bare da trengs [tick]. */
    var down = false; private set

    fun voice(on: Boolean, uid: Int, now: Long) {
        tick(now)
        if (!on) { if (speaking) { speaking = false; releasedAt = now }; return }
        speaking = true; this.uid = uid
        val held = down
        lay(DuckCurve.down(level(now)), now)      // allerede nede: samme nivå, men tiden begynner på nytt
        down = true
        say("${if (held) "HOLD" else "DOWN"} ${has.size}")
    }

    /** Slutt med en gang (CarLink sier fra at skjermen demper selv). */
    fun stop(now: Long) { tick(now); if (down) up(now) }

    fun tick(now: Long) {
        if (!down) return
        if (!speaking && now - releasedAt >= HOLD_MS) { up(now); return }
        // Kom det aldri noe slipp (Maps døde, eller loggleseren stoppet), har kurven alt gått opp selv
        if (now - laidAt >= DuckCurve.DOWN_MS + DuckCurve.LONGEST_MS) { forget(); say("ENDED"); return }
        // Ny sang midt i en setning: den nye avspilleren skal starte lavt
        val new = players.playing(uid).filter { it !in has }
        if (new.isEmpty()) return
        val c = DuckCurve.down(DuckCurve.LOW)
        for (p in new) { players.shape(p, c); has += p }
        say("NEW ${new.size}")
    }

    /** Noe feilet: glem alt. Kurven som ligger der, går opp av seg selv. */
    fun forget() { down = false; speaking = false; curve = null; has.clear() }

    private fun level(now: Long) = curve?.at(now - laidAt) ?: 1f
    private fun up(now: Long) {
        lay(DuckCurve.up(level(now)), now)
        val n = has.size
        down = false; speaking = false; has.clear()
        say("UP $n")
    }
    private fun lay(c: DuckCurve, now: Long) {
        has.clear()
        for (p in players.playing(uid)) { players.shape(p, c); has += p }
        curve = c; laidAt = now
    }

    companion object { const val HOLD_MS = 1500L }
}

/** Leser når Google Maps tar og slipper lyden, og hvor mye skjermen selv demper, av linjene i systemloggen. */
class MapsVoice {
    enum class Said { TAKES, RELEASES, SCREEN_DUCKS }

    private val clients = HashSet<String>()
    private var ratio = -1
    /** Skjermens eget forhold, sist den virkelig dempet for navigasjon (100 = ingen demping), og hva innstillingen sto på da. */
    private var seen = -1; private var seenAt = -1

    /** [line] er en linje på formen «sekunder.tusendeler …» ([SOURCES]). Gamle linjer (fra før leseren startet) teller ikke. */
    fun line(line: String, nowMs: Long, setting: Int): Said? {
        if (!wants(line)) return null
        val focus = FOCUS in line
        val at = lineMs(line) ?: return null
        if (nowMs - at !in -2000..2000) return null
        if (!focus) {
            if ("setAudioMixingRatio ratio=" in line) ratio = line.substringAfter("ratio=").trim().toIntOrNull() ?: -1
            else if ("type=0 enable=1" in line && ratio >= 0) { seen = ratio; seenAt = setting; if (ratio < 100) return Said.SCREEN_DUCKS }
            return null
        }
        val id = line.substringAfter("clientId=", "").substringBefore(' ')
        if (id.isEmpty()) return null
        if ("abandonAudioFocus()" in line) return if (clients.remove(id)) Said.RELEASES else null
        // Bare når Maps ber de andre om å dempe seg (3), ikke når den vil ha stillhet
        if ("callingPack=$MAPS " !in line || "req=3 " !in line) return null
        clients += id
        return Said.TAKES
    }

    /** Skal CarLink dempe? [setting] er skjermens «Music drop ratio» (-1 = ukjent). Det skjermen faktisk gjorde, går foran. */
    fun mine(setting: Int): Boolean = (if (seen >= 0 && seenAt == setting) seen else setting) >= 100
    /** Tallet [mine] går etter, til loggen. */
    fun ratio(setting: Int): Int = if (seen >= 0 && seenAt == setting) seen else setting

    companion object {
        const val MAPS = "com.google.android.apps.maps"
        const val SETTING = "SETTING_MIXNAVI_SCALE"
        /** Taggene som leses (alle skrives av Androids systemprosess, som spenningen). */
        val SOURCES = listOf("MediaFocusControl", "SpdService-AudioHandler")

        private const val FOCUS = "AudioFocus() from"
        /** Er linjen noe for [line]? (Billig: spørres for hver linje spenningsleseren får.) */
        fun wants(line: String) = FOCUS in line || "setAudioMix" in line

        fun lineMs(line: String): Long? {
            val t = line.trimStart().substringBefore(' '); val dot = t.indexOf('.'); if (dot < 1) return null
            return (t.substring(0, dot).toLongOrNull() ?: return null) * 1000 + (t.substring(dot + 1).padEnd(3, '0').take(3).toLongOrNull() ?: return null)
        }
    }
}

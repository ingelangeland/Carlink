package no.carlink

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Når skal et lagret område med fartsgrenser sjekkes eller hentes på nytt? (eier, 23. desember 2026: ferskere fartsgrenser)
 *
 * To små spørsmål til NVDB avgjør om noe er endret siden området ble hentet: hvor mange fartsgrenser som er endret, og hvor mange som
 * finnes. Antallet avslører dem som er fjernet; de står ikke blant de endrede. Grenser som er registrert lenge før de begynner å gjelde,
 * vises ikke som endret den dagen: derfor hentes alt uansett etter [MAX_AGE_MS].
 */
object RoadFresh {
    enum class Do { NOTHING, CHECK, FETCH }

    const val MAX_AGE_MS = 7L * 86_400_000L
    const val CHECK_EVERY_MS = 6L * 3_600_000L
    /** Endringer regnes fra litt før hentingen: databasen kan ligge etter, og skjermens klokke kan ha gått feil. */
    private const val MARGIN_MS = 86_400_000L

    /** [fetchedAt] 0 = lagret av en gammel versjon. Et tidspunkt i framtida kommer av at klokka gikk feil: hent på nytt. */
    fun next(now: Long, fetchedAt: Long, checkedAt: Long): Do = when {
        now - fetchedAt > MAX_AGE_MS || fetchedAt - now > MARGIN_MS -> Do.FETCH
        now - maxOf(fetchedAt, checkedAt) > CHECK_EVERY_MS || checkedAt - now > MARGIN_MS -> Do.CHECK
        else -> Do.NOTHING
    }

    /** Tidspunktet slik NVDB vil ha det («endret_etter»). */
    fun since(fetchedAt: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(fetchedAt - MARGIN_MS))

    /** Antallet i svaret fra «statistikk». Kaster hvis det mangler, så et rart svar aldri regnes som «ingen endring». */
    fun count(json: String): Int = JSONObject(json).getInt("antall")

    /** [had] < 0 = antallet ble ikke lagret (eldre versjon): da teller bare endringene. */
    fun changed(had: Int, exist: Int, modified: Int): Boolean = modified > 0 || (had >= 0 && exist != had)

    /** Første linje i filen: «v2 tidspunkt antall». Antallet kom i desember 2026. */
    fun head(version: String, fetchedAt: Long, count: Int) = "$version$fetchedAt $count"
    fun parseHead(version: String, head: String): Pair<Long, Int> {
        if (!head.startsWith(version)) return 0L to -1
        val f = head.removePrefix(version).trim().split(' ')
        return (f[0].toLongOrNull() ?: 0L) to (f.getOrNull(1)?.toIntOrNull() ?: -1)
    }
}

package no.carlink

/**
 * Versjonslinjer (eier, 20. desember 2026): 3.x er den nye linja, 2.x beholdes som alternativ oppdatering, så det alltid går an
 * å gå tilbake. Hver linje har sin egen utgivelse på GitHub:
 *  - «3» (standard): utgivelsen `siste`
 *  - «2» (forrige):  utgivelsen `siste-2`
 * Begge bygges i samme kjøring på GitHub og får samme byggnummer, så Android godtar byttet begge veier
 * (Android installerer aldri et lavere byggnummer oppå et høyere, men samme nummer går).
 * Ren logikk uten Android, testet i UpdateLineTest.
 */
object UpdateLine {
    const val NEW = "3"
    const val OLD = "2"
    /** Innstillingen (i appens egne innstillinger) som sier hvilken linje appen henter oppdateringer fra. */
    const val PREF = "updateLine"
    private const val ROOT = "https://github.com/ingelangeland/Carlink/releases/download/"

    /** Linja som er valgt; alt annet enn «2» betyr den nye. */
    fun normalize(line: String?): String = if (line?.trim() == OLD) OLD else NEW

    /** Utgivelsen (taggen på GitHub) for en linje. */
    fun tag(line: String?): String = if (normalize(line) == OLD) "siste-2" else "siste"

    /** Adressen filene i en linje lastes ned fra (slutter med /). */
    fun base(line: String?): String = ROOT + tag(line) + "/"

    /** Hovednummeret i et versjonsnavn: «2.2.5» → «2», «3.0.0» → «3». Tomt hvis det ikke kan leses. */
    fun major(versionName: String?): String = versionName?.trim()?.substringBefore('.')?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) } ?: ""

    /** Linja en installert versjon hører til (ukjent eller annet enn 2 → den nye). */
    fun lineOf(versionName: String?): String = if (major(versionName) == OLD) OLD else NEW

    /** Svar på «skal denne utgivelsen tilbys?» */
    enum class Offer { NONE, NEWER, SWITCH, TOO_OLD }

    /**
     * Skal utgivelsen [remoteCode]/[remoteName] tilbys over den installerte [mineCode]/[mineName]?
     *  - nyere bygg i samme linje → NEWER (som før)
     *  - en annen linje (bytte 3 ↔ 2) med samme eller høyere byggnummer → SWITCH
     *  - en annen linje med lavere byggnummer → TOO_OLD: Android ville nektet (nedgradering), så den tilbys ikke
     *  - ellers NONE (oppdatert)
     */
    fun offer(remoteCode: Long, remoteName: String?, mineCode: Long, mineName: String?): Offer {
        val otherLine = major(remoteName).isNotEmpty() && major(mineName).isNotEmpty() && major(remoteName) != major(mineName)
        return when {
            otherLine && remoteCode >= mineCode -> Offer.SWITCH
            otherLine -> Offer.TOO_OLD
            remoteCode > mineCode -> Offer.NEWER
            else -> Offer.NONE
        }
    }
}

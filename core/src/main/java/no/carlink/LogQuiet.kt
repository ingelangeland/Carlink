package no.carlink

/**
 * Systemloggen på bilskjermen er også veien bilens meldinger går: bilskjermens eget program (com.spd.carinfo) skriver hver melding
 * fra bilen der, og CarLink leser den (joystick, knapper, dører). Programmet skriver hver melding to ganger: rådata under
 * «RaiseGeneralHandle» (29 % av alle logglinjer, loggen 21. desember 2026 08:35) og den tolkede under «XCarBusLexusCar».
 * Når bilen slås på, er loggen overbelastet, og joystickens meldinger kom 3–8 s for sent (musa død i ~50 s).
 *
 * Android kan la være å skrive en logg-tag (`setprop log.tag.<tag> S`): bare de ekstra linjene forsvinner – programmet gjør
 * nøyaktig det samme som før. Innstillingen ligger bare i minnet (borte ved full omstart; CarLink setter den igjen). 3.3.2.
 * Testet i LogQuietTest: aldri en tag CarLink eller hjelperne leser.
 */
object LogQuiet {
    /** Taggene som dempes. Bare ren støy som ingen i CarLink leser. */
    val TAGS = listOf("RaiseGeneralHandle")

    /** Taggene CarLink (og root-hjelperne) leser fra loggen – disse dempes aldri. */
    val NEVER = setOf("XCarBusLexusCar", "SpdService-HandlerManager", "SpdService-BKLight", "DVR", "CarLinkStep", "CarLinkPanel",
        "CarLinkRoad", "CarLinkReplay", "CarLinkApp", "CarLinkUi", "CarLinkDemo", "ActivityManager", "ActivityTaskManager") + SystemLines.TAGS + MarkLines.TAGS + MapsVoice.SOURCES

    private val SAFE = Regex("^[A-Za-z][A-Za-z0-9_-]{1,40}$")

    /** Skriptet (kjøres med root): setter bare det som ikke alt er satt, og skriver tilbake hva Android nå har. */
    fun script(): String = TAGS.filter { it !in NEVER && SAFE.matches(it) }.joinToString("\n") { t ->
        "[ \"\$(getprop log.tag.$t)\" = S ] || setprop log.tag.$t S; echo \"$t=\$(getprop log.tag.$t)\""
    }
}

package no.carlink

/**
 * Hva musa skal lære av et trykk, uten Android – testet i TapRulesTest.
 *
 * Fant ikke CarLink noen knapper da du trykket, var det ingenting å sikte på: trykket teller verken som treff eller bom. Slik er
 * det i YouTube Musics store spiller, der det første trykket bare henter frem knappene (eier, 23. desember 2026). Før ble det lært
 * som bom, og magneten i appen ble sterkere uten grunn (loggen 22. desember 16:20:31–32: 0,13 → 0,17).
 */
object TapRules {
    enum class Verdict { HIT, MISS, NOT_COUNTED }

    /** Et nytt trykk like ved, like etter: du traff ikke første gang. Samme punkt (under 10 px) er dobbelttrykk eller en treg app. */
    fun triedAgain(afterMs: Long, movedPx: Float): Boolean = afterMs < 1500 && movedPx >= 10f && movedPx < 140f

    /** [corrected] = du trykket på nytt like ved, eller Tilbake rett etter. [buttonsKnown] gjelder da det første trykket kom. */
    fun verdict(buttonsKnown: Boolean, corrected: Boolean): Verdict = when {
        !buttonsKnown -> Verdict.NOT_COUNTED
        corrected -> Verdict.MISS
        else -> Verdict.HIT
    }

    /**
     * Skal dagens magnet lære av trykket? Ikke når den smarte magneten var på da trykket ble gjort ([smartMagnet]): den bruker ikke læringen,
     * og dagens magnet skal være helt som før når eieren velger «Off» igjen.
     */
    fun learns(v: Verdict, smartMagnet: Boolean): Boolean = v != Verdict.NOT_COUNTED && !smartMagnet
}

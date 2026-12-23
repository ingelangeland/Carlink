package no.carlink

/**
 * Når svingpila skal vises og når den skal bort (eier, 23. desember 2026: «pilene må forsvinne når jeg stopper navigeringen eller
 * stenger maps»). Google Maps bruker ett varsel mens den navigerer, og kan endre det samme varselet til et vanlig når ruten er slutt.
 * Like viktig: pila skal ikke blinke bort mens ruten går. Er det tvil, ventes det litt før den tas bort.
 */
object NavRule {
    /** Varselet pågår fortsatt, men mangler merket eller innholdet: så lenge ventes det på neste oppdatering. */
    const val DOUBT_MS = 5_000L
    /** Forbindelsen til telefonen, eller tilgangen til varslene, er borte: så lenge vises den siste pila. */
    const val LOST_MS = 15_000L

    enum class Do { SHOW, IGNORE, END, WAIT_NOT_NAVIGATION, WAIT_EMPTY }

    /**
     * Et varsel fra Google Maps er lagt ut eller endret. [shownKey] = varselet pila kommer fra nå.
     * [navigation] = merket som navigasjon, [ongoing] = merket som pågående, [content] = har tittel eller tekst.
     * [marksRoutes] = Google Maps på denne enheten har merket en rute som navigasjon før. Da er det bare den merkingen som teller:
     * «pågår» alene kan også være noe annet (nedlasting av kart, eller Maps i bakgrunnen etter at ruten er slutt).
     */
    fun posted(shownKey: String?, marksRoutes: Boolean, key: String, navigation: Boolean, ongoing: Boolean, content: Boolean): Do {
        val nav = navigation || ongoing && !marksRoutes
        return when {
            nav && content -> Do.SHOW
            shownKey != key -> Do.IGNORE
            nav -> Do.WAIT_EMPTY
            ongoing -> Do.WAIT_NOT_NAVIGATION
            else -> Do.END          // verken navigasjon eller pågående: ruten er slutt
        }
    }

    /** Skal appen stoppes helt når den lukkes i app-veksleren? Google Maps navigerer ellers videre i bakgrunnen. */
    fun stopWhenClosed(pkg: String, mapsPkg: String, navigating: Boolean) = navigating && pkg == mapsPkg
}

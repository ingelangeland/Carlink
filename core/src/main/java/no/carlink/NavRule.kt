package no.carlink

/**
 * Når svingpila skal vises og når den skal bort (eier, 23. desember 2026: «pilene må forsvinne når jeg stopper navigeringen eller
 * stenger maps»). Google Maps bruker ett varsel mens den navigerer, og kan endre det samme varselet til et vanlig når ruten er slutt.
 */
object NavRule {
    enum class Do { SHOW, IGNORE, END_NOT_NAVIGATION, END_EMPTY }

    /** Varselet pila kommer fra nå. [marked] = det har vært merket som navigasjon, ikke bare som «pågår». */
    data class Shown(val key: String, val marked: Boolean)

    /**
     * Et varsel fra Google Maps er lagt ut eller endret.
     * [navigation] = merket som navigasjon, [ongoing] = merket som pågående, [content] = har tittel eller tekst.
     */
    fun posted(shown: Shown?, key: String, navigation: Boolean, ongoing: Boolean, content: Boolean): Do {
        val same = shown?.key == key
        // «Pågår» alene kan også være noe annet enn en rute (f.eks. nedlasting av kart). Er pila først kommet fra et varsel
        // som var merket som navigasjon, er det bare den merkingen som teller
        val nav = navigation || ongoing && shown?.marked != true
        return when {
            nav && content -> Do.SHOW
            !same -> Do.IGNORE
            nav -> Do.END_EMPTY
            else -> Do.END_NOT_NAVIGATION
        }
    }

    /** Skal appen stoppes helt når den lukkes i app-veksleren? Google Maps navigerer ellers videre i bakgrunnen. */
    fun stopWhenClosed(pkg: String, mapsPkg: String, navigating: Boolean) = navigating && pkg == mapsPkg
}

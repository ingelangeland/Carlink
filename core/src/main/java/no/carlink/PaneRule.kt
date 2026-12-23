package no.carlink

/** Leser hvilke ruter delt visning sist hadde. Ukjente navn hoppes over: eldre versjoner kan ha lagret «MAP», som er fjernet. */
object PaneRule {
    fun read(saved: String?, known: List<String>): List<String> =
        if (saved == null) known else saved.split(",").filter { it in known }.take(known.size).ifEmpty { known.take(1) }
}

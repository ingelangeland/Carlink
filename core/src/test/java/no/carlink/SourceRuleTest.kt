package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Feil som kompilatoren godtar, men som ikke gjør noe. */
class SourceRuleTest {
    /**
     * Et kall «to(…)» for seg selv kan bli Kotlins eget «to», som bare lager et par: slik vokste ingen knapper på hjemmeskjermen i Showroom, og
     * en løkke gikk så lenge musa sto på dem (bilen, 25. desember).
     */
    private val lonelyTo = Regex("(?m)(^|[;{])[ \\t]*to\\(")

    @Test fun noCallThatOnlyMakesAPair() {
        assertTrue(lonelyTo.containsMatchIn("    to(if (a) 1f else 0f)\n")); assertTrue(lonelyTo.containsMatchIn("run { to(1f) }"))
        assertTrue(!lonelyTo.containsMatchIn("a to (b)\nval x = 1 to 2\nlineTo(1f, 2f)\nfun to(g: Float) {"))
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "launcher/src/main").isDirectory }
        val hits = listOf("launcher", "sender", "core", "diagnose").flatMap { m -> File(root, "$m/src/main").walk().filter { it.extension == "kt" }.toList() }
            .filter { lonelyTo.containsMatchIn(it.readText()) }.map { it.name }
        assertEquals(emptyList<String>(), hits)
    }
}

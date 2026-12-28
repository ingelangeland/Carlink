package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HelperExitTest {
    /** [kill] kaster her, som et program som er borte: ingenting etter den skal ha skjedd. */
    private class Gone : Error()
    private fun end(undo: () -> Unit = {}, killWorks: Boolean = true): List<String> {
        val did = java.util.Collections.synchronizedList(ArrayList<String>())
        HelperExit.end({ undo(); did += "undo" }, { did += it.replace(Regex("\\d+ ms"), "x ms") }, { did += "kill"; if (!killWorks) throw Gone() }, { did += "exit" })
        return did.toList()
    }

    @Test fun setsBackThenLogsThenGoes() {
        assertEquals(listOf("undo", "clean stop – set back what it had changed: done (x ms)", "kill"), end().take(3))
        assertEquals("exit", end(killWorks = false).last())
    }

    @Test fun aFaultOrAHangNeverKeepsTheHelperAlive() {
        assertEquals(listOf("clean stop – set back what it had changed: failed: java.lang.IllegalStateException: gone (x ms)", "kill"), end({ error("gone") }).take(2))
        val t0 = System.nanoTime()
        assertEquals(listOf("clean stop – set back what it had changed: not finished in time (x ms)", "kill"), end({ Thread.sleep(20_000) }).take(2))
        assertTrue((System.nanoTime() - t0) / 1_000_000 in HelperExit.UNDO_MS - 50..HelperExit.UNDO_MS + 2000)
    }

    @Test fun bothHelpersEndThisWay() {
        // System.exit med tråder i gang ga krasjene 15. og 27. desember 2026. Den står bare igjen som reserve inne i HelperExit.end
        val root = generateSequence(java.io.File("").absoluteFile) { it.parentFile }.first { java.io.File(it, "launcher/src/main").isDirectory }
        fun code(n: String) = java.io.File(root, "launcher/src/main/java/no/carlink/$n.kt").readLines().map { it.substringBefore("//") }.joinToString("\n")
        for (n in listOf("StartGuard", "LightKeeper")) {
            val c = code(n); val at = c.indexOf("HelperExit.end(")
            assertTrue(n, at > c.indexOf("forEachLine"))
            assertFalse("$n: System.exit before the clean stop", "System.exit" in c.substring(0, at))
            assertTrue(n, c.indexOf("killProcess", at) in at until c.indexOf("System.exit", at))
        }
        assertTrue("the music", "GuardDuck.close()" in code("StartGuard"))
        assertTrue("d?.stop(" in code("GuardDuck").substringAfter("if (l == END)").substringBefore("return"))
    }
}

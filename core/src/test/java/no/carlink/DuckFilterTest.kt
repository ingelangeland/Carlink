package no.carlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Bilskjermens filter for dempe-beskjeden (PLAN 2.22): bare den ene egenskapen, bare når det trengs, og ingen ny root-prosess. */
class DuckFilterTest {
    private val prop = "spd.filter.navi.audio.focus.message"

    @Test fun theScriptOnlySetsThisOnePropertyAndOnlyWhenNeeded() {
        assertEquals("b=\"\$(getprop $prop)\"; [ \"\$b\" = true ] || setprop $prop true; echo \"duckfilter \$b|\$(getprop $prop)\"", DuckFilter.script())
        assertEquals("one property is written", 1, Regex("setprop").findAll(DuckFilter.script()).count())
        assertFalse("persist" in DuckFilter.script())
    }

    @Test fun theLogLineTellsWhatHappened() {
        assertEquals("duck filter: on (set now)", DuckFilter.report("RaiseGeneralHandle=S\nduckfilter |true\n"))
        assertEquals("duck filter: on (already set)", DuckFilter.report("RaiseGeneralHandle=S\nduckfilter true|true\n"))
        assertEquals("duck filter: on (was «1»)", DuckFilter.report("duckfilter 1|true"))
        assertEquals("duck filter: could not be set (is «»)", DuckFilter.report("setprop: failed\nduckfilter |\n"))
        assertEquals("duck filter: not set (no root)", DuckFilter.report(null))
        assertEquals("duck filter: not set (no answer)", DuckFilter.report("su: not found"))
    }

    @Test fun theOtherLogLineIsAsBefore() {
        assertEquals("RaiseGeneralHandle=S", DuckFilter.others("RaiseGeneralHandle=S\nduckfilter |true\n"))
        assertEquals("RaiseGeneralHandle=S", DuckFilter.others("RaiseGeneralHandle=S\nsetprop: failed to set property '$prop' to 'true'\nduckfilter |\n"))
    }

    /** Samme root-kjøring som LogQuiet: oppstarten får ingen ekstra prosess. */
    @Test fun itSharesTheRootRunWithLogQuiet() {
        val kt = listOf("launcher", "core").flatMap { File("../$it/src/main").walkTopDown().toList() }.filter { it.isFile && it.extension == "kt" }
        val used = kt.flatMap { it.readLines() }.filter { "DuckFilter.script()" in it }
        assertEquals("used in one place: $used", 1, used.size)
        assertTrue(used[0], "Root.run(LogQuiet.script() + \"\\n\" + DuckFilter.script())" in used[0])
        assertEquals("LogQuiet has no run of its own", 1, kt.flatMap { it.readLines() }.count { "LogQuiet.script()" in it })
    }
}
